package com.goodcommit.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Attributes;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.NonBlockingReader;

/**
 * Terminal input and output for the interactive prompts: line questions, masked key entry
 * and arrow-key pickers with type-to-filter. Falls back to numbered choices when there is
 * no real terminal (piped input, dumb terminals), so the CLI also works from scripts.
 */
public final class TerminalUi {

    /** The user pressed Ctrl-C or otherwise cancelled a prompt. */
    public static final class CancelledException extends RuntimeException {
        public CancelledException(String message) {
            super(message);
        }
    }

    /** Input ended (EOF) while a prompt was waiting. */
    public static final class EndOfInputException extends RuntimeException {
        public EndOfInputException(String message) {
            super(message);
        }
    }

    private static Terminal terminal;
    private static LineReader lineReader;
    private static BufferedReader fallbackReader;
    private static boolean terminalUnavailable;

    private TerminalUi() {
    }

    public static synchronized Terminal terminal() {
        if (terminal != null || terminalUnavailable) {
            return terminal;
        }
        try {
            java.util.logging.Logger.getLogger("org.jline")
                    .setLevel(java.util.logging.Level.OFF);
        } catch (Exception ignored) {
            // Logging configuration is best effort.
        }
        try {
            String providers = Runtime.version().feature() >= 22
                    ? "ffm,jni,jansi,exec,dumb"
                    : "jni,jansi,exec,dumb";
            terminal = TerminalBuilder.builder()
                    .system(true)
                    .providers(providers)
                    .encoding(StandardCharsets.UTF_8)
                    .nativeSignals(false)
                    .build();
        } catch (Exception e) {
            terminalUnavailable = true;
            terminal = null;
        }
        return terminal;
    }

    public static synchronized void close() {
        if (lineReader != null) {
            lineReader = null;
        }
        if (terminal != null) {
            try {
                terminal.close();
            } catch (Exception ignored) {
                // Closing at process exit is best effort.
            }
            terminal = null;
        }
    }

    public static boolean isDumb() {
        Terminal current = terminal();
        return current == null || isDumb(current);
    }

    /** True when an interactive terminal is available for arrow-key pickers. */
    public static boolean isInteractive() {
        Terminal current = terminal();
        return current != null && !isDumb(current);
    }

    private static boolean isDumb(Terminal current) {
        String type = current.getType();
        return Terminal.TYPE_DUMB.equals(type) || (type != null && type.contains("dumb"));
    }

    public static void print(String text) {
        System.out.print(text);
    }

    public static void println(String text) {
        System.out.println(text);
    }

    public static void flushConsole() {
        System.out.flush();
        Terminal current = terminal();
        if (current != null) {
            current.flush();
        }
    }

    private static synchronized LineReader lineReader() {
        Terminal current = terminal();
        if (current == null) {
            return null;
        }
        if (lineReader == null) {
            lineReader = LineReaderBuilder.builder()
                    .terminal(current)
                    .appName("good-commit")
                    .build();
        }
        return lineReader;
    }

    /** Reads one line with a prompt. Throws {@link EndOfInputException} on EOF. */
    public static String readLine(String prompt) {
        LineReader reader = lineReader();
        if (reader != null) {
            try {
                String line = reader.readLine(prompt);
                return line == null ? "" : line;
            } catch (UserInterruptException e) {
                throw new CancelledException("Input cancelled");
            } catch (EndOfFileException e) {
                throw new EndOfInputException("Input ended");
            }
        }
        try {
            if (prompt != null && !prompt.isEmpty()) {
                System.out.print(prompt);
                System.out.flush();
            }
            String line = fallbackReader().readLine();
            if (line == null) {
                throw new EndOfInputException("Input ended");
            }
            return line;
        } catch (IOException e) {
            throw new CancelledException("Could not read input: " + e.getMessage());
        }
    }

    /** Reads one line and trims surrounding whitespace. */
    public static String askLine(String prompt) {
        return readLine(prompt).trim();
    }

    /** Asks a yes/no question. An empty answer uses the default. */
    public static boolean askYesNo(String prompt, boolean defaultYes) {
        String suffix = defaultYes ? " [Y/n]: " : " [y/N]: ";
        while (true) {
            String answer = askLine(prompt + suffix);
            if (answer.isEmpty()) {
                return defaultYes;
            }
            String normalized = answer.toLowerCase(Locale.ROOT);
            if ("y".equals(normalized) || "yes".equals(normalized)) {
                return true;
            }
            if ("n".equals(normalized) || "no".equals(normalized)) {
                return false;
            }
            println("Please answer y or n.");
        }
    }

    /** Reads a secret value without echo when a console is available. */
    public static String readPassword(String prompt) {
        java.io.Console console = System.console();
        if (console != null) {
            char[] chars = console.readPassword("%s", prompt);
            if (chars == null) {
                return "";
            }
            String value = new String(chars);
            java.util.Arrays.fill(chars, ' ');
            return value.trim();
        }
        return readLine(prompt).trim();
    }

    /**
     * Picks one item from a list. Uses arrow keys with type-to-filter on a real terminal and
     * a numbered list otherwise. Returns -1 when the user cancels (Esc or Ctrl-C in the raw
     * picker); the numbered fallback reads until EOF models as {@link EndOfInputException}.
     */
    public static int pick(String title, List<String> labels, String footer, int initialIndex) {
        if (labels == null || labels.isEmpty()) {
            return -1;
        }
        int initial = Math.max(0, Math.min(initialIndex, labels.size() - 1));
        Terminal current = terminal();
        if (current == null || isDumb(current)) {
            return pickNumbered(title, labels, initial);
        }
        try {
            return pickRaw(current, title, labels, footer, initial);
        } catch (IOException | RuntimeException e) {
            return pickNumbered(title, labels, initial);
        }
    }

    private static int pickNumbered(String title, List<String> labels, int initial) {
        println(title);
        for (int i = 0; i < labels.size(); i++) {
            println((i == initial ? "> " : "  ") + (i + 1) + ". " + labels.get(i));
        }
        while (true) {
            String answer = askLine("Enter number [default " + (initial + 1) + "]: ");
            if (answer.isEmpty()) {
                return initial;
            }
            try {
                int number = Integer.parseInt(answer);
                if (number >= 1 && number <= labels.size()) {
                    return number - 1;
                }
            } catch (NumberFormatException ignored) {
                // Fall through to the re-prompt below.
            }
            println("Please enter a number between 1 and " + labels.size() + ", or press Enter for the default.");
        }
    }

    private static int pickRaw(Terminal current, String title, List<String> labels, String footer,
                               int initial) throws IOException {
        PrintWriter writer = current.writer();
        Attributes previous = current.enterRawMode();
        boolean color = !isDumb(current);
        try {
            writer.print("\u001B[?25l");
            writer.flush();
            NonBlockingReader reader = current.reader();
            String filter = "";
            List<Integer> visible = filterIndices(labels, filter);
            int position = visible.indexOf(initial);
            if (position < 0) {
                position = 0;
            }
            while (true) {
                visible = filterIndices(labels, filter);
                if (visible.isEmpty()) {
                    position = 0;
                } else if (position >= visible.size()) {
                    position = visible.size() - 1;
                } else if (position < 0) {
                    position = 0;
                }
                renderPicker(writer, title, labels, visible, position, filter, footer, color);

                int c = reader.read();
                if (c == NonBlockingReader.EOF) {
                    return -1;
                }
                if (c == 3) {
                    return -1;
                }
                if (c == '\r' || c == '\n') {
                    if (!visible.isEmpty()) {
                        return visible.get(position);
                    }
                    continue;
                }
                if (c == 27) {
                    int next = reader.read(50L);
                    if (next == NonBlockingReader.READ_EXPIRED || next == NonBlockingReader.EOF) {
                        return -1;
                    }
                    if (next == '[' || next == 'O') {
                        int action = reader.read(50L);
                        if (action == NonBlockingReader.READ_EXPIRED || action == NonBlockingReader.EOF) {
                            return -1;
                        }
                        if ((action >= '0' && action <= '9') || action == ';') {
                            consumeSequenceTail(reader);
                            continue;
                        }
                        if (action == 'A' && position > 0) {
                            position--;
                        } else if (action == 'B' && position < visible.size() - 1) {
                            position++;
                        }
                    }
                    continue;
                }
                if (c == 127 || c == 8) {
                    filter = removeLastCodePoint(filter);
                    position = 0;
                    continue;
                }
                if (c == 21) {
                    filter = "";
                    position = 0;
                    continue;
                }
                if (c >= 32 && c != 127) {
                    filter = filter + (char) c;
                    position = 0;
                }
            }
        } finally {
            try {
                current.setAttributes(previous);
            } catch (Exception ignored) {
                // Restoring the terminal mode is best effort.
            }
            writer.print("\u001B[?25h");
            writer.flush();
        }
    }

    private static void consumeSequenceTail(NonBlockingReader reader) throws IOException {
        for (int i = 0; i < 16; i++) {
            int c = reader.read(50L);
            if (c == NonBlockingReader.READ_EXPIRED || c == NonBlockingReader.EOF || c == '~') {
                return;
            }
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                return;
            }
        }
    }

    private static void renderPicker(PrintWriter writer, String title, List<String> labels,
                                     List<Integer> visible, int position, String filter,
                                     String footer, boolean color) {
        Terminal current = terminal();
        int rows = (current == null) ? 24 : Math.max(8, current.getSize().getRows());
        int pageSize = Math.max(5, Math.min(20, rows - 8));
        if (visible.isEmpty()) {
            pageSize = 1;
        }
        int start = 0;
        if (!visible.isEmpty()) {
            start = position - pageSize / 2;
            if (start < 0) {
                start = 0;
            }
            if (start + pageSize > visible.size()) {
                start = Math.max(0, visible.size() - pageSize);
            }
        }
        int end = Math.min(visible.size(), start + pageSize);

        StringBuilder out = new StringBuilder();
        out.append("\u001B[H\u001B[2J");
        String scrollInfo = visible.isEmpty() ? "" : "  (" + (position + 1) + "/" + visible.size() + ")";
        out.append("\r\n").append(title).append(scrollInfo).append("\r\n");
        if (!filter.isEmpty()) {
            out.append("Filter: ").append(filter).append("\r\n");
        }
        out.append("\r\n");
        if (visible.isEmpty()) {
            out.append("  (no matches)").append("\r\n");
        } else {
            if (start > 0) {
                out.append("  \u001B[90m... ").append(start).append(" more above\u001B[0m").append("\r\n");
            }
            for (int i = start; i < end; i++) {
                String label = labels.get(visible.get(i));
                if (i == position) {
                    out.append(color ? "\u001B[32m> " + label + "\u001B[0m" : "> " + label);
                } else {
                    out.append("  ").append(label);
                }
                out.append("\r\n");
            }
            if (end < visible.size()) {
                out.append("  \u001B[90m... ").append(visible.size() - end).append(" more below\u001B[0m").append("\r\n");
            }
        }
        out.append("\r\n").append(footer == null ? "" : footer).append("\r\n");
        writer.print(out.toString());
        writer.flush();
    }

    private static List<Integer> filterIndices(List<String> labels, String filter) {
        List<Integer> visible = new ArrayList<>();
        String wanted = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        for (int i = 0; i < labels.size(); i++) {
            if (wanted.isEmpty() || labels.get(i).toLowerCase(Locale.ROOT).contains(wanted)) {
                visible.add(i);
            }
        }
        return visible;
    }

    private static String removeLastCodePoint(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        int end = value.length() - 1;
        if (Character.isLowSurrogate(value.charAt(end)) && end > 0
                && Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    private static synchronized BufferedReader fallbackReader() {
        if (fallbackReader == null) {
            fallbackReader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        }
        return fallbackReader;
    }
}