package com.goodcommit;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import com.goodcommit.ai.AiProvider;
import com.goodcommit.ai.AiProviders;
import com.goodcommit.ai.CommitMessageGenerator;
import com.goodcommit.ai.OpenCodeClient;
import com.goodcommit.commit.CommitData;
import com.goodcommit.commit.CommitFormatter;
import com.goodcommit.config.Config;
import com.goodcommit.constants.CommitTypes;
import com.goodcommit.constants.Gitmojis;
import com.goodcommit.edit.EditorLauncher;
import com.goodcommit.git.GitRunner;
import com.goodcommit.helpers.Helpers;
import com.goodcommit.ui.TerminalUi;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

/**
 * Good commit: build a Conventional Commits message and commit it.
 * With an OpenCode key configured the message is generated from the staged changes;
 * with {@code --manual} (or no key) the website-style prompts are used instead.
 */
@Command(name = "good-commit",
        sortOptions = false,
        mixinStandardHelpOptions = false,
        description = "Good commit builds a Conventional Commits message (from your staged changes"
                + " with an AI provider, or through prompts) and commits it.",
        footer = {
                "Commands:",
                "  auth                 Show, save or remove an AI provider API key",
                "  models               Choose the model used to generate messages",
                "  docs                 Open the online documentation",
                "",
                "Quick start:",
                "  good-commit                          Generate from staged diff (uses saved key)",
                "  good-commit --manual                 Interactive prompts",
                "  good-commit --dry-run                Print message, don't commit",
                "",
                "Examples:",
                "  good-commit",
                "  good-commit --manual",
                "  good-commit --model glm-5.3-flash --no-edit",
                "  good-commit --scope-type fix --scope api --description \"handle an expired token\" --dry-run",
                "  good-commit --manual --no-verify --amend",
                "",
                "Anything else is forwarded to `git commit`."})
public final class MainCommand implements Runnable {

    private static final String LOGO =
            " ██████╗  ██████╗  ██████╗ ██████╗      ██████╗ ██████╗ ███╗   ███╗███╗   ███╗██╗████████╗     ██████╗██╗     ██╗\n"
                    + "██╔════╝ ██╔═══██╗██╔═══██╗██╔══██╗    ██╔════╝██╔═══██╗████╗ ████║████╗ ████║██║╚══██╔══╝    ██╔════╝██║     ██║\n"
                    + "██║  ███╗██║   ██║██║   ██║██║  ██║    ██║     ██║   ██║██╔████╔██║██╔████╔██║██║   ██║       ██║     ██║     ██║\n"
                    + "██║   ██║██║   ██║██║  ██║    ██║     ██║   ██║██║╚██╔╝██║██║╚██╔╝██║██║   ██║       ██║     ██║     ██║\n"
                    + "╚██████╔╝╚██████╔╝╚██████╔╝██████╔╝    ╚██████╗╚██████╔╝██║ ╚═╝ ██║██║ ╚═╝ ██║██║   ██║       ╚██████╗███████╗██║\n"
                    + " ╚═════╝  ╚═════╝  ╚═════╝ ╚═════╝      ╚═════╝ ╚═════╝ ╚═╝     ╚═╝╚═╝     ╚═╝╚═╝   ╚═╝        ╚═════╝╚══════╝╚═╝";

    @Option(names = {"--scope-type"}, arity = "0..1", paramLabel = "type", description = "Commit type (feat, fix, docs, style, refactor, perf, test, build, ci, chore, revert)")
    private String scopeType;

    @Option(names = {"--scope"}, arity = "0..1", paramLabel = "scope", description = "Scope of the change, e.g. auth or api")
    private String scope;

    @Option(names = {"--description"}, arity = "0..1", paramLabel = "description", description = "Short commit description")
    private String description;

    @Option(names = {"--commit-body"}, arity = "0..1", paramLabel = "body", description = "Longer commit body")
    private String body;

    @Option(names = {"--breaking-changes"}, arity = "0..1", paramLabel = "text", description = "Breaking change description (adds the ! marker and the BREAKING CHANGE footer)")
    private String breakingChanges;

    @Option(names = {"--breaking", "--draw-attention"}, arity = "0..1", paramLabel = "true|false", description = "Mark the commit as breaking (adds !)")
    private Boolean drawAttention;

    @Option(names = {"--issue-references"}, arity = "0..1", paramLabel = "refs", description = "Issue references, e.g. \"Closes #123, PROJ-456\"")
    private String issueReferences;

    @Option(names = {"--safe"}, arity = "0..1", paramLabel = "true|false", description = "Safe mode (default): open the message in your editor and confirm before committing. --safe=false commits directly")
    private Boolean safeMode;

    @Option(names = {"--manual"}, arity = "0..1", paramLabel = "true|false", description = "Always use the manual prompts, even when an OpenCode key is configured")
    private boolean manual;

    @Option(names = {"--no-edit"}, arity = "0..1", paramLabel = "true|false", description = "Do not open the editor; commit the generated message directly")
    private boolean noEdit;

    @Option(names = {"--dry-run"}, arity = "0..1", paramLabel = "true|false", description = "Print the generated message without committing")
    private boolean dryRun;

    @Option(names = {"--model"}, paramLabel = "model", description = "OpenCode model for this run (overrides the saved model)")
    private String model;

    @Option(names = {"--provider"}, paramLabel = "provider", description = "AI provider for this run: opencode (default), claude or codex")
    private String provider;

    @Option(names = {"--plan"}, paramLabel = "plan", description = "Provider plan/tier for this run (opencode: go or zen)")
    private String plan;

    @Option(names = {"--gitmoji"}, paramLabel = "gitmoji", description = "Gitmoji to use: a code (:bug:), name (bug), emoji, or 'none'")
    private String gitmoji;

    @Option(names = {"--no-gitmoji"}, arity = "0..1", paramLabel = "true|false", description = "Do not add a gitmoji to this commit")
    private boolean noGitmoji;

    @Option(names = {"--gitmoji-format"}, paramLabel = "format", description = "Gitmoji format: emoji or code")
    private String gitmojiFormat;

    @Option(names = {"--gitmoji-position"}, paramLabel = "position", description = "Gitmoji position: after-type or before-type")
    private String gitmojiPosition;

    @Option(names = {"--version", "-v"}, description = "Display the CLI's version")
    private boolean showVersion;

    @Option(names = {"--help", "-h"}, help = true, description = "Show this help")
    private boolean helpRequested;

    @Parameters(arity = "0..*", description = "Git flags passed to git commit, one by one (for example --no-verify)")
    private String[] gitFlags = new String[0];

    private int exitCode = 0;

    public int resultCode() {
        return exitCode;
    }

    @Override
    public void run() {
        try {
            runInternal();
        } catch (TerminalUi.CancelledException e) {
            System.err.println("\nAborted.");
            exitCode = 130;
        } catch (TerminalUi.EndOfInputException e) {
            System.err.println("\nNo more input available; aborting.");
            exitCode = 1;
        }
    }

    private void runInternal() {
        if (helpRequested) {
            new CommandLine(this).usage(System.out);
            return;
        }
        if (showVersion) {
            printVersion();
            return;
        }

        Config config = Config.load();
        if (!validateOptions()) {
            return;
        }
        String effectiveProvider = (provider == null || provider.trim().isEmpty())
                ? config.getProvider() : provider.trim().toLowerCase(java.util.Locale.ROOT);

        boolean typeProvided = scopeType != null && !scopeType.trim().isEmpty();
        boolean scopeProvided = scope != null;
        boolean descriptionProvided = description != null;
        boolean bodyProvided = body != null;
        boolean breakingTextProvided = breakingChanges != null;
        boolean issuesProvided = issueReferences != null;
        boolean gitmojiProvided = noGitmoji || (gitmoji != null && !gitmoji.trim().isEmpty());

        boolean repository = GitRunner.isGitRepository();
        boolean amend = containsAmend(gitFlags);
        if (!dryRun) {
            if (!repository) {
                System.err.println("Not a git repository. Run good-commit inside your project.");
                exitCode = 1;
                return;
            }
            if (!amend && !GitRunner.hasStagedChanges()) {
                System.err.println("No staged changes to commit. Run 'git add ...' first"
                        + " (or pass --amend to rewrite the last commit message).");
                exitCode = 1;
                return;
            }
        }

        boolean forceManual = manual || (dryRun && !repository);
        CommitData data;

        if (forceManual) {
            data = initialData(config);
            runWizard(data, config, typeProvided, scopeProvided, descriptionProvided,
                    breaksProvided(breakingTextProvided), bodyProvided, issuesProvided, gitmojiProvided);
        } else {
            String apiKey = config.getApiKey(effectiveProvider);
            if (apiKey.isEmpty()) {
                AuthCommand.promptAndSaveKey(config, effectiveProvider, plan);
                apiKey = config.getApiKey();
            }
            if (apiKey.isEmpty()) {
                data = initialData(config);
                runWizard(data, config, typeProvided, scopeProvided, descriptionProvided,
                        breaksProvided(breakingTextProvided), bodyProvided, issuesProvided, gitmojiProvided);
            } else {
                data = generateWithAi(config, effectiveProvider, apiKey, typeProvided, scopeProvided, descriptionProvided,
                        breakingTextProvided, bodyProvided, issuesProvided, gitmojiProvided);
                if (data == null) {
                    // The user declined the manual fallback after a generation failure.
                    return;
                }
            }
        }

        finish(data, config);
    }

    private boolean breaksProvided(boolean breakingTextProvided) {
        return breakingTextProvided || drawAttention != null;
    }

    private CommitData initialData(Config config) {
        CommitData data = new CommitData();
        data.useGitmoji = config.isGitmojiEnabled();
        data.gitmojiFormat = config.getGitmojiFormat();
        data.gitmojiPosition = config.getGitmojiPosition();
        applyFlagValues(data, config,
                scopeType != null && !scopeType.trim().isEmpty(),
                scope != null,
                description != null,
                body != null,
                breakingChanges != null,
                issueReferences != null);
        return data;
    }

    /** Applies explicitly provided flags over generated data. */
    private void applyFlagValues(CommitData data, Config config,
                                 boolean typeProvided, boolean scopeProvided, boolean descriptionProvided,
                                 boolean bodyProvided, boolean breakingTextProvided, boolean issuesProvided) {
        if (typeProvided) {
            CommitTypes.CommitType type = CommitTypes.find(scopeType);
            if (type != null) {
                data.type = type.type;
            }
        }
        if (scopeProvided) {
            data.scope = CommitData.normalizeScope(scope);
        }
        if (descriptionProvided) {
            data.description = description == null ? "" : description.trim();
        }
        if (bodyProvided) {
            data.body = body == null ? "" : body;
        }
        if (breakingTextProvided) {
            data.breakingDescription = breakingChanges == null ? "" : breakingChanges;
            data.breaking = true;
        }
        if (drawAttention != null) {
            boolean textBreaks = breakingTextProvided && breakingChanges != null
                    && !breakingChanges.trim().isEmpty();
            data.breaking = drawAttention || textBreaks;
        }
        if (issuesProvided) {
            data.issues.clear();
            data.issues.addAll(Helpers.parseIssueReferences(issueReferences));
        }
        if (noGitmoji) {
            data.useGitmoji = false;
            data.gitmoji = "";
        } else if (gitmoji != null && !gitmoji.trim().isEmpty()) {
            String requested = gitmoji.trim();
            if (isNoneValue(requested)) {
                data.useGitmoji = false;
                data.gitmoji = "";
            } else {
                Gitmojis.Gitmoji found = Gitmojis.find(requested);
                if (found != null) {
                    data.gitmoji = found.code;
                    data.useGitmoji = true;
                }
            }
        }
        if (gitmojiFormat != null && !gitmojiFormat.trim().isEmpty()) {
            data.gitmojiFormat = config.getGitmojiFormat();
            data.gitmojiFormat = "code".equalsIgnoreCase(gitmojiFormat.trim()) ? "code" : "emoji";
        }
        if (gitmojiPosition != null && !gitmojiPosition.trim().isEmpty()) {
            data.gitmojiPosition = "before-type".equalsIgnoreCase(gitmojiPosition.trim())
                    ? "before-type" : "after-type";
        }
    }

    private CommitData generateWithAi(Config config, String provider, String apiKey,
                                      boolean typeProvided, boolean scopeProvided, boolean descriptionProvided,
                                      boolean breakingTextProvided, boolean bodyProvided, boolean issuesProvided,
                                      boolean gitmojiProvided) {
        if (!AiProviders.isSupported(provider)) {
            System.err.println("Provider '" + provider + "' is not supported yet.");
            exitCode = 2;
            return null;
        }
        AiProvider client = AiProviders.create(provider);
        CommitMessageGenerator generator = new CommitMessageGenerator(client, config);

        List<String> plans = new ArrayList<>();
        String explicitPlan = Config.normalizePlan(provider, plan);
        if (explicitPlan == null) {
            explicitPlan = config.getPlanExplicit(provider);
        }
        if (explicitPlan != null) {
            plans.add(explicitPlan);
        } else {
            plans.add("zen");
            plans.add("go");
        }

        String model = resolveModel(client, config, plans.get(0), apiKey);
        TerminalUi.println("Generating a commit message with " + model + " ("
                + OpenCodeClient.planName(plans.get(0)) + ")...");

        CommitData data = null;
        OpenCodeClient.OpenCodeException failure = null;
        for (int i = 0; i < plans.size(); i++) {
            try {
                data = generator.generate(plans.get(i), apiKey, model);
                break;
            } catch (OpenCodeClient.OpenCodeException e) {
                failure = e;
                boolean mayTryOtherPlan = i + 1 < plans.size()
                        && (e.status == 401 || e.status == 403 || e.status == 404);
                if (!mayTryOtherPlan) {
                    break;
                }
            }
        }

        if (data == null) {
            String message = failure == null ? "Generation failed for an unknown reason." : failure.getMessage();
            System.err.println("Could not generate a commit message: " + message);
            boolean useManual;
            try {
                useManual = TerminalUi.askYesNo("Continue with the manual prompts?", true);
            } catch (TerminalUi.EndOfInputException e) {
                useManual = true;
            }
            if (!useManual) {
                TerminalUi.println("Aborted; no commit was created.");
                exitCode = 1;
                return null;
            }
            data = initialData(config);
            runWizard(data, config, typeProvided, scopeProvided, descriptionProvided,
                    breaksProvided(breakingTextProvided), bodyProvided, issuesProvided, gitmojiProvided);
            return data;
        }

        applyFlagValues(data, config, typeProvided, scopeProvided, descriptionProvided,
                bodyProvided, breakingTextProvided, issuesProvided);
        maybePromptBranchTicket(data);
        return data;
    }

    private String resolveModel(AiProvider client, Config config, String plan, String apiKey) {
        if (model != null && !model.trim().isEmpty()) {
            return model.trim();
        }
        if (config.isPromptModelEachTime()) {
            try {
                List<OpenCodeClient.ModelInfo> models = client.fetchModels(plan, apiKey);
                if (!models.isEmpty()) {
                    List<String> labels = new ArrayList<>();
                    int initial = 0;
                    for (int i = 0; i < models.size(); i++) {
                        OpenCodeClient.ModelInfo info = models.get(i);
                        StringBuilder label = new StringBuilder(info.id);
                        if (info.inputPrice != null && info.outputPrice != null) {
                            label.append(String.format(Locale.ROOT, " · in $%.2f / out $%.2f per 1M tokens",
                                    info.inputPrice, info.outputPrice));
                        }
                        if (info.id.equals(config.getModel())) {
                            label.append(" (current)");
                            initial = i;
                        }
                        labels.add(label.toString());
                    }
                    int selected = TerminalUi.pick("Select the model for this commit:", labels,
                            "Use arrow keys or type to filter, Enter to select, Esc to cancel", initial);
                    if (selected >= 0) {
                        return models.get(selected).id;
                    }
                }
            } catch (OpenCodeClient.OpenCodeException e) {
                System.err.println("Could not list models (" + e.getMessage() + "); using " + config.getModel() + ".");
            } catch (RuntimeException e) {
                System.err.println("Model picker unavailable; using " + config.getModel() + ".");
            }
        }
        return config.getModel();
    }

    private void maybePromptBranchTicket(CommitData data) {
        String branch = GitRunner.currentBranch();
        String ticket = GitRunner.extractTicket(branch);
        if (ticket == null) {
            return;
        }
        for (CommitData.Issue issue : data.issues) {
            String reference = CommitFormatter.normalizeReference(issue.reference);
            if (ticket.equalsIgnoreCase(reference)) {
                return;
            }
        }
        boolean add;
        try {
            add = TerminalUi.askYesNo("Branch '" + branch + "' looks like ticket " + ticket
                    + ". Add 'Refs " + ticket + "'?", true);
        } catch (TerminalUi.EndOfInputException e) {
            TerminalUi.println("No input available; ticket reference not added.");
            return;
        }
        if (add) {
            data.issues.add(new CommitData.Issue("Refs", ticket));
        }
    }

    /** The manual wizard: the website's steps, in order, prompting only for what flags did not give. */
    private void runWizard(CommitData data, Config config,
                           boolean typeProvided, boolean scopeProvided, boolean descriptionProvided,
                           boolean breakingProvided, boolean bodyProvided, boolean issuesProvided,
                           boolean gitmojiProvided) {
        TerminalUi.println("\n" + LOGO + "\n\nA CLI alternative for commitzen\n");

        boolean gitmojiChosen = gitmojiProvided;
        if (!typeProvided) {
            String initial = data.type == null || data.type.trim().isEmpty() ? "feat" : data.type;
            data.type = Helpers.selectType(initial).type;
        }
        if (data.useGitmoji && !gitmojiChosen && (data.gitmoji == null || data.gitmoji.isEmpty())) {
            String forType = Gitmojis.forType(data.type);
            if (forType != null) {
                data.gitmoji = forType;
            }
        }
        if (data.useGitmoji && !gitmojiChosen) {
            String answer = TerminalUi.askLine("Gitmoji: " + Helpers.describeGitmoji(data.gitmoji)
                    + " (press Enter to keep, 'g' to choose another, 'none' to disable): ");
            if ("g".equalsIgnoreCase(answer)) {
                Gitmojis.Gitmoji chosen = Helpers.selectGitmoji(data.gitmoji);
                if (chosen == null) {
                    data.useGitmoji = false;
                    data.gitmoji = "";
                } else {
                    data.gitmoji = chosen.code;
                    gitmojiChosen = true;
                }
            } else if (isNoneValue(answer)) {
                data.useGitmoji = false;
                data.gitmoji = "";
            } else if (!answer.isEmpty()) {
                Gitmojis.Gitmoji typed = Gitmojis.find(answer);
                if (typed != null) {
                    data.gitmoji = typed.code;
                    gitmojiChosen = true;
                } else {
                    TerminalUi.println("Unknown gitmoji '" + answer + "'; keeping " + Helpers.describeGitmoji(data.gitmoji) + ".");
                }
            }
        }

        if (!scopeProvided) {
            data.scope = Helpers.promptScope(config);
        }
        if (!descriptionProvided) {
            data.description = Helpers.promptDescription();
        }

        if (!breakingProvided) {
            boolean breaking = Helpers.promptBreaking();
            data.breaking = breaking;
            if (breaking) {
                data.breakingDescription = Helpers.promptBreakingDescription();
                if (!gitmojiChosen && data.useGitmoji) {
                    data.gitmoji = Gitmojis.BREAKING_GITMOJI;
                }
            }
        } else if (data.breaking && !gitmojiChosen && data.useGitmoji) {
            data.gitmoji = Gitmojis.BREAKING_GITMOJI;
        }

        if (!bodyProvided) {
            data.body = Helpers.promptBody();
        }
        if (!issuesProvided) {
            Helpers.promptIssues(data);
        }
        Helpers.promptCoAuthors(data);
        Helpers.promptFooters(data);
    }

    private void finish(CommitData data, Config config) {
        if (data.type == null || data.type.trim().isEmpty()) {
            data.type = "feat";
        }
        String message = CommitFormatter.format(data).fullMessage;
        Helpers.printValidation(CommitFormatter.validate(data));

        if (dryRun) {
            TerminalUi.println("\n--- generated commit message ---");
            TerminalUi.println(message);
            TerminalUi.println("--- end of message ---");
            return;
        }

        if (data.description == null || data.description.trim().isEmpty()) {
            System.err.println("Commit aborted: the description is empty.");
            exitCode = 1;
            return;
        }

        String finalMessage;
        boolean skipEdit = noEdit || Boolean.FALSE.equals(safeMode);
        if (skipEdit) {
            Helpers.printMessagePreview(message);
            finalMessage = message;
        } else {
            Helpers.printMessagePreview(message);
            String edited;
            try {
                edited = EditorLauncher.edit(message);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.err.println("Editor interrupted; no commit was created.");
                exitCode = 1;
                return;
            } catch (IOException e) {
                System.err.println("Could not open the editor: " + e.getMessage()
                        + ". Set GIT_EDITOR or EDITOR, or rerun with --no-edit.");
                exitCode = 1;
                return;
            }
            if (edited == null || edited.trim().isEmpty()) {
                System.err.println("Commit aborted: the commit message is empty.");
                exitCode = 1;
                return;
            }
            finalMessage = stripTrailingWhitespace(edited);
            if (!TerminalUi.askYesNo("Commit with this message?", true)) {
                TerminalUi.println("Aborted; no commit was created.");
                exitCode = 1;
                return;
            }
        }

        GitRunner.Result result;
        try {
            result = GitRunner.commit(finalMessage, cleanGitFlags());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Git was interrupted; no commit was created.");
            exitCode = 1;
            return;
        } catch (IOException e) {
            System.err.println("Could not run git: " + e.getMessage());
            exitCode = 1;
            return;
        }

        if (!result.stdout.trim().isEmpty()) {
            TerminalUi.print(result.stdout);
        }
        if (!result.stderr.trim().isEmpty()) {
            System.err.print(result.stderr);
        }

        if (result.isSuccess()) {
            TerminalUi.println("\nCommit created successfully. Full commit message:\n" + finalMessage);
            String scope = CommitData.normalizeScope(data.scope);
            if (!scope.isEmpty()) {
                config.addScope(scope);
            }
        } else {
            System.err.println("\nError while trying to create commit.");
            exitCode = result.exitCode != 0 ? result.exitCode : 1;
        }
    }

    private boolean validateOptions() {
        String effectiveProvider = (provider == null || provider.trim().isEmpty()) ? "opencode" : provider.trim();
        if (!AiProviders.isSupported(effectiveProvider)) {
            System.err.println("Unknown --provider '" + effectiveProvider + "'. Expected 'opencode' (claude and codex are not supported yet).");
            exitCode = 2;
            return false;
        }
        if (plan != null && !plan.trim().isEmpty()
                && Config.normalizePlan(effectiveProvider, plan) == null) {
            System.err.println("Unknown --plan '" + plan + "' for provider '" + effectiveProvider + "'.");
            exitCode = 2;
            return false;
        }
        if (scopeType != null && !scopeType.trim().isEmpty() && CommitTypes.find(scopeType) == null) {
            System.err.println("Unknown --scope-type '" + scopeType + "'. Expected one of: "
                    + CommitTypes.names() + ".");
            exitCode = 2;
            return false;
        }
        if (gitmoji != null && !gitmoji.trim().isEmpty() && !isNoneValue(gitmoji.trim())
                && Gitmojis.find(gitmoji.trim()) == null) {
            System.err.println("Unknown --gitmoji '" + gitmoji + "'. Use a code like :bug:, a name like bug, an emoji, or 'none'.");
            exitCode = 2;
            return false;
        }
        if (gitmojiFormat != null && !gitmojiFormat.trim().isEmpty()
                && !"emoji".equalsIgnoreCase(gitmojiFormat.trim())
                && !"code".equalsIgnoreCase(gitmojiFormat.trim())) {
            System.err.println("Unknown --gitmoji-format '" + gitmojiFormat + "'. Expected 'emoji' or 'code'.");
            exitCode = 2;
            return false;
        }
        if (gitmojiPosition != null && !gitmojiPosition.trim().isEmpty()
                && !"after-type".equalsIgnoreCase(gitmojiPosition.trim())
                && !"before-type".equalsIgnoreCase(gitmojiPosition.trim())) {
            System.err.println("Unknown --gitmoji-position '" + gitmojiPosition
                    + "'. Expected 'after-type' or 'before-type'.");
            exitCode = 2;
            return false;
        }
        return true;
    }

    private static boolean isNoneValue(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return "none".equals(normalized) || "off".equals(normalized) || "no".equals(normalized);
    }

    private List<String> cleanGitFlags() {
        List<String> flags = new ArrayList<>();
        if (gitFlags == null) {
            return flags;
        }
        boolean separatorSeen = false;
        for (String flag : gitFlags) {
            if (!separatorSeen && "--".equals(flag)) {
                separatorSeen = true;
                continue;
            }
            flags.add(flag);
        }
        return flags;
    }

    private static boolean containsAmend(String[] flags) {
        if (flags == null) {
            return false;
        }
        for (String flag : flags) {
            if (flag != null && (flag.equals("--amend") || flag.startsWith("--amend="))) {
                return true;
            }
        }
        return false;
    }

    private static String stripTrailingWhitespace(String value) {
        int end = value.length();
        while (end > 0 && Character.isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    private void printVersion() {
        String version = "unknown";
        InputStream input = MainCommand.class.getClassLoader().getResourceAsStream("project.properties");
        if (input != null) {
            Properties properties = new Properties();
            try {
                properties.load(input);
                String loaded = properties.getProperty("version");
                if (loaded != null && !loaded.trim().isEmpty()) {
                    version = loaded.trim();
                }
            } catch (IOException ignored) {
                // Fall back to the placeholder below.
            }
        }
        TerminalUi.println("Good commit version: " + version);
    }

    /** The first argument, or an empty string when no arguments were given. */
    static String commandName(String[] args) {
        return args != null && args.length > 0 && args[0] != null ? args[0] : "";
    }

    public static int execute(String[] args) {
        int exit = 0;
        MainCommand root = null;
        AuthCommand auth = null;
        ModelsCommand models = null;
        String command = commandName(args);
        try {
            if ("auth".equals(command)) {
                auth = new AuthCommand();
                int code = new CommandLine(auth)
                        .setUnmatchedOptionsArePositionalParams(true)
                        .execute(Arrays.copyOfRange(args, 1, args.length));
                exit = auth.resultCode() != 0 ? auth.resultCode() : code;
            } else if ("models".equals(command)) {
                models = new ModelsCommand();
                int code = new CommandLine(models)
                        .setUnmatchedOptionsArePositionalParams(true)
                        .execute(Arrays.copyOfRange(args, 1, args.length));
                exit = models.resultCode() != 0 ? models.resultCode() : code;
            } else if ("docs".equals(command)) {
                try {
                    java.awt.Desktop.getDesktop().browse(new java.net.URI("https://gukkey.github.io/good-commit-cli/"));
                } catch (Exception e) {
                    System.out.println("Documentation: https://gukkey.github.io/good-commit-cli/");
                }
                exit = 0;
            } else if ("help".equals(command)) {
                root = new MainCommand();
                new CommandLine(root).usage(System.out);
                exit = 0;
            } else if (!Helpers.validateArgs(args)) {
                System.err.println("Wrong arguments: -m is not allowed because good-commit builds the"
                        + " commit message itself. Remove -m; any other git flags can follow the"
                        + " good-commit options (see 'good-commit --help').");
                exit = 2;
            } else {
                root = new MainCommand();
                int code = new CommandLine(root)
                        .setUnmatchedOptionsArePositionalParams(true)
                        .execute(args);
                exit = root.resultCode() != 0 ? root.resultCode() : code;
            }
        } finally {
            TerminalUi.close();
        }
        return exit;
    }

    public static void main(String[] args) {
        initUtf8();
        System.exit(execute(args));
    }

    private static void initUtf8() {
        try {
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true,
                    StandardCharsets.UTF_8.name()));
            System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true,
                    StandardCharsets.UTF_8.name()));
        } catch (Exception ignored) {
            // Keep the platform streams when they cannot be replaced.
        }
    }
}