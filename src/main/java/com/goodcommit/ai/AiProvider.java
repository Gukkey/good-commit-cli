package com.goodcommit.ai;

import java.util.List;

/**
 * Abstraction over an AI backend that can draft commit messages. OpenCode is the first
 * implementation; Claude Code and Codex can be added later by implementing this interface
 * without changing the call sites in {@link com.goodcommit.MainCommand} or
 * {@link com.goodcommit.ai.CommitMessageGenerator}.
 */
public interface AiProvider {

    /** Stable id used in config and on the command line, e.g. {@code opencode}. */
    String id();

    /** Default model id when none is saved yet. */
    String defaultModel();

    /** Lists the chat models available for the given plan/key. */
    List<OpenCodeClient.ModelInfo> fetchModels(String plan, String apiKey)
            throws OpenCodeClient.OpenCodeException;

    /** Verifies a key by listing the models it can see. */
    List<OpenCodeClient.ModelInfo> verifyKey(String plan, String apiKey)
            throws OpenCodeClient.OpenCodeException;

    /** Sends a chat completion and returns the assistant text. */
    String generateRaw(String plan, String apiKey, String model,
                       String systemPrompt, String userPrompt, boolean jsonMode)
            throws OpenCodeClient.OpenCodeException;
}