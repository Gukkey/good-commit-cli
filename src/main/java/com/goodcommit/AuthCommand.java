package com.goodcommit;

import com.goodcommit.ai.OpenCodeClient;
import com.goodcommit.config.Config;
import com.goodcommit.ui.TerminalUi;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/**
 * {@code good-commit auth}: show, save or remove the OpenCode API key.
 * The same prompt is reused on the first run when no key is configured yet.
 */
@Command(name = "auth", description = "Show, save or remove your OpenCode API key")
public final class AuthCommand implements Runnable {

    public static final int KEY_SAVED = 0;
    public static final int KEY_SKIPPED = 1;
    public static final int KEY_FAILED = 2;

    @Option(names = {"--plan"}, description = "Plan the key belongs to: go or zen")
    private String plan;

    @Option(names = {"--remove"}, description = "Remove the saved key and plan")
    private boolean remove;

    @Option(names = {"--help", "-h"}, description = "Show help")
    private boolean help;

    private int exitCode = 0;

    public int resultCode() {
        return exitCode;
    }

    @Override
    public void run() {
        if (help) {
            new CommandLine(this).usage(System.out);
            return;
        }
        String requestedPlan = Config.normalizePlan(plan);
        if (plan != null && !plan.trim().isEmpty() && requestedPlan == null) {
            System.err.println("Unknown --plan '" + plan + "'. Expected 'go' or 'zen'.");
            exitCode = 2;
            return;
        }

        Config config = Config.load();

        if (remove) {
            boolean removed = clearKey(config);
            if (!removed) {
                TerminalUi.println("No saved key to remove.");
            }
            return;
        }

        printStatus(config);

        try {
            int outcome = promptAndSaveKey(config, requestedPlan);
            if (outcome == KEY_FAILED) {
                exitCode = 1;
                return;
            }
            if (outcome == KEY_SKIPPED && config.hasStoredApiKey()) {
                boolean drop = TerminalUi.askYesNo("Remove the saved key?", false);
                if (drop) {
                    clearKey(config);
                }
            }
        } catch (TerminalUi.CancelledException e) {
            TerminalUi.println("Cancelled.");
            exitCode = 130;
        } catch (TerminalUi.EndOfInputException e) {
            TerminalUi.println("No input available; nothing was changed.");
            exitCode = 1;
        }
    }

    private static void printStatus(Config config) {
        String key = config.getApiKey();
        if (key.isEmpty()) {
            TerminalUi.println("OpenCode API key: not set");
        } else if (config.hasEnvApiKey()) {
            TerminalUi.println("OpenCode API key: " + Config.maskKey(key)
                    + " (from the OPENCODE_API_KEY environment variable)");
        } else {
            TerminalUi.println("OpenCode API key: " + Config.maskKey(key)
                    + " (stored in " + config.file() + ")");
        }
        String explicitPlan = config.getPlanExplicit();
        TerminalUi.println("Plan: " + (explicitPlan == null
                ? "not chosen yet (defaults to zen)"
                : explicitPlan + (config.hasEnvApiKey() && !config.hasStoredApiKey() ? " (inferred)" : "")));
        TerminalUi.println("Model: " + config.getModel());
    }

    private static boolean clearKey(Config config) {
        if (!config.hasStoredApiKey() && config.getPlanExplicit() == null) {
            return false;
        }
        config.clearApiKey();
        config.clearPlan();
        if (config.hasEnvApiKey()) {
            TerminalUi.println("Removed the saved key. Note: OPENCODE_API_KEY is still set in your"
                    + " environment and will be used instead.");
        } else {
            TerminalUi.println("Saved key removed from " + config.file() + ".");
        }
        return config.save();
    }

    /**
     * Asks for a key and its plan, verifies the key against that plan's model list and saves
     * both. Returns {@link #KEY_SAVED}, {@link #KEY_SKIPPED} (blank key) or {@link #KEY_FAILED}.
     */
    public static int promptAndSaveKey(Config config, String presetPlan) {
        OpenCodeClient client = new OpenCodeClient();
        String chosenPlan = Config.normalizePlan(presetPlan);
        for (int attempt = 1; attempt <= 3; attempt++) {
            TerminalUi.println("\nPaste your OpenCode API key. It will be stored in plain text at "
                    + config.file() + ", restricted to your user account where the filesystem allows it.");
            String key;
            try {
                key = TerminalUi.readPassword("OpenCode API key (press Enter to skip): ");
            } catch (TerminalUi.CancelledException | TerminalUi.EndOfInputException e) {
                return KEY_SKIPPED;
            }
            if (key == null || key.trim().isEmpty()) {
                TerminalUi.println("No key entered; continuing without automatic messages.");
                return KEY_SKIPPED;
            }
            key = key.trim();

            if (chosenPlan == null) {
                chosenPlan = promptForPlan();
                if (chosenPlan == null) {
                    return KEY_SKIPPED;
                }
            }

            try {
                client.verifyKey(chosenPlan, key);
            } catch (OpenCodeClient.OpenCodeException e) {
                TerminalUi.println("That key did not work: " + e.getMessage());
                if (attempt < 3) {
                    TerminalUi.println("Press Enter at the next prompt to skip, or try again.");
                }
                continue;
            }

            config.setApiKey(key);
            config.setPlan(chosenPlan);
            if (!config.hasModel()) {
                config.setModel(OpenCodeClient.DEFAULT_MODEL);
            }
            if (!config.save()) {
                return KEY_FAILED;
            }
            if (config.ensureInstructionsTemplate()) {
                TerminalUi.println("Created a starter instructions file at " + config.instructionsFile()
                        + " - edit it any time to steer how commit messages are written.");
            }
            TerminalUi.println("Saved. Future commits will use " + OpenCodeClient.planName(chosenPlan)
                    + " with model " + config.getModel() + ".");
            if (config.hasEnvApiKey()) {
                TerminalUi.println("Note: OPENCODE_API_KEY is set in your environment and takes"
                        + " precedence over the saved key.");
            }
            return KEY_SAVED;
        }
        TerminalUi.println("The key could not be verified after 3 attempts. Nothing was saved.");
        return KEY_FAILED;
    }

    private static String promptForPlan() {
        for (int i = 0; i < 5; i++) {
            String answer;
            try {
                answer = TerminalUi.askLine(
                        "Use the OpenCode Go subscription or pay-as-you-go Zen? [go/zen] (zen): ");
            } catch (TerminalUi.CancelledException | TerminalUi.EndOfInputException e) {
                return null;
            }
            if (answer.isEmpty()) {
                return "zen";
            }
            String normalized = Config.normalizePlan(answer);
            if (normalized != null) {
                return normalized;
            }
            TerminalUi.println("Please answer 'go' or 'zen' (or press Enter for zen).");
        }
        return "zen";
    }

}