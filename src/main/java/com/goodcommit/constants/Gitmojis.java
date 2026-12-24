package com.goodcommit.constants;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gitmoji catalog following the gitmoji.dev specification, ported from the good-commit website
 * so that both produce the same commit header for the same input.
 */
public final class Gitmojis {

    /** One gitmoji of the catalog. */
    public static final class Gitmoji {
        public final String emoji;
        public final String code;
        public final String description;
        public final String name;
        /** "major", "minor" or "patch" when the gitmoji implies a semantic version bump, else null. */
        public final String semver;
        public final List<String> types;

        Gitmoji(String emoji, String code, String description, String name, String semver, List<String> types) {
            this.emoji = emoji;
            this.code = code;
            this.description = description;
            this.name = name;
            this.semver = semver;
            this.types = Collections.unmodifiableList(new ArrayList<>(types));
        }

        @Override
        public String toString() {
            return emoji + " " + code;
        }
    }

    public static final List<Gitmoji> ALL = Collections.unmodifiableList(Arrays.asList(
            new Gitmoji("\u2728", ":sparkles:", "Introduce new features.", "sparkles", "minor", Arrays.asList("feat")),
            new Gitmoji("\ud83d\udc1b", ":bug:", "Fix a bug.", "bug", "patch", Arrays.asList("fix")),
            new Gitmoji("\ud83d\udca5", ":boom:", "Introduce breaking changes.", "boom", "major", Arrays.asList("feat", "fix")),
            new Gitmoji("\ud83d\udcdd", ":memo:", "Add or update documentation.", "memo", null, Arrays.asList("docs")),
            new Gitmoji("\ud83c\udfa8", ":art:", "Improve structure / format of the code.", "art", null, Arrays.asList("style")),
            new Gitmoji("\ud83d\udc84", ":lipstick:", "Add or update the UI and style files.", "lipstick", "patch", Arrays.asList("style", "feat")),
            new Gitmoji("\u267b\ufe0f", ":recycle:", "Refactor code.", "recycle", null, Arrays.asList("refactor")),
            new Gitmoji("\u26a1\ufe0f", ":zap:", "Improve performance.", "zap", "patch", Arrays.asList("perf")),
            new Gitmoji("\u2705", ":white_check_mark:", "Add, update, or pass tests.", "white-check-mark", null, Arrays.asList("test")),
            new Gitmoji("\ud83e\uddea", ":test_tube:", "Add a failing test.", "test-tube", null, Arrays.asList("test")),
            new Gitmoji("\ud83d\udce6\ufe0f", ":package:", "Add or update compiled files or packages.", "package", "patch", Arrays.asList("build")),
            new Gitmoji("\ud83d\udc77", ":construction_worker:", "Add or update CI build system.", "construction-worker", null, Arrays.asList("ci")),
            new Gitmoji("\ud83d\udd27", ":wrench:", "Add or update configuration files.", "wrench", "patch", Arrays.asList("chore")),
            new Gitmoji("\ud83d\udd28", ":hammer:", "Add or update development scripts.", "hammer", null, Arrays.asList("chore", "build")),
            new Gitmoji("\u23ea\ufe0f", ":rewind:", "Revert changes.", "rewind", "patch", Arrays.asList("revert")),
            new Gitmoji("\ud83d\udd12\ufe0f", ":lock:", "Fix security or privacy issues.", "lock", "patch", Arrays.asList("fix")),
            new Gitmoji("\ud83d\udd10", ":closed_lock_with_key:", "Add or update secrets.", "closed-lock-with-key", null, Arrays.asList("chore")),
            new Gitmoji("\ud83d\udea8", ":rotating_light:", "Fix compiler / linter warnings.", "rotating-light", null, Arrays.asList("style", "fix")),
            new Gitmoji("\u2b06\ufe0f", ":arrow_up:", "Upgrade dependencies.", "arrow-up", "patch", Arrays.asList("build")),
            new Gitmoji("\u2b07\ufe0f", ":arrow_down:", "Downgrade dependencies.", "arrow-down", "patch", Arrays.asList("build")),
            new Gitmoji("\u2795", ":heavy_plus_sign:", "Add a dependency.", "heavy-plus-sign", "patch", Arrays.asList("build")),
            new Gitmoji("\u2796", ":heavy_minus_sign:", "Remove a dependency.", "heavy-minus-sign", "patch", Arrays.asList("build")),
            new Gitmoji("\ud83d\udccc", ":pushpin:", "Pin dependencies to specific versions.", "pushpin", "patch", Arrays.asList("build")),
            new Gitmoji("\ud83d\ude80", ":rocket:", "Deploy stuff.", "rocket", null, Arrays.asList("ci", "build")),
            new Gitmoji("\ud83c\udf89", ":tada:", "Begin a project.", "tada", null, Arrays.asList("chore", "feat")),
            new Gitmoji("\ud83d\udd25", ":fire:", "Remove code or files.", "fire", null, Arrays.asList("refactor", "chore")),
            new Gitmoji("\ud83e\ude79", ":adhesive_bandage:", "Simple fix for a non-critical issue.", "adhesive-bandage", "patch", Arrays.asList("fix")),
            new Gitmoji("\ud83d\udea7", ":construction:", "Work in progress.", "construction", null, Arrays.asList("chore")),
            new Gitmoji("\ud83c\udf10", ":globe_with_meridians:", "Internationalization and localization.", "globe-with-meridians", "patch", Arrays.asList("feat", "fix")),
            new Gitmoji("\u267f\ufe0f", ":wheelchair:", "Improve accessibility.", "wheelchair", "patch", Arrays.asList("feat", "style")),
            new Gitmoji("\ud83d\udcf1", ":iphone:", "Work on responsive design.", "iphone", "patch", Arrays.asList("style", "feat")),
            new Gitmoji("\ud83d\udcab", ":dizzy:", "Add or update animations and transitions.", "dizzy", "patch", Arrays.asList("style", "feat")),
            new Gitmoji("\ud83d\uddc3\ufe0f", ":card_file_box:", "Perform database related changes.", "card-file-box", "patch", Arrays.asList("feat", "chore")),
            new Gitmoji("\ud83c\udf31", ":seedling:", "Add or update seed files.", "seedling", null, Arrays.asList("chore")),
            new Gitmoji("\ud83c\udff7\ufe0f", ":label:", "Add or update types.", "label", "patch", Arrays.asList("chore", "refactor")),
            new Gitmoji("\ud83d\udd0d\ufe0f", ":mag:", "Improve SEO.", "mag", "patch", Arrays.asList("feat", "perf")),
            new Gitmoji("\ud83d\udcc8", ":chart_with_upwards_trend:", "Add or update analytics or track code.", "chart-with-upwards-trend", "patch", Arrays.asList("feat")),
            new Gitmoji("\ud83e\ude7a", ":stethoscope:", "Add or update healthcheck.", "stethoscope", null, Arrays.asList("ci", "feat")),
            new Gitmoji("\ud83d\udca1", ":bulb:", "Add or update comments in source code.", "bulb", null, Arrays.asList("docs")),
            new Gitmoji("\ud83d\udc65", ":busts_in_silhouette:", "Add or update contributor(s).", "busts-in-silhouette", null, Arrays.asList("docs")),
            new Gitmoji("\ud83d\udd00", ":twisted_rightwards_arrows:", "Merge branches.", "twisted-rightwards-arrows", null, Arrays.asList("chore")),
            new Gitmoji("\ud83d\udc33", ":whale:", "Work about Docker.", "whale", null, Arrays.asList("chore", "ci")),
            new Gitmoji("\ud83d\ude91\ufe0f", ":ambulance:", "Critical hotfix.", "ambulance", "patch", Arrays.asList("fix")),
            new Gitmoji("\ud83d\udd16", ":bookmark:", "Release / Version tags.", "bookmark", null, Arrays.asList("chore", "build")),
            new Gitmoji("\ud83d\udc9a", ":green_heart:", "Fix CI Build.", "green-heart", null, Arrays.asList("ci", "fix")),
            new Gitmoji("\u270f\ufe0f", ":pencil2:", "Fix typos.", "pencil2", "patch", Arrays.asList("docs", "fix")),
            new Gitmoji("\ud83d\udca9", ":poop:", "Write bad code that needs to be improved.", "poop", null, Arrays.asList("refactor", "chore")),
            new Gitmoji("\ud83d\udc7d\ufe0f", ":alien:", "Update code due to external API changes.", "alien", "patch", Arrays.asList("fix", "refactor")),
            new Gitmoji("\ud83d\ude9a", ":truck:", "Move or rename resources (e.g.: files, paths, routes).", "truck", null, Arrays.asList("refactor", "chore")),
            new Gitmoji("\ud83d\udcc4", ":page_facing_up:", "Add or update license.", "page-facing-up", null, Arrays.asList("docs")),
            new Gitmoji("\ud83c\udf71", ":bento:", "Add or update assets.", "bento", "patch", Arrays.asList("feat", "style")),
            new Gitmoji("\ud83c\udf7b", ":beers:", "Write code drunkenly.", "beers", null, Arrays.asList("chore")),
            new Gitmoji("\ud83d\udcac", ":speech_balloon:", "Add or update text and literals.", "speech-balloon", "patch", Arrays.asList("docs", "feat")),
            new Gitmoji("\ud83d\udd0a", ":loud_sound:", "Add or update logs.", "loud-sound", null, Arrays.asList("feat", "chore")),
            new Gitmoji("\ud83d\udd07", ":mute:", "Remove logs.", "mute", null, Arrays.asList("chore", "refactor")),
            new Gitmoji("\ud83d\udeb8", ":children_crossing:", "Improve user experience / usability.", "children-crossing", "patch", Arrays.asList("feat", "style")),
            new Gitmoji("\ud83c\udfd7\ufe0f", ":building_construction:", "Make architectural changes.", "building-construction", null, Arrays.asList("refactor", "build")),
            new Gitmoji("\ud83e\udd21", ":clown_face:", "Mock things.", "clown-face", null, Arrays.asList("test")),
            new Gitmoji("\ud83e\udd5a", ":egg:", "Add or update an easter egg.", "egg", "patch", Arrays.asList("feat")),
            new Gitmoji("\ud83d\ude48", ":see_no_evil:", "Add or update a .gitignore file.", "see-no-evil", null, Arrays.asList("chore")),
            new Gitmoji("\ud83d\udcf8", ":camera_flash:", "Add or update snapshots.", "camera-flash", null, Arrays.asList("test")),
            new Gitmoji("\u2697\ufe0f", ":alembic:", "Perform experiments.", "alembic", "patch", Arrays.asList("test", "feat")),
            new Gitmoji("\ud83d\udea9", ":triangular_flag_on_post:", "Add, update, or remove feature flags.", "triangular-flag-on-post", "patch", Arrays.asList("feat")),
            new Gitmoji("\ud83e\udd45", ":goal_net:", "Catch errors.", "goal-net", "patch", Arrays.asList("fix")),
            new Gitmoji("\ud83d\uddd1\ufe0f", ":wastebasket:", "Deprecate code that needs to be cleaned up.", "wastebasket", "patch", Arrays.asList("refactor", "chore")),
            new Gitmoji("\ud83d\udec2", ":passport_control:", "Work on code related to authorization, roles and permissions.", "passport-control", "patch", Arrays.asList("feat", "fix")),
            new Gitmoji("\ud83e\uddd0", ":monocle_face:", "Data exploration/inspection.", "monocle-face", null, Arrays.asList("chore", "docs")),
            new Gitmoji("\u26b0\ufe0f", ":coffin:", "Remove dead code.", "coffin", null, Arrays.asList("refactor", "chore")),
            new Gitmoji("\ud83d\udc54", ":necktie:", "Add or update business logic.", "necktie", "patch", Arrays.asList("feat")),
            new Gitmoji("\ud83e\uddf1", ":bricks:", "Infrastructure related changes.", "bricks", null, Arrays.asList("build", "ci", "chore")),
            new Gitmoji("\ud83e\uddd1\u200d\ud83d\udcbb", ":technologist:", "Improve developer experience.", "technologist", null, Arrays.asList("chore", "docs")),
            new Gitmoji("\ud83d\udcb8", ":money_with_wings:", "Add sponsorships or money related infrastructure.", "money-with-wings", null, Arrays.asList("chore")),
            new Gitmoji("\ud83e\uddf5", ":thread:", "Add or update code related to multithreading or concurrency.", "thread", null, Arrays.asList("feat", "perf", "refactor")),
            new Gitmoji("\ud83e\uddba", ":safety_vest:", "Add or update code related to validation.", "safety-vest", null, Arrays.asList("feat", "fix")),
            new Gitmoji("\u2708\ufe0f", ":airplane:", "Improve offline support.", "airplane", null, Arrays.asList("feat")),
            new Gitmoji("\ud83e\udd96", ":t-rex:", "Code that adds backwards compatibility.", "t-rex", null, Arrays.asList("feat", "fix"))
    ));

    /** The gitmoji that fits each conventional commit type. */
    private static final Map<String, String> TYPE_TO_GITMOJI = new LinkedHashMap<>();

    static {
            TYPE_TO_GITMOJI.put("feat", ":sparkles:");
            TYPE_TO_GITMOJI.put("fix", ":bug:");
            TYPE_TO_GITMOJI.put("docs", ":memo:");
            TYPE_TO_GITMOJI.put("style", ":art:");
            TYPE_TO_GITMOJI.put("refactor", ":recycle:");
            TYPE_TO_GITMOJI.put("perf", ":zap:");
            TYPE_TO_GITMOJI.put("test", ":white_check_mark:");
            TYPE_TO_GITMOJI.put("build", ":package:");
            TYPE_TO_GITMOJI.put("ci", ":construction_worker:");
            TYPE_TO_GITMOJI.put("chore", ":wrench:");
            TYPE_TO_GITMOJI.put("revert", ":rewind:");
    }

    public static final String BREAKING_GITMOJI = ":boom:";

    /** The gitmoji that fits a commit type, or null when the type has none. */
    public static String forType(String type) {
        return type == null ? null : TYPE_TO_GITMOJI.get(type);
    }

    /** Finds a gitmoji by code, emoji or name, or returns null when there is none. */
    public static Gitmoji find(String value) {
        if (value == null) {
            return null;
        }
        String wanted = value.trim();
        for (Gitmoji gitmoji : ALL) {
            if (gitmoji.code.equals(wanted) || gitmoji.emoji.equals(wanted) || gitmoji.name.equals(wanted)) {
                return gitmoji;
            }
        }
        return null;
    }

    private Gitmojis() {
    }
}
