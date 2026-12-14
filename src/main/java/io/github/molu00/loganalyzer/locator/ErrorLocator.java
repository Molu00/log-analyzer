package io.github.molu00.loganalyzer.locator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Log 錯誤定位器：用指定的格式找出錯誤，把相同的錯誤合併計數，並提供前後文。
 *
 * 各格式只負責「找」，合併與排序在這裡統一處理，所以新增格式時不用重寫這些邏輯。
 */
public class ErrorLocator {

    /** 單次最多分析的行數。太大的檔案請先用 grep、tail 擷取需要的時段。 */
    public static final int MAX_LINES = 200_000;
    public static final int MAX_CONTEXT = 10;
    /** 單行超過這個長度只分析、顯示前面的部分；一般 log 一行不會這麼長，主要是防止特製的超長行拖垮分析。 */
    public static final int MAX_LINE_CHARS = 2_000;

    private final Map<String, LogFormat> formats = new LinkedHashMap<>();

    public ErrorLocator(List<LogFormat> formats) {
        formats.forEach(f -> {
            if (this.formats.put(f.id(), f) != null) {
                throw new IllegalArgumentException("格式代號重複：" + f.id());
            }
        });
    }

    /** 目前支援的格式。新增格式時加在這裡。 */
    public static List<LogFormat> defaultFormats() {
        return List.of(new JavaLogFormat(), new LinuxSystemLogFormat());
    }

    public static ErrorLocator withDefaultFormats() {
        return new ErrorLocator(defaultFormats());
    }

    public List<LogFormat> formats() {
        return List.copyOf(formats.values());
    }

    public Optional<LogFormat> format(String id) {
        return Optional.ofNullable(formats.get(id));
    }

    public LocatorResult locate(String text, String formatId, ScanOptions options, int contextLines) {
        LogFormat format = format(formatId)
                .orElseThrow(() -> new IllegalArgumentException("不支援的 log 格式：" + formatId));
        List<String> lines = clipped(LogText.lines(text));
        if (lines.size() > MAX_LINES) {
            throw new IllegalArgumentException(String.format(
                    "log 共 %,d 行，超過單次上限 %,d 行。請先用 grep 或 tail 擷取需要的時段再分析。",
                    lines.size(), MAX_LINES));
        }
        int context = Math.clamp(contextLines, 0, MAX_CONTEXT);
        List<Finding> findings = format.scan(lines, options);
        return new LocatorResult(format, lines, context, findings, group(findings));
    }

    /** 每種格式找到幾筆錯誤；選錯格式時，可以提示使用者改用哪一種。 */
    public Map<LogFormat, Integer> countByFormat(String text, ScanOptions options) {
        List<String> lines = clipped(LogText.lines(text));
        Map<LogFormat, Integer> counts = new LinkedHashMap<>();
        if (lines.size() <= MAX_LINES) {
            formats.values().forEach(f -> counts.put(f, f.scan(lines, options).size()));
        }
        return counts;
    }

    static List<String> clipped(List<String> lines) {
        return lines.stream()
                .map(l -> l.length() <= MAX_LINE_CHARS ? l
                        : l.substring(0, MAX_LINE_CHARS) + String.format(" …（本行共 %,d 字，只分析前 %,d 字）", l.length(), MAX_LINE_CHARS))
                .toList();
    }

    static List<ErrorGroup> group(List<Finding> findings) {
        Map<String, List<Finding>> bySignature = new LinkedHashMap<>();
        findings.forEach(f -> bySignature.computeIfAbsent(f.signature(), k -> new ArrayList<>()).add(f));
        return bySignature.values().stream()
                .map(ErrorGroup::new)
                .sorted(Comparator.comparingInt(ErrorGroup::count).reversed()
                        .thenComparingInt(g -> g.first().startLine()))
                .toList();
    }
}
