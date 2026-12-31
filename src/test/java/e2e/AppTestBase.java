package e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Starts the real application on an empty database in a temporary folder, with helpers to call its API. */
abstract class AppTestBase {
    protected static final int PORT = 8081;
    protected final HttpClient http = HttpClient.newHttpClient();
    protected final ObjectMapper json = new ObjectMapper();
    protected final LocalDate today = LocalDate.now();
    protected Process app;

    @TempDir
    Path dir;

    @BeforeEach
    void start() throws Exception {
        // Fails here if the app is already running, so tests never write into a real database
        try (ServerSocket ignored = new ServerSocket(PORT)) {
            // the port is free
        } catch (IOException e) {
            fail("Port " + PORT + " is in use: stop the running application first");
        }
        Path log = dir.resolve("app.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), "Main")
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        builder.environment().keySet().removeIf(k -> k.startsWith("TWILIO_")); // never send real SMS
        app = builder.start();
        for (int i = 0; i < 150; i++) {
            assertTrue(app.isAlive(), () -> "Application stopped: " + read(log));
            try {
                get("/api/plans");
                return;
            } catch (IOException notReadyYet) {
                Thread.sleep(100);
            }
        }
        fail("Application did not start: " + read(log));
    }

    @AfterEach
    void stop() throws InterruptedException {
        if (app != null) {
            app.destroy();
            app.waitFor();
        }
    }

    protected int plan(String name, double price, int months) throws Exception {
        ok(post("/api/plans", Map.of("name", name, "price", price, "durationMonths", months)));
        return get("/api/plans").get(0).get("id").asInt();
    }

    protected int member(String name, String phone) throws Exception {
        ok(post("/api/members", Map.of("name", name, "age", 22, "email", phone + "@test.com", "phone", phone)));
        for (JsonNode m : get("/api/members")) {
            if (m.get("name").asText().equals(name)) return m.get("id").asInt();
        }
        return fail("Member was not saved: " + name);
    }

    protected JsonNode enroll(int member, int plan, LocalDate start, double initial) throws Exception {
        return post("/api/enroll", Map.of("memberId", member, "planId", plan, "startDate", start.toString(),
                "initialPayment", initial));
    }

    protected JsonNode enrollStudent(int member, int plan, LocalDate start, double initial) throws Exception {
        return post("/api/enroll", Map.of("memberId", member, "planId", plan, "startDate", start.toString(),
                "initialPayment", initial, "studentType", "UNIVERSITY", "declared", true));
    }

    /** Oldest first. */
    protected List<JsonNode> subscriptions(int member) throws Exception {
        List<JsonNode> result = new ArrayList<>();
        for (JsonNode s : get("/api/subscriptions")) {
            if (s.get("memberId").asInt() == member) result.add(s);
        }
        result.sort(Comparator.comparingInt(s -> s.get("id").asInt()));
        return result;
    }

    protected static void ok(JsonNode response) {
        assertTrue(response.get("ok").asBoolean(), response::toString);
    }

    protected JsonNode get(String path) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(uri(path)).GET());
    }

    protected JsonNode post(String path, Object body) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))));
    }

    protected JsonNode send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return json.readTree(http.send(request.build(), HttpResponse.BodyHandlers.ofString()).body());
    }

    protected static URI uri(String path) {
        return URI.create("http://localhost:" + PORT + path);
    }

    protected static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return e.toString();
        }
    }
}
