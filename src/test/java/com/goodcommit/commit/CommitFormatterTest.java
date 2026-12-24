package com.goodcommit.commit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class CommitFormatterTest {

    @Test
    void ticketKeysAreKeptAsIs() {
        CommitData data = new CommitData();
        data.type = "feat";
        data.description = "add the thing";
        data.useGitmoji = false;
        data.issues.add(new CommitData.Issue("Refs", "PROJ-456"));

        String message = CommitFormatter.format(data).fullMessage;

        assertTrue(message.contains("\n\nRefs PROJ-456"), message);
        assertFalse(message.contains("#PROJ-456"), message);
    }

    @Test
    void bareNumbersGainHashPrefix() {
        assertEquals("#123", CommitFormatter.normalizeReference("123"));
        assertEquals("#123", CommitFormatter.normalizeReference("#123"));
        assertEquals("org/repo#78", CommitFormatter.normalizeReference("org/repo#78"));
        assertEquals("PROJ-456", CommitFormatter.normalizeReference("PROJ-456"));
    }

    @Test
    void scopeIsNormalizedLikeTheWebsiteInput() {
        assertEquals("user-auth", CommitData.normalizeScope("  User Auth "));
        assertEquals("", CommitData.normalizeScope(null));
    }

    @Test
    void emptyDescriptionIsAnError() {
        CommitData data = new CommitData();
        data.type = "feat";
        data.description = "";

        List<ValidationIssue> issues = CommitFormatter.validate(data);

        assertEquals(1, issues.size());
        assertEquals("error", issues.get(0).level);
    }

    @Test
    void footersAreSeparatedByBlankLines() {
        CommitData data = new CommitData();
        data.type = "fix";
        data.description = "handle the bug";
        data.body = "Details here.";
        data.useGitmoji = false;
        data.issues.add(new CommitData.Issue("Closes", "9"));

        assertEquals("fix: handle the bug\n\nDetails here.\n\nCloses #9",
                CommitFormatter.format(data).fullMessage);
    }
}