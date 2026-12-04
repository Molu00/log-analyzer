package io.github.molu00.loganalyzer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把 Log 文字檔解析成 {@link LogEntry}。
 *
 * 格式不對的行不會讓整個程式中斷，而是記下行號、跳過，最後在報告裡告訴使用者有幾行讀不懂。
 * 正式環境的 Log 偶爾會有斷行或被截斷的情況，分析工具要能容忍這種狀況。
 */
public class LogParser {

    /** 開頭固定格式：日期 時間 等級 [服務名稱] 其餘欄位 */
    private static final Pattern LINE = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2})\\s+(\\w+)\\s+\\[([^\\]]+)]\\s+(.*)$");

    /** key=value 或 key="含空白的值" */
    private static final Pattern FIELD = Pattern.compile("(\\w+)=(\"[^\"]*\"|\\S+)");

    public record Result(List<LogEntry> entries, List<Integer> badLineNumbers) {
    }

    public Result parse(Path file) throws IOException {
        return parse(Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    public Result parse(List<String> lines) {
        List<LogEntry> entries = new ArrayList<>();
        List<Integer> bad = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            LogEntry entry = parseLine(line);
            if (entry == null) {
                bad.add(i + 1);
            } else {
                entries.add(entry);
            }
        }
        return new Result(entries, bad);
    }

    /** 解析單一行；格式不對時回傳 null。 */
    LogEntry parseLine(String line) {
        Matcher m = LINE.matcher(line);
        if (!m.matches()) {
            return null;
        }
        LocalDateTime time;
        try {
            time = LocalDateTime.parse(m.group(1), SampleLogGenerator.TIME_FORMAT);
        } catch (DateTimeParseException e) {
            return null;
        }

        Map<String, String> f = new HashMap<>();
        Matcher fm = FIELD.matcher(m.group(4));
        while (fm.find()) {
            String value = fm.group(2);
            if (value.startsWith("\"")) {
                value = value.substring(1, value.length() - 1);
            }
            f.put(fm.group(1), value);
        }

        String result = f.get("result");
        if (f.get("reqId") == null || result == null) {
            return null;
        }
        boolean success = result.equals("SUCCESS");
        if (!success && f.get("errorCode") == null) {
            return null;
        }

        return new LogEntry(
                time,
                m.group(2),
                f.get("reqId"),
                f.getOrDefault("user", "-"),
                f.getOrDefault("name", "-"),
                f.getOrDefault("phone", "-"),
                f.getOrDefault("method", "-"),
                f.getOrDefault("carrier", "-"),
                f.getOrDefault("model", "-"),
                f.getOrDefault("os", "-"),
                success,
                success ? null : f.get("errorCode"));
    }
}
