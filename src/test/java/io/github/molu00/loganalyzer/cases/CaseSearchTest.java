package io.github.molu00.loganalyzer.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CaseSearchTest {

    static List<CaseRecord> cases;
    final CaseSearch search = new CaseSearch();

    @BeforeAll
    static void load() throws Exception {
        cases = new CaseRepository(Path.of("sample-data/cases.csv")).findAll();
    }

    private List<String> ids(String query) {
        return search.search(cases, query).stream().map(h -> h.record().id()).toList();
    }

    @Test
    void 輸入錯誤碼_找到所有同錯誤碼的案件() {
        List<String> ids = ids("E4001");
        assertEquals(4, ids.size());
        assertTrue(ids.containsAll(List.of("C-2025-001", "C-2025-002", "C-2025-003", "C-2026-001")));
    }

    @Test
    void 錯誤碼大小寫不影響() {
        assertEquals(ids("E4001"), ids("e4001"));
    }

    @Test
    void 輸入wifi也找得到Wi_Fi() {
        assertTrue(ids("wifi").contains("C-2025-001"));
        assertTrue(ids("WIFI").contains("C-2025-002"));
    }

    @Test
    void 多個關鍵字時_越多條件相符排越前面() {
        // 「平板」只有 C-2025-002 有，所以它應該排第一
        assertEquals("C-2025-002", ids("E4001 平板").getFirst());
    }

    @Test
    void 用中文關鍵字找電信商維修案件() {
        List<String> ids = ids("維修");
        assertTrue(ids.containsAll(List.of("C-2025-005", "C-2025-010")));
    }

    @Test
    void 沒有相符的案件時回傳空清單() {
        assertTrue(ids("完全不存在的關鍵字").isEmpty());
    }

    @Test
    void 沒有輸入時列出全部案件() {
        assertEquals(cases.size(), ids("   ").size());
    }
}
