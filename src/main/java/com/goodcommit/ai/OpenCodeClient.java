package com.goodcommit.ai;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Minimal client for the OpenCode (Console) OpenAI-compatible endpoints.
 * Go subscription keys and pay-as-you-go Zen keys use different base URLs but the same
 * request shape, so the plan is the only difference in the URLs below.
 */
public final class OpenCodeClient implements AiProvider {

    public static final String DEFAULT_MODEL = "deepseek-v4.1-flash";

    @Override
    public String id() {
        return "opencode";
    }

    @Override
    public String defaultModel() {
        return DEFAULT_MODEL;
    }

    private static final String ZEN_CHAT_URL = "https://opencode.ai/inference/openai/v1/chat/completions";
    private static final String GO_CHAT_URL = "https://opencode.ai/inference/go/openai/v1/chat/completions";
    private static final String ZEN_MODELS_URL = "https://opencode.ai/zen/v1/models";
    private static final String GO_MODELS_URL = "https://opencode.ai/zen/go/v1/models";

    /** One chat model offered by a plan, with per-1M-token prices when the API reports them. */
    public static final class ModelInfo {
        public final String id;
        public final Double inputPrice;
        public final Double outputPrice;

        public ModelInfo(String id, Double inputPrice, Double outputPrice) {
            this.id = id;
            this.inputPrice = inputPrice;
            this.outputPrice = outputPrice;
        }

        @Override
        public String toString() {
            return id;
        }
    }

    /** An OpenCode request failure with a user-facing message. */
    public static final class OpenCodeException extends Exception {
        public final int status;
        public final String plan;

        public OpenCodeException(String message, int status, String plan) {
            super(message);
            this.status = status;
            this.plan = plan;
        }
    }

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    // OpenCode Go requires chat requests to look like coding-agent traffic: our own
    // User-Agent plus a stable session ID per conversation (see the Go docs,
    // "Where can I use it?"). One ID per client instance == one per CLI run, so
    // generation retries stay in the same conversation.
    private final String sessionId = UUID.randomUUID().toString();
    private static String cachedUserAgent;

    String sessionId() {
        return sessionId;
    }

    static synchronized String userAgent() {
        if (cachedUserAgent == null) {
            String version = "unknown";
            InputStream input = OpenCodeClient.class.getClassLoader()
                    .getResourceAsStream("project.properties");
            if (input != null) {
                Properties properties = new Properties();
                try (InputStream stream = input) {
                    properties.load(stream);
                    String loaded = properties.getProperty("version");
                    if (loaded != null && !loaded.trim().isEmpty()) {
                        version = loaded.trim();
                    }
                } catch (IOException | RuntimeException ignored) {
                    // Keep the fallback version in the User-Agent.
                }
            }
            cachedUserAgent = "good-commit/" + version;
        }
        return cachedUserAgent;
    }

    HttpRequest modelsRequest(String plan, String apiKey) {
        return HttpRequest.newBuilder()
                .uri(URI.create(modelsUrl(normalizePlan(plan))))
                .header("Authorization", "Bearer " + apiKey)
                .header("User-Agent", userAgent())
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
    }

    /** Fetches the chat models available for a plan with this key, cheapest listing order kept. */
    public List<ModelInfo> fetchModels(String plan, String apiKey) throws OpenCodeException {
        String normalizedPlan = normalizePlan(plan);
        HttpRequest request = modelsRequest(normalizedPlan, apiKey);
        HttpResponse<String> response = send(request, normalizedPlan);
        if (response.statusCode() != 200) {
            throw errorFromResponse(normalizedPlan, response.statusCode(), response.body());
        }
        return parseModels(response.body());
    }

    /** Checks a key by listing the models it can see. Throws when the key is rejected. */
    public List<ModelInfo> verifyKey(String plan, String apiKey) throws OpenCodeException {
        List<ModelInfo> models = fetchModels(plan, apiKey);
        if (models.isEmpty()) {
            throw new OpenCodeException(
                    "The key was accepted but no chat models are available for " + planName(plan) + ".",
                    200, normalizePlan(plan));
        }
        return models;
    }

    HttpRequest chatRequest(String plan, String apiKey, String model,
                            String systemPrompt, String userPrompt, boolean jsonMode) {
        JsonObject payload = new JsonObject();
        payload.addProperty("model", model);
        payload.addProperty("temperature", 0.2);
        if (jsonMode) {
            JsonObject responseFormat = new JsonObject();
            responseFormat.addProperty("type", "json_object");
            payload.add("response_format", responseFormat);
        }
        JsonArray messages = new JsonArray();
        messages.add(message("system", systemPrompt));
        messages.add(message("user", userPrompt));
        payload.add("messages", messages);

        return HttpRequest.newBuilder()
                .uri(URI.create(chatUrl(normalizePlan(plan))))
                .header("Authorization", "Bearer " + apiKey)
                .header("User-Agent", userAgent())
                .header("x-opencode-session", sessionId)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                .build();
    }

    /**
     * Sends a chat completion request and returns the assistant's text content.
     * With {@code jsonMode} the JSON response format is requested where the model supports it.
     */
    public String generateRaw(String plan, String apiKey, String model,
                              String systemPrompt, String userPrompt, boolean jsonMode)
            throws OpenCodeException {
        String normalizedPlan = normalizePlan(plan);
        HttpRequest request = chatRequest(normalizedPlan, apiKey, model, systemPrompt, userPrompt, jsonMode);
        HttpResponse<String> response = send(request, normalizedPlan);
        if (response.statusCode() != 200) {
            throw errorFromResponse(normalizedPlan, response.statusCode(), response.body());
        }
        String content = extractContent(response.body(), normalizedPlan, response.statusCode());
        if (content == null || content.trim().isEmpty()) {
            throw new OpenCodeException("The model replied with an empty message. Please try again.",
                    response.statusCode(), normalizedPlan);
        }
        return content;
    }

    private HttpResponse<String> send(HttpRequest request, String plan) throws OpenCodeException {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new OpenCodeException(
                    "Could not reach OpenCode (" + planName(plan) + "). Check your connection and try again."
                            + detail(e), 0, plan);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OpenCodeException("The OpenCode request was interrupted.", 0, plan);
        }
    }

    private static JsonObject message(String role, String content) {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }

    /** Parses a models listing, keeping chat models and dropping free-tier-only models. */
    static List<ModelInfo> parseModels(String body) {
        List<ModelInfo> models = new ArrayList<>();
        JsonElement root;
        try {
            root = JsonParser.parseString(body);
        } catch (RuntimeException e) {
            return models;
        }
        if (root == null || !root.isJsonObject()) {
            return models;
        }
        JsonArray data = root.getAsJsonObject().has("data") && root.getAsJsonObject().get("data").isJsonArray()
                ? root.getAsJsonObject().getAsJsonArray("data")
                : new JsonArray();
        for (JsonElement element : data) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject model = element.getAsJsonObject();
            String type = stringOrNull(model, "type");
            if (type != null && !"chat".equals(type)) {
                continue;
            }
            String id = stringOrNull(model, "id");
            if (id == null || id.trim().isEmpty()) {
                continue;
            }
            Double inputPrice = price(model, "input");
            Double outputPrice = price(model, "output");
            if (isFreeTierOnly(id, inputPrice, outputPrice)) {
                continue;
            }
            models.add(new ModelInfo(id.trim(), inputPrice, outputPrice));
        }
        return models;
    }

    private static boolean isFreeTierOnly(String id, Double inputPrice, Double outputPrice) {
        if (inputPrice == null || outputPrice == null || inputPrice != 0.0 || outputPrice != 0.0) {
            return false;
        }
        String lower = id.toLowerCase(Locale.ROOT);
        return lower.contains("free") || lower.contains("contributor") || "big-pickle".equals(lower);
    }

    private static String extractContent(String body, String plan, int status) throws OpenCodeException {
        JsonElement root;
        try {
            root = JsonParser.parseString(body);
        } catch (RuntimeException e) {
            throw new OpenCodeException("OpenCode returned a reply that could not be read.", status, plan);
        }
        if (root == null || !root.isJsonObject()) {
            throw new OpenCodeException("OpenCode returned a reply that could not be read.", status, plan);
        }
        JsonObject rootObject = root.getAsJsonObject();
        if (!rootObject.has("choices") || !rootObject.get("choices").isJsonArray()
                || rootObject.getAsJsonArray("choices").size() == 0) {
            throw new OpenCodeException("OpenCode returned no message choices.", status, plan);
        }
        JsonElement first = rootObject.getAsJsonArray("choices").get(0);
        if (!first.isJsonObject()) {
            return "";
        }
        JsonObject choice = first.getAsJsonObject();
        if (!choice.has("message") || !choice.get("message").isJsonObject()) {
            return "";
        }
        JsonElement content = choice.getAsJsonObject("message").get("content");
        if (content == null || content.isJsonNull()) {
            return "";
        }
        if (content.isJsonPrimitive()) {
            return content.getAsString();
        }
        if (content.isJsonArray()) {
            StringBuilder text = new StringBuilder();
            for (JsonElement part : content.getAsJsonArray()) {
                if (part.isJsonObject()) {
                    JsonObject partObject = part.getAsJsonObject();
                    if (partObject.has("text") && partObject.get("text").isJsonPrimitive()) {
                        text.append(partObject.get("text").getAsString());
                    } else if (partObject.has("content") && partObject.get("content").isJsonPrimitive()) {
                        text.append(partObject.get("content").getAsString());
                    }
                } else if (part.isJsonPrimitive()) {
                    text.append(part.getAsString());
                }
            }
            return text.toString();
        }
        return "";
    }

    private static Double price(JsonObject model, String direction) {
        try {
            JsonElement cost = model.get("cost");
            if (cost == null || !cost.isJsonObject()) {
                return null;
            }
            JsonElement text = cost.getAsJsonObject().get("text");
            if (text == null || !text.isJsonObject()) {
                return null;
            }
            JsonElement value = text.getAsJsonObject().get(direction);
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                return value.getAsDouble();
            }
            if (value != null && value.isJsonObject()) {
                JsonElement price = value.getAsJsonObject().get("price");
                return price != null && price.isJsonPrimitive() && price.getAsJsonPrimitive().isNumber()
                        ? price.getAsDouble()
                        : null;
            }
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String stringOrNull(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString()
                : null;
    }

    static OpenCodeException errorFromResponse(String plan, int status, String body) {
        String normalizedPlan = normalizePlan(plan);
        String serverMessage = extractErrorMessage(body);
        String lower = serverMessage == null ? "" : serverMessage.toLowerCase(Locale.ROOT);
        String message;
        if (status == 401 || status == 403) {
            message = "OpenCode rejected the API key for " + planName(normalizedPlan) + " (HTTP " + status
                    + "). Check the key and make sure it belongs to the " + normalizedPlan + " plan.";
        } else if (status == 402 || lower.contains("credit") || lower.contains("balance")
                || lower.contains("insufficient")) {
            message = "OpenCode reports no available credits for this key. Add credits at opencode.ai/console"
                    + " (or check your Go subscription), then try again.";
        } else if (status == 404) {
            message = "OpenCode could not find the endpoint or model for " + planName(normalizedPlan)
                    + " (HTTP 404). Check the selected model with 'good-commit models'"
                    + " and that the key matches the plan.";
        } else if (status == 429) {
            message = "OpenCode rate limited the request (HTTP 429). Wait a moment and try again.";
        } else if (status >= 500) {
            message = "OpenCode returned a server error (HTTP " + status + "). Please try again later.";
        } else if (status == 200) {
            message = "OpenCode returned an unexpected reply.";
        } else {
            message = "OpenCode request failed (HTTP " + status + ").";
        }
        if (serverMessage != null && !serverMessage.trim().isEmpty()) {
            message += " Server said: " + truncate(serverMessage.trim(), 200);
        }
        return new OpenCodeException(message, status, normalizedPlan);
    }

    private static String extractErrorMessage(String body) {
        if (body == null || body.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(body);
            if (root != null && root.isJsonObject()) {
                JsonObject error = root.getAsJsonObject().has("error") && root.getAsJsonObject().get("error").isJsonObject()
                        ? root.getAsJsonObject().getAsJsonObject("error")
                        : null;
                if (error != null && error.has("message") && error.get("message").isJsonPrimitive()) {
                    return error.get("message").getAsString();
                }
                if (root.getAsJsonObject().has("message") && root.getAsJsonObject().get("message").isJsonPrimitive()) {
                    return root.getAsJsonObject().get("message").getAsString();
                }
            }
        } catch (RuntimeException ignored) {
            // Fall through to the raw body below.
        }
        return body;
    }

    private static String detail(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? "" : " (" + truncate(message.trim(), 120) + ")";
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }

    public static String normalizePlan(String plan) {
        if (plan == null) {
            return "zen";
        }
        String normalized = plan.trim().toLowerCase(Locale.ROOT);
        return "go".equals(normalized) ? "go" : "zen";
    }

    public static String planName(String plan) {
        return "go".equals(normalizePlan(plan)) ? "OpenCode Go" : "pay-as-you-go Zen";
    }

    private static String chatUrl(String plan) {
        return "go".equals(normalizePlan(plan)) ? GO_CHAT_URL : ZEN_CHAT_URL;
    }

    private static String modelsUrl(String plan) {
        return "go".equals(normalizePlan(plan)) ? GO_MODELS_URL : ZEN_MODELS_URL;
    }
}