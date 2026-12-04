package io.github.molu00.loganalyzer.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CaseRepositoryTest {

    private static CaseRecord draft(LocalDate date, String symptom) {
        return new CaseRecord(null, date, "E4001", "MOBILE_ID", "TEL-A", "手機", "Nova-8", "14", "Wi-Fi、平板",
                symptom, "原因", "處理方式", "回覆，含逗號,與\"引號\"", "-", "處理中", 0);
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
    void 修改案件後_其他案件不受影響_版本加一(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));
        CaseRecord a = repo.add(draft(LocalDate.of(2026, 1, 5), "a"));
        CaseRecord b = repo.add(draft(LocalDate.of(2026, 1, 6), "b"));

        CaseRecord saved = repo.update(a.withStatus("等待廠商回覆", a.version()), a.version());

        assertEquals("等待廠商回覆", repo.findById(a.id()).orElseThrow().status());
        assertEquals(a.version() + 1, saved.version());
        assertEquals(b, repo.findById(b.id()).orElseThrow());
    }

    @Test
    void 已結案的案件不能直接修改(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));
        CaseRecord a = repo.add(draft(LocalDate.of(2026, 1, 5), "a"));
        CaseRecord closed = repo.update(a.withStatus("結案", a.version()), a.version());

        assertThrows(CaseClosedException.class,
                () -> repo.update(closed.withStatus("處理中", closed.version()), closed.version()));
    }

    @Test
    void 用舊版本送出的修改會被拒絕_不會蓋掉新資料(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));
        CaseRecord a = repo.add(draft(LocalDate.of(2026, 1, 5), "a"));
        repo.update(a.withStatus("等待廠商回覆", a.version()), a.version());

        // 模擬從「上一頁」送出開始編輯時的舊表單（版本還是舊的）
        assertThrows(StaleCaseException.class, () -> repo.update(a.withStatus("處理中", a.version()), a.version()));
        assertEquals("等待廠商回覆", repo.findById(a.id()).orElseThrow().status());
    }

    @Test
    void 重新開啟後狀態回到處理中_可以再修改(@TempDir Path dir) throws Exception {
        CaseRepository repo = new CaseRepository(dir.resolve("cases.csv"));
        CaseRecord a = repo.add(draft(LocalDate.of(2026, 1, 5), "a"));
        repo.update(a.withStatus("結案", a.version()), a.version());

        CaseRecord reopened = repo.reopen(a.id());

        assertTrue(reopened.open());
        repo.update(reopened.withStatus("結案", reopened.version()), reopened.version());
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
