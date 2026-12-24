package com.goodcommit.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {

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
    void settingsRoundTripThroughTheFile(@TempDir Path home) {
        System.setProperty("user.home", home.toString());

        Config config = Config.load();
        config.setApiKey("test-key-123456789");
        config.setPlan("go");
        config.setModel("glm-5.3-flash");
        assertTrue(config.save());

        Config loaded = Config.load();
        assertEquals("test-key-123456789", loaded.get("opencode.api.key"));
        assertEquals("go", loaded.getPlanExplicit());
        assertEquals("glm-5.3-flash", loaded.getModel());
    }

    @Test
    void scopesAreRememberedNewestFirst(@TempDir Path home) {
        System.setProperty("user.home", home.toString());

        Config config = Config.load();
        assertTrue(config.addScope("Auth"));
        assertTrue(config.addScope("billing"));

        Config loaded = Config.load();
        assertEquals("billing", loaded.getCachedScopes().get(0));
        assertEquals("auth", loaded.getCachedScopes().get(1));
    }

    @Test
    void defaultsAreSensible(@TempDir Path home) {
        System.setProperty("user.home", home.toString());

        Config config = Config.load();
        assertEquals("deepseek-v4.1-flash", config.getModel());
        assertEquals("zen", config.getPlan());
        assertTrue(config.isGitmojiEnabled());
        assertFalse(config.hasStoredApiKey());
        assertEquals("abcd\u2022\u2022\u2022\u202289ef", Config.maskKey("abcdef89ef"));
    }

    @Test
    void instructionsFileDefaultsAndTemplate(@TempDir Path home) throws Exception {
        System.setProperty("user.home", home.toString());

        Config config = Config.load();
        assertEquals(home.resolve(".good-commit").resolve("instructions.md"), config.instructionsFile());
        assertTrue(config.ensureInstructionsTemplate());
        assertTrue(Files.isRegularFile(config.instructionsFile()));
        assertFalse(config.ensureInstructionsTemplate());

        config.set(Config.KEY_INSTRUCTIONS_FILE, "custom/my-instructions.md");
        assertEquals(home.resolve("custom/my-instructions.md"), config.instructionsFile());
    }
}