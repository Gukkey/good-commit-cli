package com.goodcommit.git;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs git commands and collects everything needed to write a commit message. */
public final class GitRunner {

    /** The outcome of a git command. */
    public static final class Result {
        public final int exitCode;
        public final String stdout;
        public final String stderr;

        Result(int exitCode, String stdout, String stderr) {
            this.exitCode = exitCode;
            this.stdout = stdout == null ? "" : stdout;
            this.stderr = stderr == null ? "" : stderr;
        }

        public boolean isSuccess() {
            return exitCode == 0;
        }
    }

    private static final Pattern TICKET = Pattern.compile("([A-Za-z][A-Za-z0-9]*-\\d+)");
    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile(
            "(?i)\\b(api[_-]?key|access[_-]?token|secret|password|passwd|token)\\b(\\s*[:=]\\s*)([^\\s\"',;\\]]+)");
    private static final Pattern BEARER_TOKEN = Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9._\\-]+");
    private static final Pattern AWS_KEY = Pattern.compile("\\bAKIA[0-9A-Z]{16}\\b");

    private static final String[] DIFF_EXCLUDES = {
            ":(exclude)**/package-lock.json",
            ":(exclude)**/yarn.lock",
            ":(exclude)**/pnpm-lock.yaml",
            ":(exclude)**/bun.lockb",
            ":(exclude)**/*.lock",
            ":(exclude)**/*.min.js",
            ":(exclude)**/*.min.css",
            ":(exclude)**/*.map"
    };

    private GitRunner() {
    }

    /** Runs a git command and captures its output. Create {@link #runQuiet} for probes. */
    public static Result run(String... args) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(command).start();
        CompletableFuture<String> stdout = CompletableFuture.supplyAsync(() -> readAll(process.getInputStream()));
        CompletableFuture<String> stderr = CompletableFuture.supplyAsync(() -> readAll(process.getErrorStream()));
        int exitCode = process.waitFor();
        return new Result(exitCode, stdout.join(), stderr.join());
    }

    /** Runs a git command, returning a failed result instead of throwing. */
    public static Result runQuiet(String... args) {
        try {
            return run(args);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            return new Result(-1, "", message);
        }
    }

    public static boolean isGitRepository() {
        Result result = runQuiet("rev-parse", "--is-inside-work-tree");
        return result.isSuccess() && "true".equals(result.stdout.trim());
    }

    public static String currentBranch() {
        Result branch = runQuiet("branch", "--show-current");
        if (branch.isSuccess() && !branch.stdout.trim().isEmpty()) {
            return branch.stdout.trim();
        }
        Result head = runQuiet("rev-parse", "--short", "HEAD");
        if (head.isSuccess() && !head.stdout.trim().isEmpty()) {
            return "detached@" + head.stdout.trim();
        }
        return "unknown";
    }

    /** Absolute path of the working tree root, or {@code null} outside a repository. */
    public static String workTreeRoot() {
        Result result = runQuiet("rev-parse", "--show-toplevel");
        return result.isSuccess() && !result.stdout.trim().isEmpty() ? result.stdout.trim() : null;
    }

    public static boolean hasStagedChanges() {
        Result quiet = runQuiet("diff", "--cached", "--quiet");
        if (quiet.exitCode == 1) {
            return true;
        }
        if (quiet.exitCode == 0) {
            return false;
        }
        return !stagedNameStatus().trim().isEmpty();
    }

    /** The staged file list with change kinds, for example {@code M\tpath}. */
    public static String stagedNameStatus() {
        String root = workTreeRoot();
        List<String> args = new ArrayList<>();
        if (root != null && !root.trim().isEmpty()) {
            args.add("-C");
            args.add(root.trim());
        }
        args.add("diff");
        args.add("--cached");
        args.add("--name-status");
        Result result = runQuiet(args.toArray(new String[0]));
        return result.isSuccess() ? result.stdout : "";
    }

    /** The staged change summary ({@code 3 files changed, ...}). */
    public static String stagedStat() {
        String root = workTreeRoot();
        List<String> args = new ArrayList<>();
        if (root != null && !root.trim().isEmpty()) {
            args.add("-C");
            args.add(root.trim());
        }
        args.add("diff");
        args.add("--cached");
        args.add("--stat");
        Result result = runQuiet(args.toArray(new String[0]));
        return result.isSuccess() ? result.stdout.trim() : "";
    }

    /**
     * The staged diff, excluding lock files and generated files, with likely secrets redacted
     * and truncated to {@code maxChars} characters.
     */
    public static String stagedDiff(int maxChars) {
        String root = workTreeRoot();
        List<String> args = new ArrayList<>();
        if (root != null && !root.trim().isEmpty()) {
            args.add("-C");
            args.add(root.trim());
        }
        args.add("diff");
        args.add("--cached");
        args.addAll(Arrays.asList(DIFF_EXCLUDES));
        Result result = runQuiet(args.toArray(new String[0]));
        if (!result.isSuccess()) {
            return "";
        }
        String diff = redactSecrets(result.stdout);
        if (diff.length() > maxChars) {
            diff = diff.substring(0, maxChars) + "\n... [diff truncated]";
        }
        return diff.trim();
    }

    /** The subject lines of the most recent commits, newest first. */
    public static List<String> recentSubjects(int count) {
        Result result = runQuiet("log", "--format=%s", "-n" + count);
        List<String> subjects = new ArrayList<>();
        if (result.isSuccess()) {
            for (String line : result.stdout.split("\\R")) {
                String subject = line.trim();
                if (!subject.isEmpty()) {
                    subjects.add(subject);
                }
            }
        }
        return subjects;
    }

    /** Finds a ticket key such as {@code PROJ-456} in a branch name, or {@code null} when there is none. */
    public static String extractTicket(String branch) {
        if (branch == null) {
            return null;
        }
        Matcher matcher = TICKET.matcher(branch);
        return matcher.find() ? matcher.group(1).toUpperCase(Locale.ROOT) : null;
    }

    /** Reads a git configuration value such as {@code core.editor}, or {@code null} when unset. */
    public static String configGet(String key) {
        Result result = runQuiet("config", "--get", key);
        if (result.isSuccess() && !result.stdout.trim().isEmpty()) {
            return result.stdout.trim();
        }
        return null;
    }

    /** Creates a commit with the given message and passes every extra flag as its own argument. */
    public static Result commit(String message, List<String> gitFlags) throws IOException, InterruptedException {
        // Write the message to a temp file and use -F. Passing a multi-line message through
        // -m on Windows can be mangled by the command-line quoting rules (newlines are not
        // treated as separators by the C runtime, but Java's ProcessBuilder may not quote
        // them), which makes git read the body lines as extra pathspecs.
        java.io.File messageFile = java.io.File.createTempFile("good-commit-", ".msg");
        try {
            java.nio.file.Files.writeString(messageFile.toPath(), message == null ? "" : message,
                    StandardCharsets.UTF_8);
            List<String> args = new ArrayList<>();
            args.add("commit");
            args.add("-F");
            args.add(messageFile.getAbsolutePath());
            if (gitFlags != null) {
                args.addAll(gitFlags);
            }
            return run(args.toArray(new String[0]));
        } finally {
            messageFile.delete();
        }
    }

    /** Replaces likely secrets so they are not sent to the model with the diff. */
    public static String redactSecrets(String text) {
        if (text == null) {
            return "";
        }
        String redacted = SECRET_ASSIGNMENT.matcher(text)
                .replaceAll("$1$2[REDACTED]");
        redacted = BEARER_TOKEN.matcher(redacted).replaceAll("Bearer [REDACTED]");
        redacted = AWS_KEY.matcher(redacted).replaceAll("[REDACTED]");
        return redacted;
    }

    private static String readAll(InputStream input) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = input.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }
}