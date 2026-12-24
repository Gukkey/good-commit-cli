package com.goodcommit.helpers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.goodcommit.commit.CommitData;
import com.goodcommit.commit.ValidationIssue;
import com.goodcommit.config.Config;
import com.goodcommit.constants.CommitTypes;
import com.goodcommit.constants.Gitmojis;
import com.goodcommit.ui.TerminalUi;

/** Interactive prompts for the manual flow, mirroring the steps of the good-commit website. */
public final class Helpers {

    private Helpers() {
    }

    /**
     * Rejects a user-supplied {@code -m} before the {@code --} separator: good-commit builds
     * the commit message itself, so a second message flag would only fight with it.
     * Every other argument is accepted and passed on to git as its own argument.
     */
    public static boolean validateArgs(String[] args) {
        if (args == null) {
            return true;
        }
        for (String arg : args) {
            if ("--".equals(arg)) {
                break;
            }
            if ("-m".equals(arg) || "--message".equals(arg) || arg.startsWith("--message=") || arg.startsWith("-m=")) {
                return false;
            }
        }
        return true;
    }

    /** Step 1: pick the commit type. */
    public static CommitTypes.CommitType selectType(String initialType) {
        List<String> labels = new ArrayList<>();
        int initial = 0;
        for (int i = 0; i < CommitTypes.ALL.size(); i++) {
            CommitTypes.CommitType type = CommitTypes.ALL.get(i);
            String semver = type.semver == null ? "" : " · SemVer " + type.semver;
            labels.add(type.type + " — " + type.description + semver + " · e.g. " + type.example);
            if (type.type.equals(initialType)) {
                initial = i;
            }
        }
        int selected = TerminalUi.pick("Select the commit type:", labels,
                "Use arrow keys or type to filter, Enter to select, Esc to cancel", initial);
        if (selected < 0) {
            throw new TerminalUi.CancelledException("Commit type selection cancelled");
        }
        return CommitTypes.ALL.get(selected);
    }

    /**
     * Picks a gitmoji from the full catalog. Returns {@code null} for "no gitmoji" and keeps
     * the current one when the picker is cancelled.
     */
    public static Gitmojis.Gitmoji selectGitmoji(String currentCode) {
        List<String> labels = new ArrayList<>();
        labels.add("None — no gitmoji");
        int initial = 0;
        Gitmojis.Gitmoji current = Gitmojis.find(currentCode);
        for (int i = 0; i < Gitmojis.ALL.size(); i++) {
            Gitmojis.Gitmoji gitmoji = Gitmojis.ALL.get(i);
            labels.add(gitmoji.emoji + " " + gitmoji.code + " — " + gitmoji.description);
            if (gitmoji == current) {
                initial = i + 1;
            }
        }
        int selected = TerminalUi.pick("Select a gitmoji:", labels,
                "Use arrow keys or type to filter, Enter to select, Esc to cancel", initial);
        if (selected < 0) {
            return current;
        }
        if (selected == 0) {
            return null;
        }
        return Gitmojis.ALL.get(selected - 1);
    }

    /** Step 3: ask for the scope, showing the cached scopes first. */
    public static String promptScope(Config config) {
        List<String> cached = config.getCachedScopes();
        if (!cached.isEmpty()) {
            TerminalUi.println("Cached scopes: " + String.join(", ", cached));
        }
        String raw = TerminalUi.askLine("Scope (e.g. auth, api, ui — press Enter to skip): ");
        String normalized = CommitData.normalizeScope(raw);
        for (String candidate : cached) {
            if (candidate.equalsIgnoreCase(normalized)) {
                return candidate;
            }
        }
        return normalized;
    }

    /** Step 4a: ask for the short description until something is entered. */
    public static String promptDescription() {
        while (true) {
            String description = TerminalUi.askLine("Description (short summary of the change): ");
            if (!description.isEmpty()) {
                return description;
            }
            TerminalUi.println("A description is required.");
        }
    }

    /** Step 5: ask for the optional body. Finish with a line containing only {@code .}. */
    public static String promptBody() {
        TerminalUi.println("Commit body (optional). Press Enter on an empty first line to skip,"
                + " and end with a line containing only '.':");
        List<String> lines = new ArrayList<>();
        while (true) {
            String prompt = lines.isEmpty() ? "Body: " : "  | ";
            String line;
            try {
                line = TerminalUi.readLine(prompt);
            } catch (TerminalUi.EndOfInputException e) {
                break;
            }
            if (".".equals(line.trim())) {
                break;
            }
            lines.add(line);
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).trim().isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        return String.join("\n", lines).trim();
    }

    /** Step 4b: ask whether the change breaks compatibility. */
    public static boolean promptBreaking() {
        return TerminalUi.askYesNo("Does this commit have breaking changes?", false);
    }

    /** Asks how the breaking change should be described. An empty answer is allowed. */
    public static String promptBreakingDescription() {
        return TerminalUi.askLine("Breaking change description (press Enter to skip): ");
    }

    /** Step 6a: collect issue footers until a blank line. */
    public static void promptIssues(CommitData data) {
        TerminalUi.println("Issue references (e.g. 'Closes #123', 'Refs PROJ-456', or just 'PROJ-456')."
                + " Press Enter on an empty line to finish:");
        while (true) {
            String line = TerminalUi.askLine("Issue: ");
            if (line.isEmpty()) {
                break;
            }
            CommitData.Issue issue = parseIssueEntry(line);
            if (!issue.reference.trim().isEmpty()) {
                data.issues.add(issue);
            }
        }
    }

    /** Parses flag values such as {@code --issue-references "Closes #1, PROJ-2"}. */
    public static List<CommitData.Issue> parseIssueReferences(String text) {
        List<CommitData.Issue> issues = new ArrayList<>();
        if (text == null) {
            return issues;
        }
        for (String entry : text.split("[,;\\n]+")) {
            String clean = entry.trim();
            if (!clean.isEmpty()) {
                issues.add(parseIssueEntry(clean));
            }
        }
        return issues;
    }

    /** Parses one issue entry, defaulting the action to {@code Refs} when none was given. */
    public static CommitData.Issue parseIssueEntry(String entry) {
        String clean = entry == null ? "" : entry.trim();
        if (clean.length() > 9 && clean.regionMatches(true, 0, "see also ", 0, 9)) {
            return new CommitData.Issue("See also", clean.substring(9).trim());
        }
        int split = firstWhitespace(clean);
        if (split > 0) {
            String action = canonicalAction(clean.substring(0, split));
            if (action != null) {
                return new CommitData.Issue(action, clean.substring(split).trim());
            }
        }
        return new CommitData.Issue("Refs", clean);
    }

    private static String canonicalAction(String candidate) {
        for (String action : CommitTypes.ISSUE_ACTIONS) {
            if (action.equalsIgnoreCase(candidate.trim())) {
                return action;
            }
        }
        return null;
    }

    private static int firstWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    /** Step 6b: collect co-authors until a blank name. */
    public static void promptCoAuthors(CommitData data) {
        while (true) {
            String name = TerminalUi.askLine("Co-author name (press Enter to finish): ");
            if (name.isEmpty()) {
                break;
            }
            String email = TerminalUi.askLine("Co-author email: ");
            if (email.isEmpty()) {
                TerminalUi.println("An email is required; this co-author was skipped.");
                continue;
            }
            data.coAuthors.add(new CommitData.CoAuthor(name, email));
        }
    }

    /** Step 6c: collect custom trailers until a blank token. */
    public static void promptFooters(CommitData data) {
        while (true) {
            String token = TerminalUi.askLine("Trailer token (e.g. Signed-off-by, press Enter to finish): ");
            if (token.isEmpty()) {
                break;
            }
            String value = TerminalUi.askLine("Trailer value: ");
            if (value.isEmpty()) {
                TerminalUi.println("A value is required; this trailer was skipped.");
                continue;
            }
            data.customFooters.add(new CommitData.Footer(token, value));
        }
    }

    /** Formats a short label such as {@code ✨ :sparkles:} for display. */
    public static String describeGitmoji(String code) {
        Gitmojis.Gitmoji gitmoji = Gitmojis.find(code);
        if (gitmoji == null) {
            return code == null || code.isEmpty() ? "(none)" : code;
        }
        return gitmoji.emoji + " " + gitmoji.code;
    }

    /** Prints the message between markers so trailing spaces and blank lines stay visible. */
    public static void printMessagePreview(String message) {
        TerminalUi.println("\n--- commit message ---");
        TerminalUi.println(message);
        TerminalUi.println("--- end of message ---");
    }

    /** Prints linter findings in the website's wording. */
    public static void printValidation(List<ValidationIssue> issues) {
        if (issues == null || issues.isEmpty()) {
            return;
        }
        TerminalUi.println("\nConventional Commits linter:");
        for (ValidationIssue issue : issues) {
            TerminalUi.println("  [" + issue.level.toUpperCase(Locale.ROOT) + "] " + issue.message);
        }
    }
}