package com.goodcommit.commit;

import com.goodcommit.constants.Gitmojis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formats and validates commit data. This is a port of the website's {@code commitFormatter.js}
 * so that both produce identical messages, with one deliberate difference: ticket keys such as
 * {@code PROJ-456} are kept as they are instead of becoming {@code #PROJ-456}.
 */
public final class CommitFormatter {

    /** The result of formatting commit data into a message. */
    public static final class FormattedCommit {
        public final String header;
        public final String corePrefix;
        public final String resolvedEmoji;
        public final String body;
        public final List<String> footers;
        public final String fullMessage;

        FormattedCommit(String header, String corePrefix, String resolvedEmoji, String body,
                        List<String> footers, String fullMessage) {
            this.header = header;
            this.corePrefix = corePrefix;
            this.resolvedEmoji = resolvedEmoji;
            this.body = body;
            this.footers = Collections.unmodifiableList(new ArrayList<>(footers));
            this.fullMessage = fullMessage;
        }
    }

    private static final Pattern TICKET_KEY = Pattern.compile("[A-Za-z][A-Za-z0-9]*-\\d+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s");
    private static final Pattern FIRST_LETTER = Pattern.compile("[a-zA-Z]");

    private CommitFormatter() {
    }

    /** Resolves a gitmoji code, emoji or name into the requested format ({@code emoji} or {@code code}). */
    public static String resolveGitmoji(String gitmojiStr, String format) {
        if (gitmojiStr == null || gitmojiStr.isEmpty()) {
            return "";
        }
        Gitmojis.Gitmoji gitmoji = Gitmojis.find(gitmojiStr);
        if (gitmoji == null) {
            return gitmojiStr;
        }
        return "code".equals(format) ? gitmoji.code : gitmoji.emoji;
    }

    /**
     * Normalizes an issue reference. Bare numbers gain a {@code #} prefix, ticket keys such as
     * {@code PROJ-456} are left alone, and anything that already has a {@code #} or a {@code /}
     * (for example {@code org/repo#78}) is kept as written.
     */
    public static String normalizeReference(String reference) {
        String ref = trim(reference);
        if (ref.isEmpty()) {
            return ref;
        }
        if (ref.startsWith("#") || ref.contains("/")) {
            return ref;
        }
        if (TICKET_KEY.matcher(ref).matches()) {
            return ref;
        }
        return "#" + ref;
    }

    /** Formats commit data into a header, body and footers, joined by blank lines. */
    public static FormattedCommit format(CommitData data) {
        String cleanScope = trim(data.scope);
        String cleanDescription = trim(data.description);
        String resolvedEmoji = data.useGitmoji && data.gitmoji != null && !data.gitmoji.isEmpty()
                ? resolveGitmoji(data.gitmoji, data.gitmojiFormat)
                : "";

        String corePrefix = data.type == null ? "" : data.type;
        if (!cleanScope.isEmpty()) {
            corePrefix += "(" + cleanScope + ")";
        }
        if (data.breaking) {
            corePrefix += "!";
        }

        String header;
        if (!resolvedEmoji.isEmpty()) {
            if ("before-type".equals(data.gitmojiPosition)) {
                header = trim(resolvedEmoji + " " + corePrefix + ": " + cleanDescription);
            } else {
                header = trim(corePrefix + ": " + resolvedEmoji + " " + cleanDescription);
            }
        } else {
            header = trim(corePrefix + ": " + cleanDescription);
        }

        List<String> footers = new ArrayList<>();

        if (data.breaking && !trim(data.breakingDescription).isEmpty()) {
            footers.add("BREAKING CHANGE: " + trim(data.breakingDescription));
        }

        for (CommitData.Issue issue : data.issues) {
            if (issue != null && issue.action != null && !issue.action.isEmpty()
                    && issue.reference != null && !trim(issue.reference).isEmpty()) {
                footers.add(trim(issue.action) + " " + normalizeReference(issue.reference));
            }
        }

        for (CommitData.CoAuthor coAuthor : data.coAuthors) {
            if (coAuthor != null && !trim(coAuthor.name).isEmpty() && !trim(coAuthor.email).isEmpty()) {
                footers.add("Co-authored-by: " + trim(coAuthor.name) + " <" + trim(coAuthor.email) + ">");
            }
        }

        for (CommitData.Footer footer : data.customFooters) {
            if (footer != null && !trim(footer.token).isEmpty() && !trim(footer.value).isEmpty()) {
                String token = trim(footer.token).replaceAll("\\s+", "-");
                footers.add(token + ": " + trim(footer.value));
            }
        }

        List<String> parts = new ArrayList<>();
        parts.add(header);

        String cleanBody = trim(data.body);
        if (!cleanBody.isEmpty()) {
            parts.add(cleanBody);
        }

        if (!footers.isEmpty()) {
            parts.add(String.join("\n", footers));
        }

        return new FormattedCommit(header, corePrefix, resolvedEmoji, cleanBody, footers,
                String.join("\n\n", parts));
    }

    /** Validates commit data with the same rules (and messages) as the website's linter. */
    public static List<ValidationIssue> validate(CommitData data) {
        List<ValidationIssue> issues = new ArrayList<>();
        String cleanDescription = trim(data.description);
        String cleanScope = trim(data.scope);

        if (data.type == null || data.type.trim().isEmpty()) {
            issues.add(new ValidationIssue("error", "Commit type is required."));
        }

        if (cleanDescription.isEmpty()) {
            issues.add(new ValidationIssue("error", "Short description is required."));
        } else {
            Matcher firstAlpha = FIRST_LETTER.matcher(cleanDescription);
            if (firstAlpha.find() && firstAlpha.start() == 0) {
                char first = cleanDescription.charAt(0);
                if (Character.isUpperCase(first)) {
                    issues.add(new ValidationIssue("warning",
                            "Prefer lowercase for the first word in description (e.g. \"add\" instead of \"Add\")."));
                }
            }

            if (cleanDescription.endsWith(".")) {
                issues.add(new ValidationIssue("warning",
                        "Conventional commits avoid trailing periods at the end of the subject."));
            }

            String header = format(data).header;
            int headerLength = header.length();
            if (headerLength > 72) {
                issues.add(new ValidationIssue("warning",
                        "Header length (" + headerLength + " chars) exceeds 72 characters limit."));
            } else if (headerLength > 50) {
                issues.add(new ValidationIssue("info",
                        "Header length is " + headerLength + " chars. Recommended ideal length is <= 50 chars."));
            }
        }

        if (!cleanScope.isEmpty() && WHITESPACE.matcher(cleanScope).find()) {
            issues.add(new ValidationIssue("warning",
                    "Scope should not contain spaces. Use kebab-case or slashes (e.g. \"ui/button\" or \"user-auth\")."));
        }

        if (data.breaking && trim(data.breakingDescription).isEmpty()) {
            issues.add(new ValidationIssue("info",
                    "You flagged a breaking change (!). Adding a \"BREAKING CHANGE:\" footer description is highly recommended to explain migration path."));
        }

        if (data.body != null && !data.body.isEmpty()) {
            long longLines = 0;
            for (String line : data.body.split("\n")) {
                if (line.length() > 72) {
                    longLines++;
                }
            }
            if (longLines > 0) {
                issues.add(new ValidationIssue("info",
                        longLines + " line(s) in body exceed recommended 72 characters wrap limit."));
            }
        }

        return issues;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}