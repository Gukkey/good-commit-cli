package com.goodcommit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MainCommandTest {

    @Test
    void noArgsYieldsEmptyCommand() {
        // Previously args[0] was accessed directly, throwing ArrayIndexOutOfBoundsException.
        assertEquals("", MainCommand.commandName(new String[] {}));
    }

    @Test
    void nullArgsYieldsEmptyCommand() {
        assertEquals("", MainCommand.commandName(null));
    }

    @Test
    void firstArgIsTheCommand() {
        assertEquals("help", MainCommand.commandName(new String[] { "help" }));
        assertEquals("auth", MainCommand.commandName(new String[] { "auth", "--plan", "go" }));
    }
}