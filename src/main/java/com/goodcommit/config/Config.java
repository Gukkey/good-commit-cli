package com.goodcommit.config;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import com.goodcommit.ai.AiProvider;
import com.goodcommit.ai.AiProviders;
import com.goodcommit.ai.OpenCodeClient;
import com.goodcommit.commit.CommitData;
import com.goodcommit.constants.CommitTypes;

/**
 * Settings stored in {@code ~/.good-commit/config.properties}, including the OpenCode API key,
 * the chosen plan and model, gitmoji preferences and the cached scopes.
 */
public final class Config {

    public static final String KEY_API_KEY = "opencode.api.key";
    public static final String KEY_PLAN = "opencode.plan";
    public static final String KEY_MODEL = "opencode.model";
    public static final String KEY_PROMPT_MODEL_EACH_TIME = "opencode.prompt-model-each-time";
    public static final String KEY_INSTRUCTIONS_FILE = "ai.instructions.file";
    public static final String KEY_GITMOJI_ENABLED = "gitmoji.enabled";
    public static final String KEY_GITMOJI_FORMAT = "gitmoji.format";
    public static final String KEY_GITMOJI_POSITION = "gitmoji.position";
    public static final String KEY_CACHED_SCOPES = "cached.scopes";
    public static final String KEY_PROVIDER = "ai.provider";

    private static final String INSTRUCTIONS_TEMPLATE =
            "# Commit message instructions for good-commit\n"
            + "#\n"
            + "# Anything you write here on lines that do NOT start with # is sent to the\n"
            + "# model as extra style guidance when it drafts a commit message.\n"
            + "# The fixed Conventional Commits rules always win if there is a conflict.\n"
            + "# Lines starting with # are comments for you and are not sent.\n"
            + "#\n"
            + "# Ideas for what to put here:\n"
            + "# - Prefer scopes from this list: api, auth, ui, core\n"
            + "# - Keep bodies to at most two short sentences.\n"
            + "# - Write the body as bullet points.\n"
            + "# - Never add co-authors unless the diff names them.\n"
            + "#\n"
            + "# Example messages we like:\n"
            + "# feat(api): add pagination to the users endpoint\n"
            + "\n";

    private static final String ENV_API_KEY = "OPENCODE_API_KEY";

    private final Path file;
    private final Properties properties = new Properties();

    private Config(Path file) {
        this.file = file;
    }

    /** Loads the settings file if it exists. Never throws for a missing or unreadable file. */
    public static Config load() {
        Config config = new Config(defaultFile());
        if (Files.isRegularFile(config.file)) {
            try (java.io.InputStream input = Files.newInputStream(config.file)) {
                config.properties.load(input);
            } catch (IOException | IllegalArgumentException ignored) {
                // A broken settings file should not stop the CLI; defaults are used instead.
            }
        }
        return config;
    }

    public static Path defaultFile() {
        return homeDir().resolve(".good-commit").resolve("config.properties");
    }

    private static Path homeDir() {
        String home = System.getProperty("user.home");
        if (home == null || home.trim().isEmpty()) {
            home = System.getenv("HOME");
        }
        return home == null || home.trim().isEmpty() ? Paths.get(".") : Paths.get(home);
    }

    public Path file() {
        return file;
    }

    public String get(String key) {
        String value = properties.getProperty(key);
        return value == null ? "" : value.trim();
    }

    public void set(String key, String value) {
        if (value == null || value.trim().isEmpty()) {
            properties.remove(key);
        } else {
            properties.setProperty(key, value.trim());
        }
    }

    public void remove(String key) {
        properties.remove(key);
    }

    public boolean save() {
        try {
            Path dir = file.getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            Path temp = file.resolveSibling(file.getFileName().toString() + ".tmp");
            try (OutputStream output = Files.newOutputStream(temp)) {
                properties.store(output, "good-commit settings");
            }
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            restrictPermissions(file);
            return true;
        } catch (IOException e) {
            System.err.println("Could not save settings to " + file + ": " + e.getMessage());
            return false;
        }
    }

    /** Best-effort tightening of the settings file permissions to the current user only. */
    public static void restrictPermissions(Path path) {
        try {
            if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                Files.setPosixFilePermissions(path,
                        EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
            }
        } catch (Exception ignored) {
            // Permissions support varies by filesystem; the key prompt warns about plain-text storage.
        }
        try {
            AclFileAttributeView view = Files.getFileAttributeView(path, AclFileAttributeView.class);
            if (view != null) {
                UserPrincipal owner = view.getOwner();
                AclEntry entry = AclEntry.newBuilder()
                        .setType(AclEntryType.ALLOW)
                        .setPrincipal(owner)
                        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
                        .build();
                List<AclEntry> entries = new ArrayList<>();
                entries.add(entry);
                view.setAcl(entries);
            }
        } catch (Exception ignored) {
            // ACL support varies by filesystem; see the note above.
        }
    }

    // --- Provider settings -------------------------------------------------

    public String getProvider() {
        String value = get(KEY_PROVIDER);
        return value.isEmpty() ? "opencode" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public void setProvider(String provider) {
        set(KEY_PROVIDER, AiProviders.normalizeProvider(provider));
    }

    public static String normalizeProvider(String provider) {
        return AiProviders.normalizeProvider(provider);
    }

    // --- OpenCode / provider settings --------------------------------------

    private static String providerKey(String provider, String suffix) {
        String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        return p + "." + suffix;
    }

    public static String envApiKeyVar(String provider) {
        String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if ("claude".equals(p)) {
            return "ANTHROPIC_API_KEY";
        }
        if ("codex".equals(p)) {
            return "CODEX_API_KEY";
        }
        return "OPENCODE_API_KEY";
    }

    public boolean hasEnvApiKey(String provider) {
        String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if ("codex".equals(p)) {
            String codex = System.getenv("CODEX_API_KEY");
            String openai = System.getenv("OPENAI_API_KEY");
            return (codex != null && !codex.trim().isEmpty())
                    || (openai != null && !openai.trim().isEmpty());
        }
        String env = System.getenv(envApiKeyVar(p));
        return env != null && !env.trim().isEmpty();
    }

    /** The API key from the environment if set, otherwise the saved one, otherwise empty. */
    public String getApiKey(String provider) {
        String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if ("codex".equals(p)) {
            String codex = System.getenv("CODEX_API_KEY");
            if (codex != null && !codex.trim().isEmpty()) {
                return codex.trim();
            }
            String openai = System.getenv("OPENAI_API_KEY");
            if (openai != null && !openai.trim().isEmpty()) {
                return openai.trim();
            }
        } else {
            String env = System.getenv(envApiKeyVar(p));
            if (env != null && !env.trim().isEmpty()) {
                return env.trim();
            }
        }
        return get(providerKey(p, "api.key"));
    }

    public boolean hasStoredApiKey(String provider) {
        return !get(providerKey(provider, "api.key")).isEmpty();
    }

    public boolean hasApiKey(String provider) {
        return !getApiKey(provider).isEmpty();
    }

    public void setApiKey(String provider, String apiKey) {
        set(providerKey(provider, "api.key"), apiKey);
    }

    public void clearApiKey(String provider) {
        remove(providerKey(provider, "api.key"));
    }

    /** The API key for the currently selected provider. */
    public String getApiKey() {
        return getApiKey(getProvider());
    }

    public boolean hasEnvApiKey() {
        return hasEnvApiKey(getProvider());
    }

    public boolean hasStoredApiKey() {
        return hasStoredApiKey(getProvider());
    }

    public boolean hasApiKey() {
        return hasApiKey(getProvider());
    }

    public void setApiKey(String apiKey) {
        setApiKey(getProvider(), apiKey);
    }

    public void clearApiKey() {
        clearApiKey(getProvider());
    }

    /** Normalizes a plan for the given provider. */
    public static String normalizePlan(String provider, String plan) {
        if (plan == null) {
            return null;
        }
        String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        String normalized = plan.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        if ("opencode".equals(p)) {
            return "go".equals(normalized) || "zen".equals(normalized) ? normalized : null;
        }
        return normalized;
    }

    /** The saved plan for the provider, or {@code null} when none was chosen yet. */
    public String getPlanExplicit(String provider) {
        return normalizePlan(provider, get(providerKey(provider, "plan")));
    }

    /** The plan to use for the provider. */
    public String getPlan(String provider) {
        String plan = getPlanExplicit(provider);
        String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if (plan == null) {
            return "opencode".equals(p) ? "zen" : "";
        }
        return plan;
    }

    public void setPlan(String provider, String plan) {
        set(providerKey(provider, "plan"), normalizePlan(provider, plan));
    }

    public void clearPlan(String provider) {
        remove(providerKey(provider, "plan"));
    }

    /** The saved plan ({@code go} or {@code zen}), or {@code null} when none was chosen yet. */
    public String getPlanExplicit() {
        return getPlanExplicit(getProvider());
    }

    /** The plan to use: the saved one, or {@code zen} when none was chosen yet. */
    public String getPlan() {
        return getPlan(getProvider());
    }

    public void setPlan(String plan) {
        setPlan(getProvider(), plan);
    }

    public void clearPlan() {
        clearPlan(getProvider());
    }

    public boolean hasModel(String provider) {
        return !get(providerKey(provider, "model")).isEmpty();
    }

    public String getModel(String provider) {
        String model = get(providerKey(provider, "model"));
        if (model.isEmpty()) {
            String p = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
            return "opencode".equals(p) ? OpenCodeClient.DEFAULT_MODEL : "";
        }
        return model;
    }

    public void setModel(String provider, String model) {
        set(providerKey(provider, "model"), model);
    }

    public boolean hasModel() {
        return hasModel(getProvider());
    }

    public String getModel() {
        return getModel(getProvider());
    }

    public void setModel(String model) {
        setModel(getProvider(), model);
    }



    public boolean isPromptModelEachTime() {
        return Boolean.parseBoolean(get(KEY_PROMPT_MODEL_EACH_TIME));
    }

    public void setPromptModelEachTime(boolean prompt) {
        set(KEY_PROMPT_MODEL_EACH_TIME, Boolean.toString(prompt));
    }

    /**
     * The file holding extra commit-message instructions: the path from
     * {@code ai.instructions.file} when set (relative paths resolve against the home
     * directory), otherwise {@code ~/.good-commit/instructions.md}.
     */
    public Path instructionsFile() {
        String configured = get(KEY_INSTRUCTIONS_FILE);
        if (!configured.isEmpty()) {
            Path path = Paths.get(configured);
            return path.isAbsolute() ? path : homeDir().resolve(path);
        }
        return homeDir().resolve(".good-commit").resolve("instructions.md");
    }

    /**
     * Creates a starter instructions file when none exists yet. Returns true when a new
     * template was written; an existing file is never overwritten.
     */
    public boolean ensureInstructionsTemplate() {
        Path target = instructionsFile();
        if (Files.isRegularFile(target)) {
            return false;
        }
        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(target, INSTRUCTIONS_TEMPLATE.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            System.err.println("Could not create instructions file at " + target + ": " + e.getMessage());
            return false;
        }
    }

    public static String normalizePlan(String plan) {
        return normalizePlan("opencode", plan);
    }

    /** Masks a key for display, keeping the first and last four characters. */
    public static String maskKey(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        String bullets = "\u2022\u2022\u2022\u2022";
        if (key.length() <= 8) {
            return bullets;
        }
        return key.substring(0, 4) + bullets + key.substring(key.length() - 4);
    }

    // --- Gitmoji preferences ------------------------------------------------

    public boolean isGitmojiEnabled() {
        String value = get(KEY_GITMOJI_ENABLED);
        return value.isEmpty() || Boolean.parseBoolean(value);
    }

    public void setGitmojiEnabled(boolean enabled) {
        set(KEY_GITMOJI_ENABLED, Boolean.toString(enabled));
    }

    public String getGitmojiFormat() {
        String format = get(KEY_GITMOJI_FORMAT).toLowerCase(Locale.ROOT);
        return "code".equals(format) ? "code" : "emoji";
    }

    public void setGitmojiFormat(String format) {
        set(KEY_GITMOJI_FORMAT, "code".equalsIgnoreCase(format) ? "code" : "emoji");
    }

    public String getGitmojiPosition() {
        String position = get(KEY_GITMOJI_POSITION).toLowerCase(Locale.ROOT);
        return "before-type".equals(position) ? "before-type" : "after-type";
    }

    public void setGitmojiPosition(String position) {
        set(KEY_GITMOJI_POSITION, "before-type".equalsIgnoreCase(position) ? "before-type" : "after-type");
    }

    // --- Cached scopes --------------------------------------------------------

    public List<String> getCachedScopes() {
        String stored = get(KEY_CACHED_SCOPES);
        List<String> scopes = new ArrayList<>();
        if (!stored.isEmpty()) {
            for (String scope : stored.split(",")) {
                String clean = CommitData.normalizeScope(scope);
                if (!clean.isEmpty() && !containsIgnoreCase(scopes, clean)) {
                    scopes.add(clean);
                }
            }
            return scopes;
        }
        return new ArrayList<>(CommitTypes.COMMON_SCOPES_PRESETS);
    }

    /** Remembers a scope for next time. Returns false when the settings could not be saved. */
    public boolean addScope(String scope) {
        String clean = CommitData.normalizeScope(scope);
        if (clean.isEmpty()) {
            return true;
        }
        List<String> scopes = getCachedScopes();
        scopes.removeIf(existing -> existing.equalsIgnoreCase(clean));
        scopes.add(0, clean);
        set(KEY_CACHED_SCOPES, String.join(",", scopes));
        return save();
    }

    private static boolean containsIgnoreCase(List<String> values, String wanted) {
        for (String value : values) {
            if (value.equalsIgnoreCase(wanted)) {
                return true;
            }
        }
        return false;
    }
}