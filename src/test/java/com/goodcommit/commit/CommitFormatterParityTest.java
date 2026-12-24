package com.goodcommit.commit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * Replays the cases produced by the website's own formatter and linter and checks that the
 * Java port produces byte-identical headers, footers and lint findings.
 */
class CommitFormatterParityTest {

    @Test
    void javaFormatterMatchesTheWebsite() throws Exception {
        InputStream input = getClass().getResourceAsStream("/com/goodcommit/commit/parity-cases.json");
        assertNotNull(input, "parity fixture is missing from the test classpath");
        String json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        JsonArray cases = JsonParser.parseString(json).getAsJsonArray();
        assertTrue(cases.size() > 0, "parity fixture has no cases");

        for (JsonElement element : cases) {
            JsonObject testCase = element.getAsJsonObject();
            String name = text(testCase, "name");
            CommitData data = dataFrom(testCase.getAsJsonObject("data"));
            JsonObject expected = testCase.getAsJsonObject("expected");

            CommitFormatter.FormattedCommit formatted = CommitFormatter.format(data);
            assertEquals(text(expected, "header"), formatted.header, "header for case: " + name);
            assertEquals(text(expected, "corePrefix"), formatted.corePrefix, "corePrefix for case: " + name);
            assertEquals(text(expected, "resolvedEmoji"), formatted.resolvedEmoji, "resolvedEmoji for case: " + name);
            assertEquals(text(expected, "body"), formatted.body, "body for case: " + name);
            assertEquals(stringArray(expected, "footers"), formatted.footers, "footers for case: " + name);
            assertEquals(text(expected, "fullMessage"), formatted.fullMessage, "fullMessage for case: " + name);

            List<String> expectedLint = new ArrayList<>();
            for (JsonElement lint : testCase.getAsJsonArray("lint")) {
                JsonObject item = lint.getAsJsonObject();
                expectedLint.add(text(item, "level") + ": " + text(item, "message"));
            }
            List<String> actualLint = new ArrayList<>();
            for (ValidationIssue issue : CommitFormatter.validate(data)) {
                actualLint.add(issue.level + ": " + issue.message);
            }
            assertEquals(expectedLint, actualLint, "lint for case: " + name);
        }
    }

    private static CommitData dataFrom(JsonObject json) {
        CommitData data = new CommitData();
        data.type = text(json, "type");
        data.scope = text(json, "scope");
        data.breaking = bool(json, "isBreaking");
        data.description = text(json, "description");
        data.body = text(json, "body");
        data.breakingDescription = text(json, "breakingDescription");
        data.useGitmoji = bool(json, "useGitmoji");
        data.gitmoji = text(json, "gitmoji");
        data.gitmojiFormat = text(json, "gitmojiFormat");
        data.gitmojiPosition = text(json, "gitmojiPosition");

        JsonArray issues = array(json, "issues");
        if (issues != null) {
            for (JsonElement issue : issues) {
                JsonObject item = issue.getAsJsonObject();
                data.issues.add(new CommitData.Issue(text(item, "action"), text(item, "reference")));
            }
        }
        JsonArray coAuthors = array(json, "coAuthors");
        if (coAuthors != null) {
            for (JsonElement author : coAuthors) {
                JsonObject item = author.getAsJsonObject();
                data.coAuthors.add(new CommitData.CoAuthor(text(item, "name"), text(item, "email")));
            }
        }
        JsonArray footers = array(json, "customFooters");
        if (footers != null) {
            for (JsonElement footer : footers) {
                JsonObject item = footer.getAsJsonObject();
                data.customFooters.add(new CommitData.Footer(text(item, "token"), text(item, "value")));
            }
        }
        return data;
    }

    private static List<String> stringArray(JsonObject object, String field) {
        List<String> values = new ArrayList<>();
        JsonArray array = array(object, field);
        if (array != null) {
            for (JsonElement element : array) {
                values.add(element.isJsonPrimitive() ? element.getAsString() : element.toString());
            }
        }
        return values;
    }

    private static JsonArray array(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : null;
    }

    private static String text(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static boolean bool(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsBoolean();
    }
}