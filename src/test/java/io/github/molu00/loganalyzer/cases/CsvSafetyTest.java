package io.github.molu00.loganalyzer.cases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CsvSafetyTest {

    @TempDir
    Path dir;

    @ParameterizedTest
    @ValueSource(strings = {"=HYPERLINK(\"http://evil.example\",\"點我\")", "+1+1", "-2+3", "@SUM(A1)", "\t=1", "'=1", "一般文字", "-", ""})
    void 寫入再讀回_內容不變(String value) {
        assertEquals(value, CsvSafety.unescape(CsvSafety.escape(value)));
    }

    @Test
    void 公式開頭的內容寫入檔案時會加上單引號() throws Exception {
        Path file = dir.resolve("cases.csv");
        CaseRepository repo = new CaseRepository(file);
        String formula = "=HYPERLINK(\"http://evil.example\",\"點我\")";
        CaseRecord saved = repo.add(new CaseRecord(null, LocalDate.of(2026, 12, 14), "-", "MOBILE_ID", "TEL-A", "手機",
                "-", "-", "Wi-Fi", formula, "-", "-", "-", "-", "處理中", 0));

        String csv = Files.readString(file);
        assertTrue(csv.contains("'=HYPERLINK"), "檔案中的公式前面要有單引號");
        assertFalse(csv.contains(",=HYPERLINK") || csv.contains(",\"=HYPERLINK"), "不能有未處理的公式");
        // 讀回程式時內容不變
        assertEquals(formula, repo.findById(saved.id()).orElseThrow().symptom());
        // 一般內容與「-」不受影響
        assertTrue(csv.contains(",Wi-Fi,"));
    }
}
