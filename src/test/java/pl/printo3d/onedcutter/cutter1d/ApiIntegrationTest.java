package pl.printo3d.onedcutter.cutter1d;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Scenariusze przez HTTP, tak jak woła je frontend. Każdy test na świeżych użytkownikach.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    // ---------- wycena dla innych aplikacji ----------

    private static final String QUOTE = """
            {"materials":[{"key":"a","name":"Biała","length":2800,"width":2070,"price":200,"allowHalf":true}],
             "parts":[{"name":"bok","material":"a","length":720,"width":510,"quantity":2,"grain":true,"bandingMm":720}],
             "kerf":4,"trim":10,"rates":{"bandingMeter":5}}""";

    @Test
    void internal_quote_answers_inside_the_cluster_only() throws Exception {
        JsonNode q = body(mvc.perform(post("/internal/quote2d").contentType(MediaType.APPLICATION_JSON).content(QUOTE)).andExpect(status().isOk()));
        assertThat(q.at("/materials/0/halfSheets").asInt()).isEqualTo(1);
        assertThat(q.at("/costs/total").asDouble()).isEqualTo(107.2);

        for (String header : new String[] { "X-Real-IP", "X-Forwarded-For" }) {
            mvc.perform(post("/internal/quote2d").header(header, "1.2.3.4").contentType(MediaType.APPLICATION_JSON).content(QUOTE))
                    .andExpect(status().isNotFound());
        }
    }

    // ---------- rejestracja / logowanie ----------

    @Test
    void register_stores_real_email_and_never_returns_password() throws Exception {
        String name = uniqueName();
        JsonNode user = body(mvc.perform(post("/user/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "tajne-haslo", "email", name + "@example.com"))))
                .andExpect(status().isCreated()));

        assertThat(user.get("email").asText()).isEqualTo(name + "@example.com");
        assertThat(user.toString()).doesNotContain("tajne-haslo");
        assertThat(user.get("activeProjectId").asLong()).isEqualTo(user.get("activeProjectModel").get("id").asLong());
    }

    @Test
    void two_users_may_share_a_password() throws Exception {
        register(uniqueName(), "wspolne-haslo");
        register(uniqueName(), "wspolne-haslo"); // wcześniej: 400 "User already exists" (hasło trafiało do kolumny email)
    }

    @Test
    void duplicate_username_is_409_and_invalid_email_is_400() throws Exception {
        String name = uniqueName();
        register(name, "haslo123");
        mvc.perform(post("/user/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "haslo123", "email", "inny@example.com"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/user/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", uniqueName(), "password", "haslo123", "email", "nie-email"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wrong_password_is_401_not_500() throws Exception {
        String name = uniqueName();
        register(name, "haslo123");
        mvc.perform(post("/user/auth").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "zle"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protected_endpoints_without_or_with_bad_token_are_401() throws Exception {
        mvc.perform(get("/user")).andExpect(status().isUnauthorized());
        mvc.perform(get("/user").header("Authorization", "Bearer smieci")).andExpect(status().isUnauthorized());
        mvc.perform(post("/cut").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
    }

    // ---------- liczenie ----------

    @Test
    void anonymous_calculation_works() throws Exception {
        // wcześniej ResultService rzutował anonimowego principala na UserModel -> 500
        mvc.perform(post("/cutfree").contentType(MediaType.APPLICATION_JSON).content(defaultProjectJson(2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultBars").isNotEmpty());
    }

    @Test
    void logged_calculation_does_not_overwrite_saved_project() throws Exception {
        String token = registerAndLogin();
        JsonNode before = me(token).get("activeProjectModel");

        ObjectNode other = (ObjectNode) json.readTree(defaultProjectJson(4));
        other.put("projectName", "tylko do liczenia");
        mvc.perform(auth(post("/cut"), token).contentType(MediaType.APPLICATION_JSON).content(other.toString()))
                .andExpect(status().isOk());

        assertThat(me(token).get("activeProjectModel").get("projectName").asText()).isEqualTo(before.get("projectName").asText());
    }

    // ---------- projekty ----------

    @Test
    void edited_options_cuts_and_stock_survive_reload() throws Exception {
        String token = registerAndLogin();
        JsonNode project = me(token).get("activeProjectModel");
        long id = project.get("id").asLong();

        ObjectNode edited = project.deepCopy();
        edited.put("projectName", "Regał");
        ((ObjectNode) edited.get("cutOptions")).put("optionSzrank", 3.5).put("optionPrice", true).put("optionStackResult", true);
        edited.set("cutList", json.readTree("[{\"cutLength\":\"333\",\"cutPcs\":\"7\"},{\"cutLength\":\"120\",\"cutPcs\":\"2\"},{\"cutLength\":\"90\",\"cutPcs\":\"1\"}]"));
        edited.set("stockList", json.readTree("[{\"idFront\":\"0\",\"stockLength\":\"2400\",\"stockPcs\":\"3\",\"stockPrice\":\"19.9\"}]"));
        edited.put("projectResults", "{\"resultBars\":[]}");

        mvc.perform(auth(patch("/user/project/" + id), token).contentType(MediaType.APPLICATION_JSON).content(edited.toString()))
                .andExpect(status().isOk());

        JsonNode reloaded = me(token).get("activeProjectModel");
        assertThat(reloaded.get("projectName").asText()).isEqualTo("Regał");
        assertThat(reloaded.get("cutOptions").get("optionSzrank").asDouble()).isEqualTo(3.5);
        assertThat(reloaded.get("cutOptions").get("optionPrice").asBoolean()).isTrue();
        assertThat(reloaded.get("cutOptions").get("optionStackResult").asBoolean()).isTrue();
        assertThat(reloaded.get("cutList")).hasSize(3);
        assertThat(reloaded.get("cutList").get(0).get("cutLength").asText()).isEqualTo("333");
        assertThat(reloaded.get("stockList")).hasSize(1);
        assertThat(reloaded.get("stockList").get(0).get("stockLength").asText()).isEqualTo("2400");
        assertThat(reloaded.get("projectResults").asText()).isEqualTo("{\"resultBars\":[]}");
    }

    @Test
    void new_project_becomes_active_and_limit_is_five() throws Exception {
        String token = registerAndLogin();
        for (int i = 2; i <= 5; i++) {
            JsonNode created = body(mvc.perform(auth(post("/user/project"), token)).andExpect(status().isOk()));
            JsonNode me = me(token);
            assertThat(me.get("activeProjectId").asLong()).isEqualTo(created.get("id").asLong());
            assertThat(me.get("activeProjectModel").get("id").asLong()).isEqualTo(created.get("id").asLong());
            assertThat(me.get("numberOfSavedItems").asInt()).isEqualTo(i);
        }
        mvc.perform(auth(post("/user/project"), token)).andExpect(status().isConflict());
    }

    @Test
    void project_ids_above_127_work() throws Exception {
        // Long porównywany przez == działał tylko w zakresie cache (-128..127).
        jdbc.execute("ALTER TABLE project_model ALTER COLUMN id RESTART WITH 5000");
        String token = registerAndLogin();
        JsonNode me = me(token);
        long first = me.get("activeProjectId").asLong();
        assertThat(first).isGreaterThan(127);

        long second = body(mvc.perform(auth(post("/user/project"), token))).get("id").asLong();
        switchActive(token, first).andExpect(status().isOk());
        assertThat(me(token).get("activeProjectModel").get("id").asLong()).isEqualTo(first);

        mvc.perform(auth(delete("/user/project/" + second), token)).andExpect(status().isNoContent());
        assertThat(me(token).get("savedProjectModels")).hasSize(1);
    }

    @Test
    void switching_active_project_keeps_profile_fields() throws Exception {
        String token = registerAndLogin();
        mvc.perform(auth(patch("/user"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"123456789\",\"website\":\"example.com\"}")).andExpect(status().isOk());
        long first = me(token).get("activeProjectId").asLong();
        body(mvc.perform(auth(post("/user/project"), token)));

        switchActive(token, first).andExpect(status().isOk());

        JsonNode me = me(token);
        assertThat(me.get("phone").asText()).isEqualTo("123456789");
        assertThat(me.get("website").asText()).isEqualTo("example.com");
        assertThat(me.get("activeProjectId").asLong()).isEqualTo(first);
    }

    @Test
    void removing_inactive_project_keeps_active_and_last_project_cannot_be_removed() throws Exception {
        String token = registerAndLogin();
        long first = me(token).get("activeProjectId").asLong();
        long second = body(mvc.perform(auth(post("/user/project"), token))).get("id").asLong();
        switchActive(token, first);

        mvc.perform(auth(delete("/user/project/" + second), token)).andExpect(status().isNoContent());
        assertThat(me(token).get("activeProjectId").asLong()).isEqualTo(first);

        mvc.perform(auth(delete("/user/project/" + first), token)).andExpect(status().isConflict());
    }

    @Test
    void removing_active_project_activates_another() throws Exception {
        String token = registerAndLogin();
        long first = me(token).get("activeProjectId").asLong();
        long second = body(mvc.perform(auth(post("/user/project"), token))).get("id").asLong();

        mvc.perform(auth(delete("/user/project/" + second), token)).andExpect(status().isNoContent());

        JsonNode me = me(token);
        assertThat(me.get("activeProjectId").asLong()).isEqualTo(first);
        assertThat(me.get("activeProjectModel").get("id").asLong()).isEqualTo(first);
    }

    @Test
    void foreign_project_and_foreign_row_ids_cannot_be_touched() throws Exception {
        String alice = registerAndLogin();
        String bob = registerAndLogin();
        JsonNode aliceProject = me(alice).get("activeProjectModel");
        long aliceProjectId = aliceProject.get("id").asLong();

        mvc.perform(auth(patch("/user/project/" + aliceProjectId), bob).contentType(MediaType.APPLICATION_JSON)
                .content(aliceProject.toString())).andExpect(status().isNotFound());
        mvc.perform(auth(delete("/user/project/" + aliceProjectId), bob)).andExpect(status().isNotFound());

        // Bob wysyła swój projekt, ale z id wierszy (odcinek, opcje) należących do Alice.
        JsonNode bobProject = me(bob).get("activeProjectModel");
        ObjectNode hijack = bobProject.deepCopy();
        hijack.set("cutList", json.readTree("[{\"id\":" + aliceProject.get("cutList").get(0).get("id").asLong()
                + ",\"cutLength\":\"1\",\"cutPcs\":\"1\"}]"));
        ((ObjectNode) hijack.get("cutOptions")).put("id", aliceProject.get("cutOptions").get("id").asLong()).put("optionSzrank", 99);
        mvc.perform(auth(patch("/user/project/" + bobProject.get("id").asLong()), bob).contentType(MediaType.APPLICATION_JSON)
                .content(hijack.toString())).andExpect(status().isOk());

        JsonNode aliceAfter = me(alice).get("activeProjectModel");
        assertThat(aliceAfter.get("cutList")).hasSize(2);
        assertThat(aliceAfter.get("cutList").get(0).get("cutLength").asText()).isEqualTo("220");
        assertThat(aliceAfter.get("cutOptions").get("optionSzrank").asDouble()).isEqualTo(0d);
    }

    // ---------- pomocnicze ----------

    private ResultActions switchActive(String token, long projectId) throws Exception {
        return mvc.perform(auth(patch("/user"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"activeProjectId\":" + projectId + "}"));
    }

    private JsonNode me(String token) throws Exception {
        return body(mvc.perform(auth(get("/user"), token)).andExpect(status().isOk()));
    }

    private String registerAndLogin() throws Exception {
        String name = uniqueName();
        register(name, "haslo123");
        return body(mvc.perform(post("/user/auth").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "haslo123"))))
                .andExpect(status().isOk())).get("jwtToken").asText();
    }

    private void register(String name, String password) throws Exception {
        mvc.perform(post("/user/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", password, "email", name + "@example.com"))))
                .andExpect(status().isCreated());
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static String uniqueName() {
        return "u" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String defaultProjectJson(int cuts) {
        return "{\"projectName\":\"x\",\"cutList\":[{\"cutLength\":\"220\",\"cutPcs\":\"" + cuts + "\"},{\"cutLength\":\"260\",\"cutPcs\":\"2\"}],"
                + "\"stockList\":[{\"stockLength\":1000,\"stockPcs\":5}],"
                + "\"cutOptions\":{\"optionStackResult\":false,\"optionSzrank\":2,\"optionPrice\":true,\"optionAlgo\":false,\"optionIterations\":200}}";
    }
}
