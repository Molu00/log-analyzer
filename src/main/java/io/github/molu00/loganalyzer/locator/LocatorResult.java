package io.github.molu00.loganalyzer.locator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一次分析的結果。
 *
 * @param format       使用的 log 格式
 * @param lines        原始 log（用來顯示前後文）
 * @param contextLines 錯誤前後各顯示幾行
 * @param findings     每一次錯誤，依出現順序
 * @param groups       合併後的錯誤，次數多的排前面
 */
public record LocatorResult(LogFormat format, List<String> lines, int contextLines,
                            List<Finding> findings, List<ErrorGroup> groups) {

    /** stack trace 中連續的框架程式超過這個行數就摺疊起來，讓自己的程式比較好找。 */
    static final int FOLD_THRESHOLD = 5;

    public int totalLines() {
        return lines.size();
    }

    /** 各錯誤類型的次數，例如 {NullPointerException=4, OutOfMemoryError=1}。 */
    public Map<String, Integer> typeCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        groups.forEach(g -> counts.merge(g.type(), g.count(), Integer::sum));
        return counts;
    }

    /**
     * 錯誤本身加上前後各 contextLines 行。
     * 錯誤區塊內連續很多行的框架程式（Spring、JDK）會摺疊成一行，保留頭尾。
     */
    public List<ExcerptLine> excerpt(Finding f) {
        int from = Math.max(1, f.startLine() - contextLines);
        int to = Math.min(lines.size(), f.endLine() + contextLines);
        List<ExcerptLine> out = new ArrayList<>();
        int n = from;
        while (n <= to) {
            boolean inside = n >= f.startLine() && n <= f.endLine();
            LineKind mark = f.markAt(n);
            if (inside && mark == LineKind.FRAME) {
                int runEnd = n;
                while (runEnd + 1 <= f.endLine() && f.markAt(runEnd + 1) == LineKind.FRAME) {
                    runEnd++;
                }
                int runLength = runEnd - n + 1;
                if (runLength > FOLD_THRESHOLD) {
                    out.add(line(n, LineKind.FRAME));
                    out.add(new ExcerptLine(0, "⋯ 省略 " + (runLength - 2) + " 行框架程式（第 " + (n + 1) + "–" + (runEnd - 1) + " 行）",
                            LineKind.FOLD));
                    out.add(line(runEnd, LineKind.FRAME));
                } else {
                    for (int k = n; k <= runEnd; k++) {
                        out.add(line(k, LineKind.FRAME));
                    }
                }
                n = runEnd + 1;
                continue;
            }
            out.add(line(n, mark != null ? mark : inside ? LineKind.BODY : LineKind.CONTEXT));
            n++;
        }
        return out;
    }

    private ExcerptLine line(int number, LineKind kind) {
        return new ExcerptLine(number, lines.get(number - 1), kind);
    }
}
