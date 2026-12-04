package io.github.molu00.loganalyzer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 維運知識庫：每個錯誤碼的常見原因、排查步驟、回覆話術與轉介對象。
 *
 * 實務上這些經驗通常記在團隊的 Wiki 裡，交接時也靠它查歷史案件。
 * 這裡用 CSV 檔保存，維運人員可以直接用 Excel 編輯，不用改程式。
 *
 * CSV 欄位：errorCode,title,causes,steps,reply,escalateTo
 *   causes、steps 有多項時用全形「｜」分隔；內文請用全形逗號，避免與 CSV 分隔符號衝突。
 */
public class KnowledgeBase {

    public record Article(String errorCode, String title, List<String> causes, List<String> steps,
                          String reply, String escalateTo) {
        public boolean needsEscalation() {
            return !escalateTo.isBlank() && !escalateTo.equals("-");
        }
    }

    private final Map<String, Article> articles;

    private KnowledgeBase(Map<String, Article> articles) {
        this.articles = articles;
    }

    public static KnowledgeBase empty() {
        return new KnowledgeBase(Map.of());
    }

    public static KnowledgeBase load(Path file) throws IOException {
        Map<String, Article> map = new HashMap<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty()) {
                continue;
            }
            String[] p = line.split(",", -1);
            if (p.length != 6) {
                throw new IllegalArgumentException("知識庫第 " + (i + 1) + " 行應有 6 個欄位，實際為 " + p.length + "：" + line);
            }
            map.put(p[0].strip(), new Article(p[0].strip(), p[1].strip(), split(p[2]), split(p[3]),
                    p[4].strip(), p[5].strip()));
        }
        return new KnowledgeBase(map);
    }

    public Optional<Article> find(String errorCode) {
        return Optional.ofNullable(articles.get(errorCode));
    }

    public int size() {
        return articles.size();
    }

    private static List<String> split(String s) {
        return Arrays.stream(s.split("｜")).map(String::strip).filter(x -> !x.isEmpty()).toList();
    }
}
