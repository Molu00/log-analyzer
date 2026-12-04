package io.github.molu00.loganalyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LogParserTest {

    private final LogParser parser = new LogParser();

    @Test
    void 解析成功的紀錄() {
        LogEntry e = parser.parseLine("2026-11-20 09:15:32 INFO  [verify-api] reqId=REQ-000001 user=A12****789 "
                + "name=王*明 phone=0912***678 method=MOBILE_ID carrier=TEL-A model=Nova-8 os=14 result=SUCCESS");

        assertEquals(TestData.at("09:15:32"), e.time());
        assertEquals("REQ-000001", e.reqId());
        assertEquals("A12****789", e.user());
        assertEquals("TEL-A", e.carrier());
        assertTrue(e.success());
        assertNull(e.errorCode());
    }

    @Test
    void 解析失敗的紀錄_訊息含空白也能正確讀取() {
        LogEntry e = parser.parseLine("2026-11-20 10:17:58 ERROR [verify-api] reqId=REQ-000067 user=D10****981 "
                + "name=蔡*婷 phone=0971***838 method=MOBILE_ID carrier=TEL-C model=Nova-9 os=13 "
                + "result=FAIL errorCode=E2002 msg=\"Carrier gateway error\"");

        assertFalse(e.success());
        assertEquals("E2002", e.errorCode());
        assertEquals("OS 13", "OS " + e.os());
    }

    @Test
    void 格式錯誤的行會被略過並記下行號_不會讓程式中斷() {
        List<String> lines = List.of(
                "2026-11-20 09:00:00 INFO  [verify-api] reqId=REQ-1 user=A carrier=TEL-A result=SUCCESS",
                "這一行被截斷了 2026-11-20 09:0",
                "",
                "2026-11-20 09:01:00 ERROR [verify-api] reqId=REQ-2 user=A carrier=TEL-A result=FAIL",
                "2026-99-99 09:02:00 INFO  [verify-api] reqId=REQ-3 user=A carrier=TEL-A result=SUCCESS");

        LogParser.Result result = parser.parse(lines);

        assertEquals(1, result.entries().size());
        // 第 2 行：格式不對；第 4 行：失敗卻沒有錯誤碼；第 5 行：日期不存在。空白行直接略過，不算錯誤。
        assertEquals(List.of(2, 4, 5), result.badLineNumbers());
    }
}
