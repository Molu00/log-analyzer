package io.github.molu00.loganalyzer;

import java.time.LocalDateTime;

/** 測試用的小工具：快速建立一筆 Log 紀錄。 */
final class TestData {

    private TestData() {
    }

    static LocalDateTime at(String hhmmss) {
        return LocalDateTime.parse("2026-11-20T" + hhmmss);
    }

    static LogEntry ok(String time, String carrier) {
        return entry(time, "U01****001", carrier, "Nova-8", "14", null);
    }

    static LogEntry fail(String time, String carrier, String errorCode) {
        return entry(time, "U01****001", carrier, "Nova-8", "14", errorCode);
    }

    static LogEntry entry(String time, String user, String carrier, String model, String os, String errorCode) {
        String method = carrier.equals("-") ? "CITIZEN_CERT" : "MOBILE_ID";
        return new LogEntry(at(time), errorCode == null ? "INFO" : "ERROR", "REQ-" + time.replace(":", ""),
                user, "王*明", "0912***678", method, carrier, model, os, errorCode == null, errorCode);
    }
}
