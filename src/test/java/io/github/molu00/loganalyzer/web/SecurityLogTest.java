package io.github.molu00.loganalyzer.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SecurityLogTest {

    @Test
    void lineBreaksCannotForgeANewLogLine() {
        assertEquals("/x??[資安] 假紀錄", SecurityLog.clean("/x\r\n[資安] 假紀錄"));
    }

    @Test
    void otherControlCharactersAreReplaced() {
        assertEquals("a?b?c", SecurityLog.clean("a\tb\u001bc"));
    }

    @Test
    void missingValueIsShownAsDash() {
        assertEquals("-", SecurityLog.clean(null));
    }

    @Test
    void longValueIsCut() {
        String cleaned = SecurityLog.clean("a".repeat(500));
        assertEquals(101, cleaned.length());
        assertTrue(cleaned.endsWith("…"));
    }
}
