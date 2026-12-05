package com.goodcommit.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpRequest;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class OpenCodeClientTest {

    @Test
    void parsesChatModelsAndSkipsFreeTierOnes() {
        String body = "{\"data\":["
                + "{\"id\":\"deepseek-v4.1-flash\",\"type\":\"chat\",\"cost\":{\"text\":{\"input\":{\"price\":0.12},\"output\":{\"price\":0.48}}}},"
                + "{\"id\":\"deepseek-v4.1-flash-free\",\"type\":\"chat\",\"cost\":{\"text\":{\"input\":{\"price\":0},\"output\":{\"price\":0}}}},"
                + "{\"id\":\"big-pickle\",\"type\":\"chat\",\"cost\":{\"text\":{\"input\":{\"price\":0},\"output\":{\"price\":0}}}},"
                + "{\"id\":\"some-image\",\"type\":\"image\",\"cost\":{\"text\":{\"input\":{\"price\":1},\"output\":{\"price\":2}}}},"
                + "{\"id\":\"custom-model\",\"type\":\"chat\"}"
                + "]}";

        List<OpenCodeClient.ModelInfo> models = OpenCodeClient.parseModels(body);

        assertEquals(List.of("deepseek-v4.1-flash", "custom-model"),
                models.stream().map(model -> model.id).collect(Collectors.toList()));
        assertEquals(0.12, models.get(0).inputPrice);
    }

    @Test
    void explainsAuthFailures() {
        OpenCodeClient.OpenCodeException error = OpenCodeClient.errorFromResponse(
                "zen", 401, "{\"error\":{\"message\":\"invalid api key\"}}");

        assertEquals(401, error.status);
        assertTrue(error.getMessage().contains("rejected the API key"), error.getMessage());
        assertTrue(error.getMessage().contains("zen"), error.getMessage());
    }

    @Test
    void explainsMissingCreditsAndModels() {
        OpenCodeClient.OpenCodeException credits = OpenCodeClient.errorFromResponse(
                "go", 402, "{\"error\":{\"message\":\"insufficient credits\"}}");
        assertTrue(credits.getMessage().toLowerCase().contains("credit"), credits.getMessage());

        OpenCodeClient.OpenCodeException missing = OpenCodeClient.errorFromResponse("go", 404, "{}");
        assertTrue(missing.getMessage().contains("good-commit models"), missing.getMessage());
    }

    @Test
    void chatRequestsCarryUserAgentAndStableSession() {
        OpenCodeClient client = new OpenCodeClient();
        HttpRequest first = client.chatRequest("go", "key", "deepseek-v4.1-flash", "s", "u", true);
        HttpRequest second = client.chatRequest("go", "key", "deepseek-v4.1-flash", "s", "u2", false);

        String userAgent = first.headers().firstValue("User-Agent").orElse("");
        assertTrue(userAgent.startsWith("good-commit/"), userAgent);
        String session = first.headers().firstValue("x-opencode-session").orElse("");
        assertFalse(session.isEmpty());
        assertEquals(session, second.headers().firstValue("x-opencode-session").orElse(""));
        assertEquals(session, client.sessionId());
    }

    @Test
    void eachClientGetsItsOwnSession() {
        HttpRequest first = new OpenCodeClient().chatRequest("zen", "key", "m", "s", "u", true);
        HttpRequest second = new OpenCodeClient().chatRequest("zen", "key", "m", "s", "u", true);

        assertFalse(first.headers().firstValue("x-opencode-session")
                .orElse("").equals(second.headers().firstValue("x-opencode-session").orElse("x")));
    }

    @Test
    void modelsRequestsIdentifyTheClientWithoutSession() {
        HttpRequest request = new OpenCodeClient().modelsRequest("go", "key");

        assertTrue(request.headers().firstValue("User-Agent").orElse("").startsWith("good-commit/"));
        assertTrue(request.headers().firstValue("x-opencode-session").isEmpty());
    }
}