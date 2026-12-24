package com.goodcommit.commit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The parts of a conventional commit, mirroring the website's commit data model. */
public final class CommitData {

    /** An issue footer such as {@code Closes #123} or {@code Refs PROJ-456}. */
    public static final class Issue {
        public String action;
        public String reference;

        public Issue() {
            this("", "");
        }

        public Issue(String action, String reference) {
            this.action = action == null ? "" : action;
            this.reference = reference == null ? "" : reference;
        }

        public Issue copy() {
            return new Issue(action, reference);
        }

        @Override
        public String toString() {
            return (action == null ? "" : action) + " " + (reference == null ? "" : reference);
        }
    }

    /** A {@code Co-authored-by} trailer. */
    public static final class CoAuthor {
        public String name;
        public String email;

        public CoAuthor() {
            this("", "");
        }

        public CoAuthor(String name, String email) {
            this.name = name == null ? "" : name;
            this.email = email == null ? "" : email;
        }

        public CoAuthor copy() {
            return new CoAuthor(name, email);
        }
    }

    /** A custom git trailer such as {@code Signed-off-by: ...}. */
    public static final class Footer {
        public String token;
        public String value;

        public Footer() {
            this("", "");
        }

        public Footer(String token, String value) {
            this.token = token == null ? "" : token;
            this.value = value == null ? "" : value;
        }

        public Footer copy() {
            return new Footer(token, value);
        }
    }

    public String type = "feat";
    public String scope = "";
    public boolean breaking = false;
    public String description = "";
    public String body = "";
    public String breakingDescription = "";
    public final List<Issue> issues = new ArrayList<>();
    public final List<CoAuthor> coAuthors = new ArrayList<>();
    public final List<Footer> customFooters = new ArrayList<>();
    public boolean useGitmoji = true;
    public String gitmoji = "";
    public String gitmojiFormat = "emoji";
    public String gitmojiPosition = "after-type";

    public CommitData copy() {
        CommitData copy = new CommitData();
        copy.type = type;
        copy.scope = scope;
        copy.breaking = breaking;
        copy.description = description;
        copy.body = body;
        copy.breakingDescription = breakingDescription;
        for (Issue issue : issues) {
            copy.issues.add(issue.copy());
        }
        for (CoAuthor coAuthor : coAuthors) {
            copy.coAuthors.add(coAuthor.copy());
        }
        for (Footer footer : customFooters) {
            copy.customFooters.add(footer.copy());
        }
        copy.useGitmoji = useGitmoji;
        copy.gitmoji = gitmoji;
        copy.gitmojiFormat = gitmojiFormat;
        copy.gitmojiPosition = gitmojiPosition;
        return copy;
    }

    /** Trims, lower-cases and replaces whitespace with {@code -}, like the website's scope input. */
    public static String normalizeScope(String scope) {
        if (scope == null) {
            return "";
        }
        return scope.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "-");
    }
}