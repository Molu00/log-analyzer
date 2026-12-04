package io.github.molu00.loganalyzer.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PersonalDataGuardTest {

    @Test
    void 擋下完整的身分證字號() {
        assertEquals(List.of("身分證字號"), PersonalDataGuard.findPersonalData("客戶 A123456789 驗證失敗"));
    }

    @Test
    void 擋下完整的手機號碼_有沒有連字號都一樣() {
        assertEquals(List.of("手機號碼"), PersonalDataGuard.findPersonalData("門號 0912345678"));
        assertEquals(List.of("手機號碼"), PersonalDataGuard.findPersonalData("門號 0912-345-678"));
    }

    @Test
    void 遮罩過的資料不會被擋() {
        assertTrue(PersonalDataGuard.findPersonalData("使用者 A12****789，門號 0912***678").isEmpty());
    }

    @Test
    void 一般的案件描述不會被誤擋() {
        assertTrue(PersonalDataGuard.findPersonalData(
                "2025/10/02 上午 10 點，TEL-C 有 11 筆失敗，請求編號 REQ-000067").isEmpty());
    }
}
