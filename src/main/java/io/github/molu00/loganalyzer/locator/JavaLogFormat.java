package io.github.molu00.loganalyzer.locator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Java 應用程式 log（Logback、Log4j 等常見格式）。
 *
 * 找兩種錯誤：
 *   1. 等級為 ERROR／FATAL／SEVERE 的 log；如果下一行接著 stack trace，一起算成同一筆
 *   2. 沒有 log 前綴、直接印出的例外，例如 Exception in thread "main" java.lang.OutOfMemoryError
 *
 * 讀 stack trace 時會標出：
 *   - Caused by：一層一層往下找，最後一個是「根本原因」
 *   - 自己程式的那一行：從根本原因開始往外找第一個屬於自己套件的框架，通常就是要修改的地方
 */
public class JavaLogFormat implements LogFormat {

    // 注意：這些規則會套用在使用者上傳的任意內容上。
    // 為了避免特製的超長行讓比對變得極慢或耗盡堆疊（ReDoS），一律使用「佔有型」量詞（*+、++），
    // 比對失敗時不回頭重試，也不使用會重複的群組，讓比對時間與行長成正比。
    private static final Pattern LEVEL = Pattern.compile("(?<![\\w.])(ERROR|FATAL|SEVERE)(?![\\w.])");
    /** 完整類別名稱，例如 java.lang.NullPointerException（至少要有一個點）。 */
    private static final String CLASS_NAME = "[A-Za-z_$][\\w$]*+\\.[\\w$.]*+";
    private static final Pattern EXCEPTION = Pattern.compile(
            "^(?:Exception in thread \"[^\"]*+\" )?(" + CLASS_NAME + ")(?<=Exception|Error|Throwable)(?::\\s?(.*))?$");
    private static final Pattern CAUSED_BY = Pattern.compile("^\\s*+Caused by: (" + CLASS_NAME + ")(?::\\s?(.*))?$");
    /** at 模組/類別.方法(檔名:行號)；類別與方法在程式裡用最後一個點分開。 */
    private static final Pattern FRAME = Pattern.compile("^\\s++at (?:[\\w.$-]++/)?+([\\w$.<>]++)\\((.*)\\)\\s*+$");
    private static final Pattern STACK_OTHER = Pattern.compile("^\\s++(?:\\.\\.\\. \\d++ (?:more|common frames omitted)|Suppressed: .*)$");

    @Override
    public String id() {
        return "java";
    }

    @Override
    public String label() {
        return "Java 應用程式";
    }

    @Override
    public String description() {
        return "找出 ERROR／FATAL 等級的 log 與 Exception、stack trace，標出 Caused by 與自己程式的那一行。";
    }

    @Override
    public boolean usesOwnPackages() {
        return true;
    }

    @Override
    public List<Finding> scan(List<String> lines, ScanOptions options) {
        List<Finding> findings = new ArrayList<>();
        String lastTime = "";
        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            String time = Timestamps.leading(line);
            if (!time.isEmpty()) {
                lastTime = time;
            }
            if (isErrorLogLine(line)) {
                Stack stack = i + 1 < lines.size() && EXCEPTION.matcher(lines.get(i + 1)).matches()
                        ? readStack(lines, i + 1, options) : null;
                findings.add(toFinding(lines, i, stack, time.isEmpty() ? lastTime : time, time.isEmpty()));
                i = stack == null ? i + 1 : stack.endIndex() + 1;
            } else if (EXCEPTION.matcher(line).matches()) {
                // 直接印出的例外沒有時間，用前一行的時間推測
                Stack stack = readStack(lines, i, options);
                findings.add(toFinding(lines, -1, stack, lastTime, true));
                i = stack.endIndex() + 1;
            } else {
                i++;
            }
        }
        return findings;
    }

    /** 只看訊息前面的部分（時間、等級、執行緒、類別），避免訊息內容剛好有 ERROR 字樣被誤判。 */
    static boolean isErrorLogLine(String line) {
        if (line.isEmpty() || Character.isWhitespace(line.charAt(0))) {
            return false;
        }
        return LEVEL.matcher(prefix(line)).find();
    }

    private static String prefix(String line) {
        int cut = messageStart(line);
        return cut < 0 ? line.substring(0, Math.min(line.length(), 80)) : line.substring(0, cut);
    }

    /** 訊息開始的位置：Spring Boot 用「 : 」，Log4j 常用「 - 」。 */
    private static int messageStart(String line) {
        int colon = line.indexOf(" : ");
        int dash = line.indexOf(" - ");
        if (colon < 0) {
            return dash;
        }
        return dash < 0 ? colon : Math.min(colon, dash);
    }

    private static String logMessage(String line) {
        int cut = messageStart(line);
        if (cut >= 0) {
            return line.substring(cut + 3).strip();
        }
        Matcher m = LEVEL.matcher(line);
        return m.find() ? line.substring(m.end()).strip() : line.strip();
    }

    // ---- stack trace ----

    /** 例外鏈中的一層。 */
    private record Throwable(String className, String message, int lineIndex, List<Integer> frameIndexes,
                             List<Integer> ownFrameIndexes) {
        String simpleName() {
            return className.substring(className.lastIndexOf('.') + 1);
        }
    }

    private record Stack(List<Throwable> chain, int startIndex, int endIndex) {
        Throwable root() {
            return chain.getLast();
        }
    }

    private static Stack readStack(List<String> lines, int start, ScanOptions options) {
        Matcher header = EXCEPTION.matcher(lines.get(start));
        header.matches();
        List<Throwable> chain = new ArrayList<>();
        Throwable current = new Throwable(header.group(1), nullToEmpty(header.group(2)), start, new ArrayList<>(), new ArrayList<>());
        chain.add(current);
        int k = start + 1;
        while (k < lines.size()) {
            String line = lines.get(k);
            Matcher frame = FRAME.matcher(line);
            Matcher cause = CAUSED_BY.matcher(line);
            if (frame.matches()) {
                current.frameIndexes().add(k);
                if (options.isOwnClass(className(frame.group(1)))) {
                    current.ownFrameIndexes().add(k);
                }
            } else if (cause.matches()) {
                current = new Throwable(cause.group(1), nullToEmpty(cause.group(2)), k, new ArrayList<>(), new ArrayList<>());
                chain.add(current);
            } else if (!STACK_OTHER.matcher(line).matches()) {
                break;
            }
            k++;
        }
        return new Stack(chain, start, k - 1);
    }

    private static Finding toFinding(List<String> lines, int logLineIndex, Stack stack, String time, boolean approx) {
        String logLine = logLineIndex >= 0 ? lines.get(logLineIndex) : null;
        Map<Integer, LineKind> marks = new HashMap<>();
        if (logLineIndex >= 0) {
            marks.put(logLineIndex + 1, LineKind.ERROR);
        }
        if (stack == null) {
            String message = logMessage(logLine);
            return new Finding(logLineIndex + 1, logLineIndex + 1, time, approx, "ERROR 訊息", message, "",
                    List.of(), "java|log|" + Signatures.normalize(message), marks);
        }

        List<Throwable> chain = stack.chain();
        for (int c = 0; c < chain.size(); c++) {
            Throwable t = chain.get(c);
            boolean isRoot = c == chain.size() - 1;
            marks.put(t.lineIndex() + 1, c == 0 ? LineKind.ERROR : isRoot ? LineKind.ROOT_CAUSE : LineKind.CAUSED_BY);
            t.frameIndexes().forEach(f -> marks.put(f + 1, LineKind.FRAME));
            t.ownFrameIndexes().forEach(f -> marks.put(f + 1, LineKind.OWN_CODE));
        }

        // 從根本原因往外找第一個自己程式的框架：根本原因常發生在套件內部（例如連線池），
        // 被截斷成「... 6 more」，真正呼叫它的自己程式在外層的 stack trace 裡
        Integer keyFrame = null;
        for (int c = chain.size() - 1; c >= 0 && keyFrame == null; c--) {
            if (!chain.get(c).ownFrameIndexes().isEmpty()) {
                keyFrame = chain.get(c).ownFrameIndexes().getFirst();
            }
        }
        String location = "";
        if (keyFrame != null) {
            marks.put(keyFrame + 1, LineKind.OWN_KEY);
            location = frameText(lines.get(keyFrame));
        }

        Throwable root = stack.root();
        String message = root.message().isEmpty() && logLine != null ? logMessage(logLine) : root.message();
        List<String> causeChain = chain.stream().map(Throwable::simpleName).toList();
        String signature = "java|" + root.className() + "|"
                + (location.isEmpty() ? Signatures.normalize(message) : location);
        int start = logLineIndex >= 0 ? logLineIndex : stack.startIndex();
        return new Finding(start + 1, stack.endIndex() + 1, time, approx, root.simpleName(), message, location,
                causeChain, signature, marks);
    }

    /** 去掉開頭的「at」與模組名稱，只留「類別.方法(檔名:行號)」。 */
    private static String frameText(String line) {
        Matcher m = FRAME.matcher(line);
        return m.matches() ? m.group(1) + "(" + m.group(2) + ")" : line.strip();
    }

    /** 「類別.方法」去掉最後的方法名稱。 */
    private static String className(String classAndMethod) {
        int dot = classAndMethod.lastIndexOf('.');
        return dot < 0 ? classAndMethod : classAndMethod.substring(0, dot);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s.strip();
    }
}
