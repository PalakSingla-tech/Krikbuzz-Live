package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end contract tests against the running Postgres/Redis services.
 * Simulator is disabled so tests control deliveries deterministically.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.simulator.enabled=false",
                "app.ai.api-key="
        }
)
class KrikbuzzContractTest {

    @LocalServerPort
    private int port;

    @Value("${app.admin.email}")
    private String adminEmail;

    @Value("${app.admin.password}")
    private String adminPassword;

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper mapper = JsonMapper.builder().build();

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    @Test
    void healthReturnsExactStatusOk() throws Exception {
        HttpResponse<String> res = get("/api/health", null);
        assertEquals(200, res.statusCode());
        JsonNode body = mapper.readTree(res.body());
        assertEquals(1, body.size());
        assertEquals("ok", body.path("status").asString(""));
    }

    @Test
    void authRolesSimulationBallsPredictionsChatAndAskContractsWork() throws Exception {
        // 1. Signup a unique fan -> always FAN
        String email = "test-" + UUID.randomUUID() + "@krikbuzz.test";
        HttpResponse<String> signup = post(
                "/api/auth/signup",
                Map.of("email", email, "password", "secret123", "name", "Contract Tester"),
                null
        );
        assertTrue(signup.statusCode() == 200 || signup.statusCode() == 201);
        JsonNode signupJson = mapper.readTree(signup.body());
        String fanToken = signupJson.path("token").asString("");
        assertFalse(fanToken.isBlank());
        assertEquals("FAN", signupJson.path("user").path("role").asString(""));

        // Duplicate signup -> 409
        HttpResponse<String> dupSignup = post(
                "/api/auth/signup",
                Map.of("email", email, "password", "secret123", "name", "Dup"),
                null
        );
        assertEquals(409, dupSignup.statusCode());

        // Login with bad password -> 401
        HttpResponse<String> badLogin = post(
                "/api/auth/login",
                Map.of("email", email, "password", "wrongpass"),
                null
        );
        assertEquals(401, badLogin.statusCode());

        // 2. Role enforcement on /simulate
        assertEquals(401, post("/api/matches/demo/simulate", Map.of(), null).statusCode());
        assertEquals(403, post("/api/matches/demo/simulate", Map.of(), fanToken).statusCode());

        HttpResponse<String> adminLogin = post(
                "/api/auth/login",
                Map.of("email", adminEmail, "password", adminPassword),
                null
        );
        assertEquals(200, adminLogin.statusCode());
        String adminToken = mapper.readTree(adminLogin.body()).path("token").asString("");

        // 3. Admin simulate + balls?since= replay ordering
        JsonNode matchesBefore = mapper.readTree(get("/api/matches", null).body());
        long beforeSeq = matchesBefore.path(0).path("scorecard").path("lastSeq").asLong(0);

        HttpResponse<String> sim1 = post(
                "/api/matches/demo/simulate",
                Map.of("runs", 4, "legal", true, "batsman", "Virat Kohli", "bowler", "Pat Cummins"),
                adminToken
        );
        assertEquals(200, sim1.statusCode());
        JsonNode sim1Json = mapper.readTree(sim1.body());
        assertEquals("ball", sim1Json.path("type").asString(""));
        long seq1 = sim1Json.path("seq").asLong(0);
        assertTrue(seq1 > beforeSeq);

        HttpResponse<String> sim2 = post(
                "/api/matches/demo/simulate",
                Map.of("runs", 1, "legal", false, "extraType", "WIDE"),
                adminToken
        );
        assertEquals(200, sim2.statusCode());
        long seq2 = mapper.readTree(sim2.body()).path("seq").asLong(0);
        assertTrue(seq2 > seq1, "Expected second simulated ball to have higher seq");

        HttpResponse<String> replay = get("/api/matches/demo/balls?since=" + beforeSeq, null);
        assertEquals(200, replay.statusCode());
        JsonNode replayBalls = mapper.readTree(replay.body()).path("balls");
        assertTrue(replayBalls.size() >= 2);
        long prev = beforeSeq;
        for (JsonNode b : replayBalls) {
            long s = b.path("seq").asLong(0);
            assertTrue(s > prev, "Expected strictly increasing seq");
            prev = s;
        }

        // 4. Predictions: wrong over -> 409, valid nextOver -> 201, duplicate -> 409
        JsonNode sc = mapper.readTree(get("/api/matches", null).body()).path(0).path("scorecard");
        int innings = sc.path("innings").asInt(1);
        if (!sc.path("nextOver").isNull()) {
            int nextOver = sc.path("nextOver").asInt();
            HttpResponse<String> wrongOver = post(
                    "/api/matches/demo/predictions",
                    Map.of("innings", innings, "over", nextOver + 3, "bucket", "6-10"),
                    fanToken
            );
            assertEquals(409, wrongOver.statusCode());

            HttpResponse<String> validPred = post(
                    "/api/matches/demo/predictions",
                    Map.of("innings", innings, "over", nextOver, "bucket", "6-10"),
                    fanToken
            );
            assertEquals(201, validPred.statusCode());

            HttpResponse<String> dupPred = post(
                    "/api/matches/demo/predictions",
                    Map.of("innings", innings, "over", nextOver, "bucket", "11+"),
                    fanToken
            );
            assertEquals(409, dupPred.statusCode());
        }

        // Leaderboard accessible
        assertEquals(200, get("/api/matches/demo/leaderboard", null).statusCode());

        // 5. Chat: abusive -> 422, 6th message in 10s -> 429
        HttpResponse<String> abusive = post(
                "/api/matches/demo/chat",
                Map.of("text", "you are an idiot"),
                fanToken
        );
        assertEquals(422, abusive.statusCode());

        // Note: blocked message already counted in rate limiter (1 of 5)
        int tooManyCount = 0;
        for (int i = 0; i < 6; i++) {
            HttpResponse<String> msg = post(
                    "/api/matches/demo/chat",
                    Map.of("text", "Go India! msg " + i),
                    fanToken
            );
            if (msg.statusCode() == 429) {
                tooManyCount++;
            } else {
                assertEquals(201, msg.statusCode());
            }
        }
        assertTrue(tooManyCount >= 1, "Expected rate limit (429) within 6 rapid messages");

        // 6. Ask: unanswerable -> refusal, score -> grounded answer
        HttpResponse<String> askRefusal = post(
                "/api/matches/demo/ask",
                Map.of("question", "who will win the match?"),
                fanToken
        );
        assertEquals(200, askRefusal.statusCode());
        String refusalText = mapper.readTree(askRefusal.body()).path("answer").asString("");
        assertTrue(refusalText.toLowerCase().contains("don't have enough data"));

        HttpResponse<String> askScore = post(
                "/api/matches/demo/ask",
                Map.of("question", "what is the score?"),
                fanToken
        );
        assertEquals(200, askScore.statusCode());
        assertFalse(mapper.readTree(askScore.body()).path("answer").asString("").isBlank());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl() + path)).GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, Object body, String token) throws Exception {
        String json = mapper.writeValueAsString(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
