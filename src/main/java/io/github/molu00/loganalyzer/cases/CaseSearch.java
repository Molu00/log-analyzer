package io.github.molu00.loganalyzer.cases;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 歷史案件搜尋。
 *
 * 用法跟查 Wiki 一樣：輸入錯誤碼或關鍵字（可以一次輸入多個，用空白隔開），
 * 依「相符程度」排序，最像的案件排最前面。
 *
 * 計分方式：
 *   - 錯誤碼完全相符：+10（錯誤碼是最明確的線索）
 *   - 關鍵字標籤相符：+5
 *   - 出現在症狀、原因、處理方式裡：+2
 *   - 出現在裝置、手機型號、電信商、驗證方式：+1
 *
 * 比對時會忽略大小寫、空白和連字號，所以輸入「wifi」也找得到「Wi-Fi」。
 */
public class CaseSearch {

    public record Hit(CaseRecord record, int score) {
    }

    public List<Hit> search(List<CaseRecord> cases, String query) {
        List<String> terms = Arrays.stream(query == null ? new String[0] : query.split("\\s+"))
                .map(CaseSearch::normalize).filter(t -> !t.isEmpty()).toList();
        if (terms.isEmpty()) {
            return cases.stream().map(c -> new Hit(c, 0)).toList();
        }
        return cases.stream()
                .map(c -> new Hit(c, score(c, terms)))
                .filter(h -> h.score() > 0)
                .sorted(Comparator.comparingInt(Hit::score).reversed()
                        .thenComparing(h -> h.record().date(), Comparator.reverseOrder()))
                .toList();
    }

    private int score(CaseRecord c, List<String> terms) {
        int total = 0;
        for (String term : terms) {
            int best = 0;
            if (normalize(c.errorCode()).equals(term)) {
                best = 10;
            } else if (c.keywordList().stream().map(CaseSearch::normalize).anyMatch(k -> k.contains(term))) {
                best = 5;
            } else if (containsAny(term, c.symptom(), c.cause(), c.handling())) {
                best = 2;
            } else if (containsAny(term, c.model(), c.device(), c.carrier(), c.method(), c.id())) {
                best = 1;
            }
            total += best;
        }
        return total;
    }

    private static boolean containsAny(String term, String... fields) {
        for (String f : fields) {
            if (normalize(f).contains(term)) {
                return true;
            }
        }
        return false;
    }

    static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[\\s\\-_]", "");
    }
}
