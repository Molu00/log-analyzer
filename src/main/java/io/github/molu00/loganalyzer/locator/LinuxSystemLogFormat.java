package io.github.molu00.loganalyzer.locator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Linux 系統 log：/var/log/messages、/var/log/syslog、journalctl 的輸出。
 *
 * 每一行的格式是「時間 主機 程式[PID]: 訊息」，例如：
 *   Dec 10 03:20:41 app-server-01 kernel: Out of memory: Killed process 7781 (java)
 *
 * 依下面的規則由上往下比對，先符合的規則決定錯誤類型；
 * 越具體的規則放越前面（例如「登入失敗」要排在通用的 failed 之前）。
 */
public class LinuxSystemLogFormat implements LogFormat {

    /** 時間 主機 程式[PID]: 訊息（時間可以是 syslog 或 ISO 8601 寫法）。 */
    private static final Pattern SYSLOG = Pattern.compile(
            "^(?:[A-Z][a-z]{2} [ \\d]\\d \\d{2}:\\d{2}:\\d{2}|\\d{4}-\\d{2}-\\d{2}T\\S++)\\s++(\\S++)\\s++([^\\s:\\[]++)(?:\\[\\d++\\])?:\\s?(.*)$");
    /** kernel 訊息開頭的開機秒數，例如 [583214.112233]。 */
    private static final Pattern KERNEL_UPTIME = Pattern.compile("^\\[\\s*+\\d++\\.\\d++\\]\\s*+");

    record Rule(String type, Pattern pattern) {
        Rule(String type, String regex) {
            this(type, Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
        }
    }

    static final List<Rule> RULES = List.of(
            new Rule("記憶體不足（OOM）", "\\bout of memory\\b|killed by the oom killer"),
            new Rule("程式異常終止", "\\bsegfault at\\b|general protection fault|\\bcore dumped\\b|\\bkernel panic\\b"),
            new Rule("服務啟動失敗／異常結束",
                    "\\bfailed to start\\b|main process exited, code=\\w+, status=(?!0/)|failed with result '"),
            new Rule("磁碟空間不足", "no space left on device|disk quota exceeded"),
            new Rule("磁碟 I/O 錯誤", "\\bi/o error\\b|read-only file system|\\b(?:ext4|xfs)-fs error"),
            new Rule("登入失敗", "\\bfailed password\\b|\\bauthentication failure\\b|\\binvalid user\\b"),
            new Rule("連線失敗", "connection refused|connection timed out|no route to host|connection reset by peer"),
            new Rule("其他錯誤",
                    "(?<![\\w/.-])(?:error|err|failed|failure|fatal|critical|crit|panic|emerg|alert)(?!\\w|-|\\.\\w)"));

    /** 看起來像錯誤、其實是正常狀態的寫法，例如「0 errors」。 */
    private static final Pattern NOT_AN_ERROR = Pattern.compile(
            "\\b(?:0|no) (?:errors?|failures?)\\b|\\berrors?[=:]\\s?0\\b|level=(?:info|debug|warn(?:ing)?)\\b",
            Pattern.CASE_INSENSITIVE);

    @Override
    public String id() {
        return "linux";
    }

    @Override
    public String label() {
        return "Linux 系統 log";
    }

    @Override
    public String description() {
        return "syslog、/var/log/messages、journalctl 輸出：找出 OOM、服務啟動失敗、磁碟空間不足、登入失敗、連線失敗與其他 error／fail。";
    }

    @Override
    public List<Finding> scan(List<String> lines, ScanOptions options) {
        List<Finding> findings = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            Matcher m = SYSLOG.matcher(line);
            String host = m.matches() ? m.group(1) : "";
            String program = m.matches() ? m.group(2) : "";
            String message = KERNEL_UPTIME.matcher(m.matches() ? m.group(3) : line.strip()).replaceFirst("");
            String type = classify(message);
            if (type == null) {
                continue;
            }
            String location = host.isEmpty() ? program : host + " · " + program;
            findings.add(new Finding(i + 1, i + 1, Timestamps.leading(line), false, type, message, location,
                    List.of(), "linux|" + type + "|" + program + "|" + Signatures.normalize(message),
                    Map.of(i + 1, LineKind.ERROR)));
        }
        return findings;
    }

    /** 回傳錯誤類型；不是錯誤時回傳 null。 */
    static String classify(String message) {
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(message).find()) {
                if (rule.type().equals("其他錯誤") && NOT_AN_ERROR.matcher(message).find()) {
                    return null;
                }
                return rule.type();
            }
        }
        return null;
    }
}
