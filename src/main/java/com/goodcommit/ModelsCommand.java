package com.goodcommit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.goodcommit.ai.AiProviders;
import com.goodcommit.ai.OpenCodeClient;
import com.goodcommit.config.Config;
import com.goodcommit.ui.TerminalUi;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/** {@code good-commit models}: pick the OpenCode model used to generate commit messages. */
@Command(name = "models", description = "Choose the OpenCode model used to generate commit messages")
public final class ModelsCommand implements Runnable {

    @Option(names = {"--provider"}, description = "AI provider: opencode (default), claude or codex")
    private String provider;

    @Option(names = {"--plan"}, description = "Plan to list models for: go or zen")
    private String plan;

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
        String effectiveProvider = (provider == null || provider.trim().isEmpty())
                ? "opencode" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if (!AiProviders.isSupported(effectiveProvider)) {
            System.err.println("Unsupported provider '" + effectiveProvider + "'. Currently only 'opencode' is supported.");
            exitCode = 2;
            return;
        }
        String requestedPlan = Config.normalizePlan(effectiveProvider, plan);
        if (plan != null && !plan.trim().isEmpty() && requestedPlan == null) {
            System.err.println("Unknown --plan '" + plan + "' for provider '" + effectiveProvider + "'.");
            exitCode = 2;
            return;
        }

        Config config = Config.load();
        OpenCodeClient client = new OpenCodeClient();

        String apiKey = config.getApiKey(effectiveProvider);
        if (apiKey.isEmpty()) {
            TerminalUi.println("No " + effectiveProvider + " API key is configured yet.");
            try {
                AuthCommand.promptAndSaveKey(config, effectiveProvider, requestedPlan);
            } catch (RuntimeException ignored) {
                // The outcome messages were already printed by the prompt.
            }
            apiKey = config.getApiKey(effectiveProvider);
            if (apiKey.isEmpty()) {
                TerminalUi.println("Run 'good-commit auth --provider " + effectiveProvider + "' to add a key, then 'good-commit models' again.");
                exitCode = 1;
                return;
            }
        }

        String effectivePlan = requestedPlan != null ? requestedPlan : config.getPlan(effectiveProvider);
        TerminalUi.println("Fetching models for " + OpenCodeClient.planName(effectivePlan) + "...");

        List<OpenCodeClient.ModelInfo> models;
        try {
            models = client.fetchModels(effectivePlan, apiKey);
        } catch (OpenCodeClient.OpenCodeException e) {
            System.err.println(e.getMessage());
            exitCode = 1;
            return;
        }
        if (models.isEmpty()) {
            System.err.println("OpenCode returned no chat models for " + OpenCodeClient.planName(effectivePlan) + ".");
            exitCode = 1;
            return;
        }

        String currentModel = config.getModel(effectiveProvider);
        List<String> labels = new ArrayList<>();
        int initial = 0;
        for (int i = 0; i < models.size(); i++) {
            OpenCodeClient.ModelInfo model = models.get(i);
            StringBuilder label = new StringBuilder(model.id);
            if (model.inputPrice != null && model.outputPrice != null) {
                label.append(String.format(Locale.ROOT, " · in $%.2f / out $%.2f per 1M tokens",
                        model.inputPrice, model.outputPrice));
            }
            if (model.id.equals(currentModel)) {
                label.append(" (current)");
                initial = i;
            }
            labels.add(label.toString());
        }

        int selected;
        try {
            selected = TerminalUi.pick("Select the model for generating commit messages ("
                            + OpenCodeClient.planName(effectivePlan) + "):",
                    labels, "Use arrow keys or type to filter, Enter to select, Esc to cancel", initial);
        } catch (TerminalUi.CancelledException | TerminalUi.EndOfInputException e) {
            TerminalUi.println("Model unchanged: " + currentModel);
            exitCode = 130;
            return;
        }
        if (selected < 0) {
            TerminalUi.println("Model unchanged: " + currentModel);
            return;
        }

        String chosen = models.get(selected).id;
        config.setModel(effectiveProvider, chosen);
        if (requestedPlan != null) {
            config.setPlan(effectiveProvider, requestedPlan);
        }
        if (!config.save()) {
            System.err.println("Could not save the chosen model to " + config.file() + ".");
            exitCode = 1;
            return;
        }
        TerminalUi.println("Model saved: " + chosen
                + ". It will be used to generate commit messages until you change it here.");
    }
}