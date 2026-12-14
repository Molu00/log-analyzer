package io.github.molu00.loganalyzer.locator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

/**
 * 特製的惡意輸入：超長行、會讓正規表示式大量回溯的內容（ReDoS）。
 * 修正前，這些輸入會讓分析變得極慢，或耗盡堆疊而中斷（StackOverflowError）。
 */
class MaliciousInputTest {

    private static final int LENGTH = 100_000;

    static Stream<Arguments> lines() {
        return Stream.of(
                Arguments.of("java", "a.".repeat(LENGTH / 2) + "b"),
                Arguments.of("java", "\tat " + "a.".repeat(LENGTH / 2)),
                Arguments.of("java", "\tat " + "a/".repeat(LENGTH / 2) + "x(" ),
                Arguments.of("java", "2026-12-10 09:00:00 ERROR 1 --- [m] c.e.A : " + "1".repeat(LENGTH)),
                Arguments.of("java", "2026-12-10 09:00:00 ERROR 1 --- [m] c.e.A : " + "1a".repeat(LENGTH / 2)),
                Arguments.of("linux", "Dec 10 09:00:01 h app[1]: error " + "1".repeat(LENGTH)),
                Arguments.of("linux", "Dec 10 09:00:01 h app[1]: error " + "/a".repeat(LENGTH / 2)),
                Arguments.of("linux", "Dec 10 09:00:01 h app[1]: error " + "1.".repeat(LENGTH / 2)),
                Arguments.of("linux", "Dec 10 09:00:01 h app[1]: error " + "\"".repeat(LENGTH)),
                Arguments.of("linux", "Dec 10 09:00:01 " + "a ".repeat(LENGTH / 2)));
    }

    /** 直接交給各格式比對，不經過行長上限：確認正規表示式本身就不會失控。 */
    @ParameterizedTest
    @MethodSource("lines")
    void 正規表示式本身_超長行也能快速完成(String format, String line) {
        LogFormat f = ErrorLocator.withDefaultFormats().format(format).orElseThrow();
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            List<Finding> findings = f.scan(List.of(line), ScanOptions.ofPackages("a"));
            findings.forEach(x -> Signatures.normalize(x.message()));
        });
    }

    /** 經過完整流程時，超長行會被截斷並註明。 */
    @Test
    void 超長行只分析前面的部分並註明() {
        String line = "Dec 10 09:00:01 h app[1]: error " + "x".repeat(10_000);
        LocatorResult r = ErrorLocator.withDefaultFormats().locate(line, "linux", ScanOptions.NONE, 0);
        String shown = r.lines().getFirst();
        assertTrue(shown.length() < ErrorLocator.MAX_LINE_CHARS + 50);
        assertTrue(shown.endsWith("只分析前 2,000 字）"));
        assertEquals(1, r.findings().size());
    }

    @Test
    void 大量內容的檔案_整體時間在可接受範圍() {
        String hostile = ("Dec 10 09:00:01 h app[1]: error " + "1a/\"".repeat(500) + "\n").repeat(5_000);
        assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> ErrorLocator.withDefaultFormats().locate(hostile, "linux", ScanOptions.NONE, 3));
    }
}
