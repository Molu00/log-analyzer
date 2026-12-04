package io.github.molu00.loganalyzer.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CaseRepositoryTest {

    private static CaseRecord draft(LocalDate date, String symptom) {
        return new CaseRecord(null, date, "E4001", "MOBILE_ID", "TEL-A", "手機", "Nova-8", "14", "Wi-Fi、平板",
                symptom, "原因", "處理方式", "回覆，含逗號,與\"引號\"", "-", "結案");
    }

    @Test
    void 新增的案件可以讀回來_內容完全一致(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));

        CaseRecord saved = repo.add(draft(LocalDate.of(2026, 1, 5), "第一筆"));

        CaseRecord loaded = repo.findById(saved.id()).orElseThrow();
        assertEquals(saved, loaded);
        assertEquals("回覆，含逗號,與\"引號\"", loaded.reply());
    }

    @Test
    void 案件編號依年份自動遞增(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));

        assertEquals("C-2026-001", repo.add(draft(LocalDate.of(2026, 1, 5), "a")).id());
        assertEquals("C-2026-002", repo.add(draft(LocalDate.of(2026, 2, 5), "b")).id());
        assertEquals("C-2027-001", repo.add(draft(LocalDate.of(2027, 1, 5), "c")).id());
    }

    @Test
    void 最新的案件排在最前面(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));
        repo.add(draft(LocalDate.of(2026, 1, 5), "舊的"));
        repo.add(draft(LocalDate.of(2026, 3, 5), "新的"));

        assertEquals("新的", repo.findAll().getFirst().symptom());
    }

    @Test
    void 修改案件後_其他案件不受影響(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));
        CaseRecord a = repo.add(draft(LocalDate.of(2026, 1, 5), "a"));
        CaseRecord b = repo.add(draft(LocalDate.of(2026, 1, 6), "b"));

        CaseRecord closed = new CaseRecord(a.id(), a.date(), a.errorCode(), a.method(), a.carrier(), a.device(),
                a.model(), a.os(), a.keywords(), a.symptom(), "廠商確認原因", a.handling(), a.reply(),
                a.escalatedTo(), "結案");
        repo.update(closed);

        assertEquals("廠商確認原因", repo.findById(a.id()).orElseThrow().cause());
        assertEquals(b, repo.findById(b.id()).orElseThrow());
        assertEquals(2, repo.findAll().size());
    }

    @Test
    void 舊格式的案件檔沒有裝置欄位_也能讀取(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("old.csv");
        java.nio.file.Files.writeString(file,
                "id,date,errorCode,method,carrier,model,os,keywords,symptom,cause,handling,reply,escalatedTo,status\n"
                        + "C-2024-001,2024-05-01,E4001,MOBILE_ID,TEL-A,Nova-8,14,Wi-Fi,症狀,原因,處理,回覆,-,結案\n");

        CaseRecord c = new CaseRepository(file).findAll().getFirst();
        assertEquals("-", c.device());
        assertEquals("Nova-8", c.model());
    }

    @Test
    void 檔案不存在時視為沒有案件(@TempDir Path dir) throws Exception {
        assertTrue(new CaseRepository(dir.resolve("none.csv")).findAll().isEmpty());
    }
}
