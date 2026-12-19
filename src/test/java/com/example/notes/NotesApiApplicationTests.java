package com.example.notes;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:test")
@AutoConfigureMockMvc
@Transactional
class NotesApiApplicationTests {
    private static final String NOTES = "/teams/1/notes";
    private static final String CLIENT = "X-Notes-Client";
    private static final String NEW = """
            {"title":" Draft ","content":"First"}
            """;
    private static final String EDIT = """
            {"title":"Shared","content":"Second","version":0}
            """;

    @Autowired MockMvc mvc;

    private String createNote() throws Exception {
        return mvc.perform(post(NOTES).with(httpBasic("alice", "alice-demo"))
                        .header(CLIENT, "1").contentType(APPLICATION_JSON).content(NEW))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Draft"))
                .andExpect(jsonPath("$.author").value("alice"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void teammateCanEditAndDeleteWithoutChangingAuthorship() throws Exception {
        String path = createNote();
        var bob = httpBasic("bob", "bob-demo");
        mvc.perform(put(path).with(bob).header(CLIENT, "1").contentType(APPLICATION_JSON).content(EDIT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.author").value("alice"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(get(path).with(httpBasic("alice", "alice-demo")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").value("Second"));
        mvc.perform(delete(path + "?version=1").with(bob).header(CLIENT, "1"))
                .andExpect(status().isNoContent());
        mvc.perform(get(path).with(bob)).andExpect(status().isNotFound());
    }

    @Test
    void outsiderCannotListCreateReadEditOrDelete() throws Exception {
        String path = createNote();
        var carol = httpBasic("carol", "carol-demo");
        mvc.perform(get("/teams").with(carol)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(2));
        mvc.perform(get(NOTES).with(carol)).andExpect(status().isNotFound());
        mvc.perform(post(NOTES).with(carol).header(CLIENT, "1").contentType(APPLICATION_JSON).content(NEW))
                .andExpect(status().isNotFound());
        mvc.perform(get(path).with(carol)).andExpect(status().isNotFound());
        mvc.perform(put(path).with(carol).header(CLIENT, "1").contentType(APPLICATION_JSON).content(EDIT))
                .andExpect(status().isNotFound());
        mvc.perform(delete(path + "?version=0").with(carol).header(CLIENT, "1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void memberOfBothTeamsCannotUseTheWrongTeamPath() throws Exception {
        String original = createNote();
        String path = original.replace("/teams/1/", "/teams/2/");
        var bob = httpBasic("bob", "bob-demo");
        mvc.perform(get(path).with(bob)).andExpect(status().isNotFound());
        mvc.perform(put(path).with(bob).header(CLIENT, "1").contentType(APPLICATION_JSON).content(EDIT))
                .andExpect(status().isNotFound());
        mvc.perform(delete(path + "?version=0").with(bob).header(CLIENT, "1"))
                .andExpect(status().isNotFound());
        mvc.perform(get(original).with(bob)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("First"))
                .andExpect(jsonPath("$.version").value(0));
        mvc.perform(get("/teams/2/notes").with(bob)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void staleWriteAndDeletePreserveTheWinningEdit() throws Exception {
        String path = createNote();
        var alice = httpBasic("alice", "alice-demo");
        mvc.perform(put(path).with(httpBasic("bob", "bob-demo")).header(CLIENT, "1")
                        .contentType(APPLICATION_JSON).content(EDIT))
                .andExpect(status().isOk());
        mvc.perform(put(path).with(alice).header(CLIENT, "1").contentType(APPLICATION_JSON)
                        .content(EDIT.replace("Second", "Lost")))
                .andExpect(status().isConflict());
        mvc.perform(delete(path + "?version=0").with(alice).header(CLIENT, "1"))
                .andExpect(status().isConflict());
        mvc.perform(get(path).with(alice)).andExpect(jsonPath("$.content").value("Second"));
    }

    @Test
    void deleteRequiresAnExplicitVersionEvenForANewNote() throws Exception {
        String path = createNote();
        var alice = httpBasic("alice", "alice-demo");
        mvc.perform(delete(path).with(alice).header(CLIENT, "1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path).with(alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void requiresCredentialsAndWriteHeader() throws Exception {
        mvc.perform(get(NOTES)).andExpect(status().isUnauthorized());
        mvc.perform(get(NOTES).with(httpBasic("alice", "bad"))).andExpect(status().isUnauthorized());
        mvc.perform(post(NOTES).with(httpBasic("alice", "alice-demo"))
                        .contentType(APPLICATION_JSON).content(NEW)).andExpect(status().isForbidden());
    }

    @Test
    void missingWriteHeaderRemainsForbiddenAfterServletErrorDispatch(@LocalServerPort int port) throws Exception {
        // MockMvc does not run the container's error dispatch.
        String credentials = Base64.getEncoder().encodeToString("alice:alice-demo".getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + NOTES))
                .header("Authorization", "Basic " + credentials)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(NEW))
                .build();
        try (var client = HttpClient.newHttpClient()) {
            assertEquals(403, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }
    }

    @Test
    void rejectsInvalidNoteInput() throws Exception {
        var alice = httpBasic("alice", "alice-demo");
        mvc.perform(post(NOTES).with(alice).header(CLIENT, "1").contentType(APPLICATION_JSON)
                        .content(NEW.replace("Draft", ""))).andExpect(status().isBadRequest());
        String path = createNote();
        mvc.perform(put(path).with(alice).header(CLIENT, "1").contentType(APPLICATION_JSON).content(NEW))
                .andExpect(status().isBadRequest());
        mvc.perform(put(path).with(alice).header(CLIENT, "1").contentType(APPLICATION_JSON)
                        .content(EDIT.replace("0", "0.5"))).andExpect(status().isBadRequest());
    }

    @Test
    void boundsPagesAndReturnsAnEmptyPagePastTheEnd() throws Exception {
        var alice = httpBasic("alice", "alice-demo");
        createNote();
        mvc.perform(get(NOTES + "?size=101").with(alice)).andExpect(status().isBadRequest());
        mvc.perform(get(NOTES + "?size=1").with(alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Draft"));
        mvc.perform(get(NOTES + "?size=1&page=1").with(alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
