package com.goodcommit.ai;

/**
 * Factory for {@link AiProvider} instances. Only OpenCode is supported today; Claude Code
 * and Codex will be added here without changing any call site.
 */
public final class AiProviders {

    private AiProviders() {
    }

    public static boolean isSupported(String provider) {
        return provider != null && "opencode".equalsIgnoreCase(provider.trim());
    }

    public static AiProvider create(String provider) {
        String normalized = provider == null ? "" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if ("opencode".equals(normalized)) {
            return new OpenCodeClient();
        }
        throw new IllegalArgumentException(
                "Unsupported AI provider '" + provider + "'. Currently only 'opencode' is supported.");
    }

    public static String normalizeProvider(String provider) {
        if (provider == null) {
            return null;
        }
        String normalized = provider.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }
}