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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Etap G: magazyn resztek, udostępnianie, profil firmy/jednostki, historia i postęp w projektach. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StageGApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    // ---------------------------------------------------------------- magazyn resztek

    @Test
    void offcuts_add_merge_update_consume() throws Exception {
        String t = registerAndLogin();
        String body = "[{\"kind\":\"1D\",\"length\":1250,\"quantity\":2,\"name\":\"Profil 40x40\"},"
                + "{\"kind\":\"1D\",\"length\":1250,\"quantity\":1,\"name\":\"profil 40x40\"},"
                + "{\"kind\":\"1D\",\"length\":800,\"quantity\":1}]";
        JsonNode list = body(mvc.perform(auth(post("/user/offcuts"), t).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()));
        assertThat(list).hasSize(2);
        JsonNode longer = list.get(0);
        assertThat(longer.get("length").asDouble()).isEqualTo(1250);
        assertThat(longer.get("quantity").asInt()).isEqualTo(3); // scalone (nazwa bez rozróżniania wielkości liter)

        mvc.perform(auth(post("/user/offcuts/consume"), t).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"id\":" + longer.get("id").asLong() + ",\"quantity\":2},{\"id\":" + list.get(1).get("id").asLong() + ",\"quantity\":1}]"))
                .andExpect(status().isNoContent());
        JsonNode after = body(mvc.perform(auth(get("/user/offcuts?kind=1D"), t)));
        assertThat(after).singleElement().satisfies(o -> assertThat(o.get("quantity").asInt()).isEqualTo(1));

        ObjectNode edited = ((ObjectNode) after.get(0)).deepCopy();
        edited.put("note", "na regał");
        mvc.perform(auth(put("/user/offcuts/" + edited.get("id").asLong()), t).contentType(MediaType.APPLICATION_JSON).content(edited.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.note").value("na regał"));
    }

    @Test
    void offcuts_are_private_and_validated() throws Exception {
        String a = registerAndLogin();
        String b = registerAndLogin();
        long id = body(mvc.perform(auth(post("/user/offcuts"), a).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"kind\":\"2D\",\"length\":800,\"width\":600,\"thickness\":18,\"quantity\":1}]"))).get(0).get("id").asLong();
        assertThat(body(mvc.perform(auth(get("/user/offcuts?kind=2D"), b)))).isEmpty();
        mvc.perform(auth(delete("/user/offcuts/" + id), b)).andExpect(status().isNotFound());

        mvc.perform(auth(post("/user/offcuts"), a).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"kind\":\"2D\",\"length\":800,\"quantity\":1}]")).andExpect(status().isBadRequest());
        mvc.perform(auth(post("/user/offcuts"), a).contentType(MediaType.APPLICATION_JSON)
                .content("[{\"kind\":\"1D\",\"length\":-5,\"quantity\":1}]")).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- resztki w optymalizacji

    @Test
    void inventory_offcuts_are_used_first_in_1d() throws Exception {
        String t = registerAndLogin();
        for (String algo : new String[] { "FIRST_FIT", "BEST_FIT", "MIN_WASTE", "MIN_PATTERNS" }) {
            String project = "{\"cutList\":[{\"cutLength\":\"500\",\"cutPcs\":\"4\"}],"
                    + "\"stockList\":[{\"stockLength\":\"1000\",\"stockPcs\":\"2\",\"fromInventory\":true},{\"stockLength\":\"6000\",\"stockPcs\":\"5\"}],"
                    + "\"cutOptions\":{\"optionSzrank\":0,\"algorithm\":\"" + algo + "\"}}";
            JsonNode r = body(mvc.perform(auth(post("/cut"), t).contentType(MediaType.APPLICATION_JSON).content(project)).andExpect(status().isOk()));
            assertThat(r.get("resultNeededStock").has("6000.0")).as(algo + " nie powinien sięgać po nowy pręt").isFalse();
            assertThat(r.get("resultNeededStock").get("1000.0").asInt()).as(algo).isEqualTo(2);
        }
    }

    @Test
    void inventory_offcut_sheet_is_used_first_in_2d() throws Exception {
        String t = registerAndLogin();
        String in = "{\"sheets\":[{\"name\":\"Nowa\",\"length\":2800,\"width\":2070,\"quantity\":5},"
                + "{\"name\":\"Resztka\",\"length\":900,\"width\":700,\"quantity\":1,\"offcut\":true}],"
                + "\"parts\":[{\"length\":800,\"width\":600,\"quantity\":1}],\"options\":{\"kerf\":4,\"trim\":0,\"guillotine\":true}}";
        JsonNode r = body(mvc.perform(auth(post("/cut2d"), t).contentType(MediaType.APPLICATION_JSON).content(in)).andExpect(status().isOk()));
        assertThat(r.get("sheets").get(0).get("stockIndex").asInt()).isEqualTo(1);
        assertThat(r.get("summary").get("sheets").asInt()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- udostępnianie

    @Test
    void share_1d_project_publicly_and_revoke() throws Exception {
        String t = registerAndLogin();
        JsonNode me = body(mvc.perform(auth(get("/user"), t)));
        long id = me.get("activeProjectId").asLong();
        ObjectNode project = (ObjectNode) me.get("activeProjectModel").deepCopy();
        project.put("projectName", "Rama");
        project.put("resultHistory", "[{\"x\":1}]");
        mvc.perform(auth(patch("/user/project/" + id), t).contentType(MediaType.APPLICATION_JSON).content(project.toString())).andExpect(status().isOk());

        String token = body(mvc.perform(auth(post("/user/project/" + id + "/share"), t)).andExpect(status().isOk())).get("token").asText();
        assertThat(token).hasSizeGreaterThanOrEqualTo(30);
        assertThat(body(mvc.perform(auth(post("/user/project/" + id + "/share"), t))).get("token").asText()).isEqualTo(token);

        JsonNode shared = body(mvc.perform(get("/share/" + token)).andExpect(status().isOk()));
        assertThat(shared.get("mode").asText()).isEqualTo("1D");
        assertThat(shared.get("project").get("projectName").asText()).isEqualTo("Rama");
        assertThat(shared.get("project").has("resultHistory")).isFalse();
        assertThat(shared.get("project").has("shareToken")).isFalse();

        mvc.perform(auth(delete("/user/project/" + id + "/share"), t)).andExpect(status().isNoContent());
        mvc.perform(get("/share/" + token)).andExpect(status().isNotFound());
    }

    @Test
    void share_2d_project_hides_history_and_progress() throws Exception {
        String t = registerAndLogin();
        JsonNode list = body(mvc.perform(auth(get("/user/sheet-projects"), t)));
        ObjectNode p = (ObjectNode) list.get("projects").get(0).deepCopy();
        long id = p.get("id").asLong();
        p.put("resultHistory", "[{\"at\":1}]");
        p.put("workshopProgress", "{\"done\":[1]}");
        mvc.perform(auth(patch("/user/sheet-projects/" + id), t).contentType(MediaType.APPLICATION_JSON).content(p.toString())).andExpect(status().isOk());
        JsonNode reloaded = body(mvc.perform(auth(get("/user/sheet-projects"), t))).get("projects").get(0);
        assertThat(reloaded.get("resultHistory").asText()).isEqualTo("[{\"at\":1}]");
        assertThat(reloaded.get("workshopProgress").asText()).isEqualTo("{\"done\":[1]}");

        String token = body(mvc.perform(auth(post("/user/sheet-projects/" + id + "/share"), t))).get("token").asText();
        JsonNode shared = body(mvc.perform(get("/share/" + token)).andExpect(status().isOk()));
        assertThat(shared.get("mode").asText()).isEqualTo("2D");
        assertThat(shared.get("project").get("resultHistory").isNull()).isTrue();
        assertThat(shared.get("project").get("workshopProgress").isNull()).isTrue();
        assertThat(shared.get("project").get("id").isNull()).isTrue();
        mvc.perform(get("/share/zly-token-zly-token-zly-token")).andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- profil: jednostki, firma, logo

    @Test
    void unit_company_and_quote_settings_persist() throws Exception {
        String t = registerAndLogin();
        mvc.perform(auth(patch("/user"), t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"unit\":\"in\",\"companyName\":\"Stolarnia\",\"companyDetails\":\"ul. Leśna 1\",\"quoteSettings\":\"{\\\"margin\\\":20}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unit").value("in"))
                .andExpect(jsonPath("$.companyName").value("Stolarnia"))
                .andExpect(jsonPath("$.quoteSettings").value("{\"margin\":20}"));
        mvc.perform(auth(patch("/user"), t).contentType(MediaType.APPLICATION_JSON).content("{\"unit\":\"ft\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logo_upload_validated() throws Exception {
        String t = registerAndLogin();
        String png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";
        mvc.perform(auth(put("/user/logo"), t).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("logo", png))))
                .andExpect(status().isNoContent());
        assertThat(body(mvc.perform(auth(get("/user/logo"), t))).get("logo").asText()).isEqualTo(png);
        assertThat(body(mvc.perform(auth(get("/user"), t))).get("hasLogo").asBoolean()).isTrue();
        mvc.perform(auth(put("/user/logo"), t).contentType(MediaType.APPLICATION_JSON).content("{\"logo\":\"javascript:alert(1)\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(put("/user/logo"), t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"logo\":\"data:image/png;base64," + "A".repeat(600_000) + "\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void project_history_progress_and_angles_persist() throws Exception {
        String t = registerAndLogin();
        JsonNode me = body(mvc.perform(auth(get("/user"), t)));
        long id = me.get("activeProjectId").asLong();
        ObjectNode project = (ObjectNode) me.get("activeProjectModel").deepCopy();
        project.put("resultHistory", "[{\"at\":123}]");
        project.put("workshopProgress", "{\"done\":[\"0-1\"]}");
        ((ObjectNode) project.get("cutList").get(0)).put("angleLeft", 45).put("angleRight", 45);
        mvc.perform(auth(patch("/user/project/" + id), t).contentType(MediaType.APPLICATION_JSON).content(project.toString())).andExpect(status().isOk());

        JsonNode reloaded = body(mvc.perform(auth(get("/user"), t))).get("activeProjectModel");
        assertThat(reloaded.get("resultHistory").asText()).isEqualTo("[{\"at\":123}]");
        assertThat(reloaded.get("workshopProgress").asText()).isEqualTo("{\"done\":[\"0-1\"]}");
        assertThat(reloaded.get("cutList").get(0).get("angleLeft").asDouble()).isEqualTo(45);

        // starszy klient bez historii nie kasuje jej
        project.remove("resultHistory");
        mvc.perform(auth(patch("/user/project/" + id), t).contentType(MediaType.APPLICATION_JSON).content(project.toString())).andExpect(status().isOk());
        assertThat(body(mvc.perform(auth(get("/user"), t))).get("activeProjectModel").get("resultHistory").asText()).isEqualTo("[{\"at\":123}]");
    }

    // ---------------------------------------------------------------- pomocnicze

    private String registerAndLogin() throws Exception {
        String name = "u" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/user/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "haslo123", "email", name + "@example.com"))))
                .andExpect(status().isCreated());
        return body(mvc.perform(post("/user/auth").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", name, "password", "haslo123"))))).get("jwtToken").asText();
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
