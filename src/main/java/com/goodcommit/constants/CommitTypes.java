package com.goodcommit.constants;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Conventional commit types, ported from the good-commit website. */
public final class CommitTypes {

    /** One conventional commit type. */
    public static final class CommitType {
        public final String type;
        public final String title;
        /** The semantic version bump the type implies: MINOR, PATCH or NONE. */
        public final String semver;
        public final String description;
        public final String example;

        CommitType(String type, String title, String semver, String description, String example) {
            this.type = type;
            this.title = title;
            this.semver = semver;
            this.description = description;
            this.example = example;
        }

        @Override
        public String toString() {
            return type;
        }
    }

    public static final List<CommitType> ALL = Collections.unmodifiableList(Arrays.asList(
            new CommitType("feat", "Features", "MINOR", "A new feature for the user or system", "feat(auth): add OAuth2 login with GitHub"),
            new CommitType("fix", "Bug Fixes", "PATCH", "A bug fix for the user or system", "fix(api): handle null pointer when token expires"),
            new CommitType("docs", "Documentation", null, "Documentation only changes", "docs(readme): update installation instructions"),
            new CommitType("style", "Styles", null, "Formatting, missing semi-colons, whitespace (no code change)", "style: format imports and run prettier"),
            new CommitType("refactor", "Code Refactoring", null, "A code change that neither fixes a bug nor adds a feature", "refactor(cart): simplify checkout state reducer"),
            new CommitType("perf", "Performance", null, "A code change that improves performance", "perf(db): add index to user email search query"),
            new CommitType("test", "Tests", null, "Adding missing tests or correcting existing tests", "test(auth): add unit test suite for JWT decoder"),
            new CommitType("build", "Build System", null, "Changes that affect the build system or external dependencies", "build: upgrade vite to version 6.0"),
            new CommitType("ci", "CI / CD", null, "Changes to CI configuration files and scripts", "ci(github): add workflow for running e2e cypress tests"),
            new CommitType("chore", "Chores", null, "Other changes that do not modify src or test files", "chore: update license copyright year to 2026"),
            new CommitType("revert", "Reverts", null, "Reverts a previous commit", "revert: revert \"feat(auth): add biometric auth\"")
    ));

    /** Scopes that are offered the first time, before anything was saved. */
    public static final List<String> COMMON_SCOPES_PRESETS = Collections.unmodifiableList(Arrays.asList(
            "api", "auth", "ui", "core", "db", "deps", "config", "router", "components", "styles", "hooks", "utils", "docs", "i18n", "nav"
    ));

    /** Words that can start an issue footer. */
    public static final List<String> ISSUE_ACTIONS = Collections.unmodifiableList(Arrays.asList(
            "Closes", "Fixes", "Resolves", "Refs", "See also"
    ));

    /** Finds a type by name, ignoring case and surrounding spaces, or returns null when there is none. */
    public static CommitType find(String type) {
        if (type == null) {
            return null;
        }
        String wanted = type.trim().toLowerCase(Locale.ROOT);
        for (CommitType commitType : ALL) {
            if (commitType.type.equals(wanted)) {
                return commitType;
            }
        }
        return null;
    }

    /** Lists the type names, for example for an error message. */
    public static String names() {
        StringBuilder names = new StringBuilder();
        for (CommitType commitType : ALL) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(commitType.type);
        }
        return names.toString();
    }

    private CommitTypes() {
    }
}
