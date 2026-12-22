package pl.printo3d.onedcutter.cutter1d;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pl.printo3d.onedcutter.cutter1d.maintenance.LeakedEmailCleanup;
import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountAndSheetApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepo userRepo;
    @Autowired LeakedEmailCleanup cleanup;

    // ---------------------------------------------------------------- profil / hasło / konto

    @Test
    void profile_update_email_and_defaults() throws Exception {
        String token = registerAndLogin("haslo123");
        mvc.perform(auth(patch("/user"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"nowy-" + UUID.randomUUID() + "@example.com\",\"defaultKerf\":3.2,\"defaultTrim\":12,\"currency\":\"PLN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultKerf").value(3.2))
                .andExpect(jsonPath("$.currency").value("PLN"));
        mvc.perform(auth(patch("/user"), token).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"zly\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void email_must_be_unique() throws Exception {
        String a = registerAndLogin("haslo123");
        String b = registerAndLogin("haslo123");
        String email = "wspolny-" + UUID.randomUUID() + "@example.com";
        mvc.perform(auth(patch("/user"), a).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(auth(patch("/user"), b).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void change_password_requires_current_one() throws Exception {
        String name = uniqueName();
        register(name, "stare-haslo");
        String token = login(name, "stare-haslo");
        mvc.perform(auth(put("/user/password"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"zle\",\"newPassword\":\"nowe-haslo\"}")).andExpect(status().isUnauthorized());
        mvc.perform(auth(put("/user/password"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"stare-haslo\",\"newPassword\":\"nowe-haslo\"}")).andExpect(status().isNoContent());
        login(name, "nowe-haslo");
        mvc.perform(post("/user/auth").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "stare-haslo")))).andExpect(status().isUnauthorized());
    }

    @Test
    void delete_account_requires_password_and_removes_everything() throws Exception {
        String name = uniqueName();
        register(name, "haslo123");
        String token = login(name, "haslo123");
        mvc.perform(auth(get("/user/sheet-projects"), token)).andExpect(status().isOk());
        mvc.perform(auth(post("/user/delete"), token).contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"zle\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(auth(post("/user/delete"), token).contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"haslo123\"}"))
                .andExpect(status().isNoContent());
        assertThat(userRepo.findByUsername(name)).isNull();
        mvc.perform(auth(get("/user"), token)).andExpect(status().isUnauthorized());
    }

    @Test
    void leaked_password_in_email_is_cleaned() {
        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(4);
        UserModel leaked = new UserModel(uniqueName(), enc.encode("tajne-haslo"), "tajne-haslo");
        UserModel leakedWithAt = new UserModel(uniqueName(), enc.encode("ma@pa.pl"), "ma@pa.pl");
        UserModel fine = new UserModel(uniqueName(), enc.encode("x"), "ok-" + UUID.randomUUID() + "@example.com");
        userRepo.save(leaked);
        userRepo.save(leakedWithAt);
        userRepo.save(fine);

        cleanup.run();

        assertThat(userRepo.findByUsername(leaked.getUsername()).getEmail()).isNull();
        assertThat(userRepo.findByUsername(leakedWithAt.getUsername()).getEmail()).isNull();
        assertThat(userRepo.findByUsername(fine.getUsername()).getEmail()).isEqualTo(fine.getEmail());
    }

    @Test
    void old_bcrypt_cost_is_upgraded_on_login() throws Exception {
        String name = uniqueName();
        UserModel u = new UserModel(name, new BCryptPasswordEncoder(10).encode("haslo123"), name + "@example.com");
        userRepo.save(u);
        login(name, "haslo123");
        assertThat(userRepo.findByUsername(name).getPassword()).startsWith("$2a$12$");
    }

    // ---------------------------------------------------------------- projekty 2D

    @Test
    void sheet_projects_lifecycle() throws Exception {
        String token = registerAndLogin("haslo123");
        JsonNode list = body(mvc.perform(auth(get("/user/sheet-projects"), token)).andExpect(status().isOk()));
        assertThat(list.get("projects")).hasSize(1);
        long first = list.get("activeProjectId").asLong();
        JsonNode project = list.get("projects").get(0);
        assertThat(project.get("sheets")).isNotEmpty();

        // zapis zmian
        ObjectNode edited = project.deepCopy();
        edited.put("projectName", "Kuchnia");
        edited.put("projectResults", "{\"sheets\":[]}");
        ((ObjectNode) edited.get("parts").get(0)).put("quantity", 7);
        ((ObjectNode) edited.get("parts").get(0)).putArray("outline").add(corner(0, 0)).add(corner(720.5, 0)).add(corner(0, 560));
        mvc.perform(auth(patch("/user/sheet-projects/" + first), token).contentType(MediaType.APPLICATION_JSON).content(edited.toString()))
                .andExpect(status().isOk());
        JsonNode reloaded = body(mvc.perform(auth(get("/user/sheet-projects"), token))).get("projects").get(0);
        assertThat(reloaded.get("projectName").asText()).isEqualTo("Kuchnia");
        assertThat(reloaded.get("parts").get(0).get("quantity").asInt()).isEqualTo(7);
        assertThat(reloaded.get("parts").get(0).get("outline").toString()).isEqualTo("[[0.0,0.0],[720.5,0.0],[0.0,560.0]]");
        assertThat(reloaded.get("parts").get(1).has("outline")).isFalse();
        assertThat(reloaded.get("projectResults").asText()).isEqualTo("{\"sheets\":[]}");

        // kopia staje się aktywna
        JsonNode copy = body(mvc.perform(auth(post("/user/sheet-projects"), token).contentType(MediaType.APPLICATION_JSON)
                .content(reloaded.toString())).andExpect(status().isOk()));
        assertThat(copy.get("id").asLong()).isNotEqualTo(first);
        assertThat(copy.get("projectName").asText()).isEqualTo("Kuchnia");
        assertThat(body(mvc.perform(auth(get("/user/sheet-projects"), token))).get("activeProjectId").asLong()).isEqualTo(copy.get("id").asLong());

        // przełączenie i usunięcie
        mvc.perform(auth(put("/user/sheet-projects/active"), token).contentType(MediaType.APPLICATION_JSON).content("{\"id\":" + first + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activeProjectId").value(first));
        mvc.perform(auth(delete("/user/sheet-projects/" + copy.get("id").asLong()), token)).andExpect(status().isNoContent());
        mvc.perform(auth(delete("/user/sheet-projects/" + first), token)).andExpect(status().isConflict());
    }

    private static JsonNode corner(double x, double y) {
        return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode().add(x).add(y);
    }

    @Test
    void sheet_project_limit_and_ownership() throws Exception {
        String alice = registerAndLogin("haslo123");
        String bob = registerAndLogin("haslo123");
        long aliceProject = body(mvc.perform(auth(get("/user/sheet-projects"), alice))).get("activeProjectId").asLong();
        for (int i = 0; i < 4; i++) {
            mvc.perform(auth(post("/user/sheet-projects"), alice)).andExpect(status().isOk());
        }
        mvc.perform(auth(post("/user/sheet-projects"), alice)).andExpect(status().isConflict());

        mvc.perform(auth(patch("/user/sheet-projects/" + aliceProject), bob).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(auth(delete("/user/sheet-projects/" + aliceProject), bob)).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- liczenie 2D

    @Test
    void cut2d_free_works_without_login_and_enforces_limits() throws Exception {
        String ok = "{\"sheets\":[{\"length\":2800,\"width\":2070,\"quantity\":5}],"
                + "\"parts\":[{\"name\":\"Bok\",\"length\":720,\"width\":560,\"quantity\":4}],"
                + "\"options\":{\"kerf\":4,\"trim\":10,\"guillotine\":true}}";
        mvc.perform(post("/cut2dfree").contentType(MediaType.APPLICATION_JSON).content(ok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.parts").value(4))
                .andExpect(jsonPath("$.sheets[0].cuts").isArray());

        String twoSheets = "{\"sheets\":[{\"length\":2800,\"width\":2070,\"quantity\":5},{\"length\":2070,\"width\":1400,\"quantity\":5}],"
                + "\"parts\":[{\"length\":720,\"width\":560,\"quantity\":4}]}";
        mvc.perform(post("/cut2dfree").contentType(MediaType.APPLICATION_JSON).content(twoSheets))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/cut2d").contentType(MediaType.APPLICATION_JSON).content(ok)).andExpect(status().isUnauthorized());
    }

    @Test
    void cut2d_rejects_invalid_input_with_message() throws Exception {
        String token = registerAndLogin("haslo123");
        mvc.perform(auth(post("/cut2d"), token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sheets\":[{\"length\":0,\"width\":100}],\"parts\":[{\"length\":10,\"width\":10,\"quantity\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("płyty")));
    }

    // ---------------------------------------------------------------- pomocnicze

    private String registerAndLogin(String password) throws Exception {
        String name = uniqueName();
        register(name, password);
        return login(name, password);
    }

    private void register(String name, String password) throws Exception {
        mvc.perform(post("/user/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", password, "email", name + "@example.com"))))
                .andExpect(status().isCreated());
    }

    private String login(String name, String password) throws Exception {
        return body(mvc.perform(post("/user/auth").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", password))))
                .andExpect(status().isOk())).get("jwtToken").asText();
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
}
