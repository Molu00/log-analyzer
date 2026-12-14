package io.github.molu00.loganalyzer.locator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ErrorLocatorTest {

    private final ErrorLocator locator = ErrorLocator.withDefaultFormats();

    @Test
    void 預設支援Java與Linux兩種格式() {
        assertEquals(List.of("java", "linux"), locator.formats().stream().map(LogFormat::id).toList());
    }

    @Test
    void 新格式只要實作LogFormat就能加入() {
        LogFormat python = new LogFormat() {
            public String id() { return "python"; }
            public String label() { return "Python"; }
            public String description() { return "Traceback"; }
            public List<Finding> scan(List<String> lines, ScanOptions options) {
                List<Finding> out = new ArrayList<>();
                for (int i = 0; i < lines.size(); i++) {
                    if (lines.get(i).startsWith("Traceback")) {
                        out.add(new Finding(i + 1, i + 1, "", false, "Traceback", "", "", List.of(), "py", Map.of()));
                    }
                }
                return out;
            }
        };
        List<LogFormat> formats = new ArrayList<>(ErrorLocator.defaultFormats());
        formats.add(python);
        ErrorLocator extended = new ErrorLocator(formats);
        assertEquals(1, extended.locate("Traceback (most recent call last):", "python", ScanOptions.NONE, 3).findings().size());
    }

    @Test
    void 不支援的格式() {
        assertThrows(IllegalArgumentException.class, () -> locator.locate("x", "cobol", ScanOptions.NONE, 3));
    }

    @Test
    void 超過行數上限時請使用者先擷取() {
        String huge = "x\n".repeat(ErrorLocator.MAX_LINES + 1);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> locator.locate(huge, "linux", ScanOptions.NONE, 3));
        assertTrue(e.getMessage().contains("grep"));
    }

    @Test
    void Windows換行也能正確算行號() {
        String log = "Dec 10 09:00:00 h app[1]: ok\r\nDec 10 09:00:01 h app[1]: fatal: disk gone\r\n";
        LocatorResult r = locator.locate(log, "linux", ScanOptions.NONE, 3);
        assertEquals(2, r.totalLines());
        assertEquals(2, r.findings().getFirst().startLine());
    }

    @Test
    void 前後文在檔案開頭與結尾不會超出範圍() {
        String log = "Dec 10 09:00:01 h app[1]: fatal: first\nDec 10 09:00:02 h app[1]: ok\nDec 10 09:00:03 h app[1]: fatal: last";
        LocatorResult r = locator.locate(log, "linux", ScanOptions.NONE, 5);
        assertEquals(List.of(1, 2, 3), r.excerpt(r.findings().getFirst()).stream().map(ExcerptLine::number).toList());
    }

    @Test
    void 前後文行數限制在0到10之間() {
        assertEquals(10, locator.locate("a", "linux", ScanOptions.NONE, 99).contextLines());
        assertEquals(0, locator.locate("a", "linux", ScanOptions.NONE, -1).contextLines());
    }

    @Test
    void 連續很多行的框架程式會摺疊_自己的程式不摺疊() {
        List<String> log = new ArrayList<>();
        log.add("java.lang.IllegalStateException: boom");
        log.add("\tat com.example.App.run(App.java:10)");
        for (int i = 0; i < 8; i++) {
            log.add("\tat org.framework.Layer" + i + ".call(Layer" + i + ".java:1)");
        }
        LocatorResult r = locator.locate(String.join("\n", log), "java", ScanOptions.ofPackages("com.example"), 0);
        List<ExcerptLine> excerpt = r.excerpt(r.findings().getFirst());
        assertEquals(List.of(LineKind.ERROR, LineKind.OWN_KEY, LineKind.FRAME, LineKind.FOLD, LineKind.FRAME),
                excerpt.stream().map(ExcerptLine::kind).toList());
        assertEquals("⋯ 省略 6 行框架程式（第 4–9 行）", excerpt.get(3).text());
    }

    @Test
    void 次數多的錯誤排前面_同次數時先出現的排前面() {
        String log = String.join("\n",
                "Dec 10 09:00:01 h a[1]: fatal: alpha",
                "Dec 10 09:00:02 h b[1]: fatal: beta",
                "Dec 10 09:00:03 h b[1]: fatal: beta",
                "Dec 10 09:00:04 h c[1]: fatal: gamma");
        List<ErrorGroup> groups = locator.locate(log, "linux", ScanOptions.NONE, 0).groups();
        assertEquals(List.of("fatal: beta", "fatal: alpha", "fatal: gamma"), groups.stream().map(ErrorGroup::message).toList());
        assertEquals("Dec 10 09:00:02", groups.getFirst().first().time());
        assertEquals("Dec 10 09:00:03", groups.getFirst().last().time());
    }

    @Test
    void 去掉每次都不同的部分() {
        assertEquals("Failed password for root from <ip> port <n> ssh2",
                Signatures.normalize("Failed password for root from 192.0.2.45 port 52144 ssh2"));
        assertEquals("write <path> failed", Signatures.normalize("write /data/settlement/20261210.csv failed"));
        assertEquals("request <str> took <n>ms", Signatures.normalize("request \"GET /api/orders\" took 30ms"));
    }

    @Test
    void 每種格式各找到幾筆_用來提示切換格式() {
        String javaLog = "Exception in thread \"main\" java.lang.IllegalStateException: boom\n\tat com.example.App.main(App.java:5)";
        Map<LogFormat, Integer> counts = locator.countByFormat(javaLog, ScanOptions.NONE);
        assertEquals(1, counts.get(locator.format("java").orElseThrow()));
        assertEquals(0, counts.get(locator.format("linux").orElseThrow()));
    }

    @Test
    void 出現很多次時只列前幾個行號() {
        String log = "Dec 10 09:00:01 h a[1]: fatal: x\n".repeat(12);
        ErrorGroup g = locator.locate(log, "linux", ScanOptions.NONE, 0).groups().getFirst();
        assertEquals("1, 2, 3 … 共 12 處", g.lineNumbersText(3));
        assertEquals(12, g.lineNumbers().size());
    }
}
