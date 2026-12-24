package com.goodcommit.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import com.goodcommit.commit.CommitData;
import com.goodcommit.config.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CommitMessageGeneratorTest {

    private String previousHome;

    @BeforeEach
    void rememberHome() {
        previousHome = System.getProperty("user.home");
    }

    @AfterEach
    void restoreHome() {
        if (previousHome == null) {
            System.clearProperty("user.home");
        } else {
            System.setProperty("user.home", previousHome);
        }
    }

    @Test
    void parsesAndCleansModelReplies(@TempDir Path home) {
        System.setProperty("user.home", home.toString());
        CommitMessageGenerator generator = new CommitMessageGenerator(new OpenCodeClient(), Config.load());

        CommitData data = generator.parse("```json\n{"
                + "\"type\":\"feat\",\"scope\":\"User Auth\","
                + "\"description\":\"Add remembered scopes.\",\"body\":\"Scopes are saved locally.\","
                + "\"breaking\":false,\"breakingDescription\":\"\","
                + "\"issues\":[{\"action\":\"closes\",\"reference\":\"42\"}],"
                + "\"coAuthors\":[{\"name\":\"Ada Lovelace\",\"email\":\"ada@example.com\"}],"
                + "\"customFooters\":[{\"token\":\"Reviewed-by\",\"value\":\"Grace Hopper\"}],"
                + "\"gitmoji\":\":sparkles:\"}\n```");

        assertEquals("feat", data.type);
        assertEquals("user-auth", data.scope);
        assertEquals("add remembered scopes", data.description);
        assertEquals("Scopes are saved locally.", data.body);
        assertEquals(":sparkles:", data.gitmoji);
        assertEquals(1, data.issues.size());
        assertEquals("Closes", data.issues.get(0).action);
        assertEquals(1, data.coAuthors.size());
        assertEquals(1, data.customFooters.size());
    }

    @Test
    void rejectsUnknownTypes(@TempDir Path home) {
        System.setProperty("user.home", home.toString());
        CommitMessageGenerator generator = new CommitMessageGenerator(new OpenCodeClient(), Config.load());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> generator.parse("{\"type\":\"wat\",\"scope\":\"\",\"description\":\"do a thing\"}"));

        assertTrue(error.getMessage().contains("unknown type"), error.getMessage());
    }

    @Test
    void breakingDescriptionImpliesBreaking(@TempDir Path home) {
        System.setProperty("user.home", home.toString());
        CommitMessageGenerator generator = new CommitMessageGenerator(new OpenCodeClient(), Config.load());

        CommitData data = generator.parse("{\"type\":\"fix\",\"scope\":\"api\","
                + "\"description\":\"rename the retry option\",\"breakingDescription\":\"The old option was removed.\"}");

        assertTrue(data.breaking);
        assertEquals(":boom:", data.gitmoji);
    }

    @Test
    void readInstructionsStripsCommentsAndToleratesMissingFiles(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("instructions.md");
        Files.writeString(file, "# a comment for the user\nUse scopes from api\n  # indented comment\nKeep bodies short.\n");

        assertEquals("Use scopes from api\nKeep bodies short.", CommitMessageGenerator.readInstructions(file));
        assertEquals("", CommitMessageGenerator.readInstructions(dir.resolve("missing.md")));
    }

    @Test
    void readInstructionsTruncatesLongFiles(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("long.md");
        Files.writeString(file, "a".repeat(5000));

        assertEquals(4000, CommitMessageGenerator.readInstructions(file).length());
    }

    @Test
    void systemPromptIncludesInstructionsWithoutComments(@TempDir Path home) throws Exception {
        System.setProperty("user.home", home.toString());
        Config config = Config.load();
        Path target = config.instructionsFile();
        Files.createDirectories(target.getParent());
        Files.writeString(target, "# secret comment\nPrefer scopes from api and auth.\n");
        CommitMessageGenerator generator = new CommitMessageGenerator(new OpenCodeClient(), config);

        String prompt = generator.systemPromptWithInstructions();

        assertTrue(prompt.contains("Prefer scopes from api and auth."), prompt);
        assertTrue(prompt.contains("the rules above win"), prompt);
        assertFalse(prompt.contains("secret comment"), prompt);
    }
}