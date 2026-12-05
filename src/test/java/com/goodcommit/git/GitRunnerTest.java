package com.goodcommit.git;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GitRunnerTest {

    @Test
    void extractsTicketFromBranchNames() {
        assertEquals("PROJ-123", GitRunner.extractTicket("feature/PROJ-123-add-login"));
        assertEquals("ABC-9", GitRunner.extractTicket("fix/abc-9-null-check"));
        assertNull(GitRunner.extractTicket("fix/login"));
        assertNull(GitRunner.extractTicket(null));
    }

    @Test
    void redactsLikelySecrets() {
        String redacted = GitRunner.redactSecrets("api_key = abc123456\nAuthorization: Bearer token98765");

        assertFalse(redacted.contains("abc123456"), redacted);
        assertFalse(redacted.contains("token98765"), redacted);
        assertTrue(redacted.contains("[REDACTED]"), redacted);
    }
}