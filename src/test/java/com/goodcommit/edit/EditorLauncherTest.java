package com.goodcommit.edit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EditorLauncherTest {

    @Test
    void splitsSimpleCommands() {
        assertEquals(List.of("code", "--wait"), EditorLauncher.splitCommand("code --wait"));
    }

    @Test
    void honoursDoubleQuotedPaths() {
        List<String> tokens = EditorLauncher.splitCommand(
                "\"C:\\Program Files\\Editor\\edit.exe\" --wait");
        assertEquals(List.of("C:\\Program Files\\Editor\\edit.exe", "--wait"), tokens);
    }

    @Test
    void honoursSingleQuotedTokens() {
        assertEquals(List.of("my editor", "--flag"), EditorLauncher.splitCommand("'my editor' --flag"));
    }

    @Test
    void candidatesFollowGitOrderAndAreDeduplicated() {
        assertEquals(List.of("code --wait", "vim", "notepad"),
                EditorLauncher.editorCandidates("code --wait", "code --wait", "vim", "", "notepad"));
        assertEquals(List.of("notepad"),
                EditorLauncher.editorCandidates(null, "  ", null, "", "notepad"));
    }

    @Test
    void resolvesCmdOverExtensionlessDecoy(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("code"), "#!/bin/sh\n");
        Files.writeString(dir.resolve("code.cmd"), "@echo off\n");

        List<String> command = EditorLauncher.buildCommand(List.of("code", "--wait"), List.of(dir), true);

        assertEquals(List.of(dir.resolve("code.cmd").toString(), "--wait"), command);
    }

    @Test
    void prefersExeAndReturnsNullWhenOnlyExtensionlessExists(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("code"), "script");
        assertNull(EditorLauncher.buildCommand(List.of("code"), List.of(dir), true));

        Files.writeString(dir.resolve("code.cmd"), "cmd");
        Files.writeString(dir.resolve("code.exe"), "exe");
        List<String> command = EditorLauncher.buildCommand(List.of("code"), List.of(dir), true);
        assertEquals(dir.resolve("code.exe").toString(), command.get(0));
    }

    @Test
    void addsWaitForVsCodeWhenMissing(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("code.cmd"), "cmd");

        List<String> command = EditorLauncher.buildCommand(List.of("code"), List.of(dir), true);

        assertEquals(List.of(dir.resolve("code.cmd").toString(), "--wait"), command);
    }
}