package irrigation.ui;

import static org.junit.jupiter.api.Assertions.*;

import irrigation.model.ActionLog;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Testing strategy (real HTTP requests to a server on a free port)
 *
 * <p>files: the page | unknown | outside the web folder
 * <p>policy file name: existing | unknown | path outside the folder
 * <p>check: valid rule that fires | does not fire | policy with a mistake | reading out of range
 * <p>run: before the first | started | started without a valid rule | stopped
 * <p>Json: each supported type, characters that must be escaped, empty containers, unsupported type
 */
@Timeout(20)
class DashboardServerTest {

    @TempDir
    Path folder;
    private Path rules;
    private DashboardServer server;
    private final HttpClient client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();

    @BeforeEach
    void startServer() throws IOException {
        rules = Files.createDirectory(folder.resolve("rules"));
        Files.writeString(rules.resolve("a.rules"), "IF moisture < 30 THEN IRRIGATE 20;");
        Files.writeString(folder.resolve("secret.rules"), "secret");
        server = new DashboardServer(0, rules, new ActionLog());
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getPort() + path);
    }

    @Test
    void servesThePage() throws Exception {
        assertTrue(get("/").body().contains("Smart Irrigation"));
        assertEquals(200, get("/app.js").statusCode());
        assertEquals(404, get("/nothing.html").statusCode());
        assertEquals(404, get("/%2e%2e/irrigation/Main.class").statusCode());
    }

    @Test
    void onlyFilesInTheRulesFolderCanBeRead() throws Exception {
        assertEquals("[\"a.rules\"]", get("/api/policies").body());
        assertTrue(get("/api/policy?name=a.rules").body().contains("IRRIGATE 20"));
        assertEquals(400, get("/api/policy?name=b.rules").statusCode());
        assertEquals(400, get("/api/policy?name=../secret.rules").statusCode());
    }

    @Test
    void checkEvaluatesEveryNodeOfTheTree() throws Exception {
        String policy = "IF moisture < 30 AND temperature > 40 THEN IRRIGATE 5;";
        assertTrue(post("/api/check?moisture=29&temperature=41", policy).body().contains("\"fires\":true"));
        String body = post("/api/check?moisture=29&temperature=40", policy).body();
        assertTrue(body.contains("\"fires\":false"));
        assertTrue(body.contains("\"value\":true,\"label\":\"moisture < 30\""));
        assertTrue(body.contains("\"value\":false,\"label\":\"temperature > 40\""));
    }

    @Test
    void checkReportsMistakesAndKeepsValidRules() throws Exception {
        String body = post("/api/check", "IF moisture < 30 THEN IRRIGATE 0;\nIF moisture < 9 THEN IRRIGATE 5;").body();
        assertTrue(body.contains("\"line\":1"));
        assertTrue(body.contains("IRRIGATE amount must be"));
        assertTrue(body.contains("\"action\":\"IRRIGATE 5\""));
        assertEquals(400, post("/api/check?moisture=101", "").statusCode());
        assertEquals(400, post("/api/check?moisture=wet", "").statusCode());
    }

    @Test
    void runFromStartToStop() throws Exception {
        assertEquals("{\"run\":0,\"status\":\"READY\"}", get("/api/state").body());
        String policy = "IF moisture <= 100 THEN ALERT \"say \\ hi\";";
        assertEquals("{\"run\":1}", post("/api/start?tank=50&readings=50&delay=5000", policy).body());
        String state = get("/api/state").body();
        assertTrue(state.contains("\"status\":\"RUNNING\""), state);
        assertTrue(state.contains("\"tankCapacity\":50"), state);
        assertEquals(200, post("/api/stop", "").statusCode());
        while (get("/api/state").body().contains("RUNNING")) {
            Thread.sleep(10);
        }
        state = get("/api/state?from=999").body();
        assertTrue(state.contains("\"status\":\"STOPPED\""), state);
        assertTrue(state.contains("\"events\":[]"), state);
    }

    @Test
    void badStartDoesNotReplaceTheRun() throws Exception {
        assertEquals(400, post("/api/start", "IF IF IF").statusCode());
        assertEquals(400, post("/api/start?tank=0", "IF moisture < 30 THEN IRRIGATE 20;").statusCode());
        assertTrue(get("/api/state").body().contains("\"run\":0"));
    }

    @Test
    void jsonWriter() {
        assertEquals("[null,1,2,true,\"a\\\"b\\\\c\\u000a\"]", Json.write(Arrays.asList(null, 1, 2L, true, "a\"b\\c\n")));
        assertEquals("{}", Json.write(Map.of()));
        assertEquals("{\"k\":[]}", Json.write(Map.of("k", List.of())));
        assertThrows(IllegalArgumentException.class, () -> Json.write(1.5));
    }
}
