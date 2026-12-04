package io.github.molu00.loganalyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KnowledgeBaseTest {

    private static final Path SAMPLE_KB = Path.of("sample-data/knowledge-base.csv");

    @Test
    void 每個錯誤碼都有知識庫條目() throws Exception {
        KnowledgeBase kb = KnowledgeBase.load(SAMPLE_KB);

        for (String code : new String[]{"E1001", "E1002", "E2001", "E2002", "E3001", "E4001", "E5001"}) {
            assertTrue(kb.find(code).isPresent(), "知識庫缺少 " + code);
        }
    }

    @Test
    void 回覆使用單位的話術不能出現錯誤碼() throws Exception {
        KnowledgeBase kb = KnowledgeBase.load(SAMPLE_KB);

        for (String code : new String[]{"E1001", "E1002", "E2001", "E2002", "E3001", "E4001", "E5001"}) {
            String reply = kb.find(code).orElseThrow().reply();
            assertFalse(reply.matches(".*E\\d{4}.*"), code + " 的回覆話術出現了錯誤碼：" + reply);
        }
    }

    @Test
    void 排查步驟依全形分隔符號拆成多項() throws Exception {
        KnowledgeBase.Article e4001 = KnowledgeBase.load(SAMPLE_KB).find("E4001").orElseThrow();

        assertEquals(4, e4001.steps().size());
        assertTrue(e4001.needsEscalation());
    }

    @Test
    void 欄位數不對時_清楚指出是第幾行(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("kb.csv");
        Files.writeString(file, "errorCode,title,causes,steps,reply,escalateTo\nE9999,少了欄位\n");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> KnowledgeBase.load(file));
        assertTrue(ex.getMessage().contains("第 2 行"));
    }
}
