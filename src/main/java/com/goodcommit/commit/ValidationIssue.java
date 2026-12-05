package com.goodcommit.commit;

/** One Conventional Commits linter finding. Levels are {@code error}, {@code warning} or {@code info}. */
public final class ValidationIssue {

    public final String level;
    public final String message;

    public ValidationIssue(String level, String message) {
        this.level = level;
        this.message = message;
    }

    @Override
    public String toString() {
        return "[" + level + "] " + message;
    }
}