package io.github.molu00.loganalyzer.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CaseHistoryTest {

    @Test
    void 異動紀錄依時間順序保存_只列出該案件(@TempDir Path dir) throws Exception {
        CaseHistory history = new CaseHistory(dir.resolve("cases-history.csv"), "molu");
        history.record("C-2026-001", "新增", "-", "處理中", null);
        history.record("C-2026-002", "新增", "-", "處理中", null);
        history.record("C-2026-001", "結案", "處理中", "結案", null);
        history.record("C-2026-001", "重新開啟", "結案", "處理中", "使用單位回報再次發生");

        List<CaseHistory.Entry> entries = history.forCase("C-2026-001");

        assertEquals(List.of("新增", "結案", "重新開啟"), entries.stream().map(CaseHistory.Entry::action).toList());
        assertEquals("使用單位回報再次發生", entries.getLast().note());
        assertEquals("molu", entries.getLast().user());
    }

    @Test
    void 紀錄檔放在案件檔旁邊() {
        assertEquals("cases-history.csv", CaseHistory.besides(Path.of("data/cases.csv")).getFileName().toString());
    }
}
