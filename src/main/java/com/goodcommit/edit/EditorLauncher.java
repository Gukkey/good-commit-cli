package com.goodcommit.edit;

import com.goodcommit.git.GitRunner;
import com.goodcommit.ui.TerminalUi;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Opens a commit message in the user's editor, like {@code git commit} does.
 *
 * <p>Editors are tried in git's order ({@code $GIT_EDITOR}, {@code core.editor},
 * {@code $VISUAL}, {@code $EDITOR}, then notepad/vi). An editor that cannot be started
 * at all (typically "not found") falls through to the next candidate with a warning;
 * an editor that starts but exits non-zero aborts, exactly like git.
 *
 * <p>On Windows, bare executable names are resolved against {@code PATH} looking for
 * {@code .exe} / {@code .cmd} / {@code .bat} files. This matters for VS Code, whose
 * {@code code} launcher exists as {@code code.cmd} (plus an extensionless shell script
 * that Windows cannot launch directly), so a plain {@code ProcessBuilder("code", ...)}
 * fails with "The system cannot find the file specified" even when VS Code is installed.
 */
public final class EditorLauncher {

    private EditorLauncher() {
    }

    /** The first editor that would be tried, in git's resolution order. */
    public static String resolveEditor() {
        return editorCandidates().get(0);
    }

    /** All editor candidates in git's order, deduplicated, always ending with the platform default. */
    public static List<String> editorCandidates() {
        return editorCandidates(
                System.getenv("GIT_EDITOR"),
                GitRunner.configGet("core.editor"),
                System.getenv("VISUAL"),
                System.getenv("EDITOR"),
                isWindows() ? "notepad" : "vi");
    }

    static List<String> editorCandidates(String gitEditor, String coreEditor,
                                         String visual, String editor, String fallback) {
        List<String> candidates = new ArrayList<>();
        addCandidate(candidates, gitEditor);
        addCandidate(candidates, coreEditor);
        addCandidate(candidates, visual);
        addCandidate(candidates, editor);
        addCandidate(candidates, fallback);
        return candidates;
    }

    private static void addCandidate(List<String> candidates, String value) {
        String clean = nonBlank(value);
        if (clean != null && !candidates.contains(clean)) {
            candidates.add(clean);
        }
    }

    /**
     * Writes the message to a temporary file, opens it in the first editor that can be
     * started and returns what the user left behind. Throws when no editor can be started
     * or when the editor that ran exits with an error.
     */
    public static String edit(String initialMessage) throws IOException, InterruptedException {
        Path temp = Files.createTempFile("good-commit-", ".txt");
        try {
            String initial = initialMessage == null ? "" : initialMessage;
            Files.write(temp, (initial + "\n").getBytes(StandardCharsets.UTF_8));

            List<String> tried = new ArrayList<>();
            IOException lastFailure = null;
            for (String candidate : editorCandidates()) {
                List<String> tokens = splitCommand(candidate);
                if (tokens.isEmpty()) {
                    continue;
                }
                List<String> command = buildCommand(tokens, searchDirectories(), isWindows());
                if (command == null) {
                    tried.add(candidate);
                    System.err.println("Editor '" + candidate + "' was not found"
                            + (isWindows() ? " (no matching .exe/.cmd/.bat on PATH)" : " on PATH")
                            + "; trying the next editor...");
                    continue;
                }
                command.add(temp.toString());
                Process process;
                try {
                    TerminalUi.flushConsole();
                    process = new ProcessBuilder(command).inheritIO().start();
                } catch (IOException e) {
                    tried.add(candidate);
                    System.err.println("Could not start editor '" + candidate + "': " + e.getMessage()
                            + "; trying the next editor...");
                    lastFailure = e;
                    continue;
                }
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    throw new IOException("Editor '" + candidate + "' exited with code " + exitCode
                            + "; aborting without committing (like git does).");
                }
                String text = new String(Files.readAllBytes(temp), StandardCharsets.UTF_8);
                if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
                    text = text.substring(1);
                }
                return text;
            }
            throw new IOException("No editor could be started. Tried: " + String.join(", ", tried)
                    + ". Check that your editor is installed and on PATH (on Windows try 'where code'),"
                    + " set GIT_EDITOR to a working editor such as notepad,"
                    + " or rerun with --no-edit.", lastFailure);
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // A leftover temp file is harmless.
            }
        }
    }

    /**
     * Resolves the executable token and applies editor-specific adjustments.
     * Returns {@code null} when a bare Windows executable cannot be found in the given
     * directories, so the caller can fall through to the next candidate.
     */
    static List<String> buildCommand(List<String> tokens, List<Path> searchDirs, boolean windows) {
        if (tokens == null || tokens.isEmpty()) {
            return null;
        }
        List<String> command = new ArrayList<>(tokens);
        String resolved = resolveExecutable(command.get(0), searchDirs, windows);
        if (resolved == null) {
            return null;
        }
        command.set(0, resolved);
        if (isVsCodeExecutable(resolved) && !command.contains("--wait")) {
            command.add(1, "--wait");
        }
        return command;
    }

    /**
     * Resolves an editor executable. Paths given as-is are returned unchanged. On Windows,
     * bare names are looked up in the given directories as {@code name.exe}, {@code name.cmd}
     * and {@code name.bat} (in that order); the extensionless file is deliberately skipped
     * because Windows cannot launch it directly. Returns {@code null} when nothing matches.
     */
    static String resolveExecutable(String executable, List<Path> searchDirs, boolean windows) {
        if (executable == null || executable.trim().isEmpty()) {
            return null;
        }
        String name = executable.trim();
        if (name.contains("/") || name.contains("\\") || !windows) {
            return name;
        }
        List<String> extensions = new ArrayList<>();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".exe") || lower.endsWith(".cmd") || lower.endsWith(".bat")) {
            extensions.add("");
        } else {
            extensions.addAll(Arrays.asList(".exe", ".cmd", ".bat"));
        }
        for (Path dir : searchDirs) {
            if (dir == null) {
                continue;
            }
            for (String extension : extensions) {
                Path candidate = dir.resolve(name + extension);
                if (Files.isRegularFile(candidate)) {
                    return candidate.toString();
                }
            }
        }
        return null;
    }

    static boolean isVsCodeExecutable(String executable) {
        String fileName = executable.replace('\\', '/');
        int slash = fileName.lastIndexOf('/');
        if (slash >= 0) {
            fileName = fileName.substring(slash + 1);
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        return "code".equals(lower) || "code.exe".equals(lower)
                || "code.cmd".equals(lower) || "code.bat".equals(lower);
    }

    /** PATH entries plus the standard VS Code install locations (Windows). */
    private static List<Path> searchDirectories() {
        List<Path> dirs = new ArrayList<>();
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String entry : pathEnv.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
                if (!entry.trim().isEmpty()) {
                    dirs.add(Paths.get(entry.trim()));
                }
            }
        }
        if (isWindows()) {
            addIfPresent(dirs, System.getenv("LOCALAPPDATA"), "Programs\\Microsoft VS Code\\bin");
            addIfPresent(dirs, System.getenv("ProgramFiles"), "Microsoft VS Code\\bin");
            addIfPresent(dirs, System.getenv("ProgramFiles(x86)"), "Microsoft VS Code\\bin");
        }
        return dirs;
    }

    private static void addIfPresent(List<Path> dirs, String base, String child) {
        if (base != null && !base.trim().isEmpty()) {
            dirs.add(Paths.get(base.trim()).resolve(child));
        }
    }

    /** Splits an editor command such as {@code code --wait} into tokens, honouring quotes. */
    public static List<String> splitCommand(String command) {
        List<String> tokens = new ArrayList<>();
        if (command == null) {
            return tokens;
        }
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean escaped = false;
        boolean hasToken = false;
        for (int i = 0; i < command.length(); i++) {
            char c = command.charAt(i);
            if (escaped) {
                current.append(c);
                escaped = false;
                hasToken = true;
                continue;
            }
            if (inDouble && c == '\\' && i + 1 < command.length()
                    && (command.charAt(i + 1) == '"' || command.charAt(i + 1) == '\\')) {
                escaped = true;
                continue;
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                hasToken = true;
                continue;
            }
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
                hasToken = true;
                continue;
            }
            if (!inSingle && !inDouble && Character.isWhitespace(c)) {
                if (hasToken) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    hasToken = false;
                }
                continue;
            }
            current.append(c);
            hasToken = true;
        }
        if (escaped) {
            current.append('\\');
        }
        if (hasToken) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    private static String nonBlank(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }
}