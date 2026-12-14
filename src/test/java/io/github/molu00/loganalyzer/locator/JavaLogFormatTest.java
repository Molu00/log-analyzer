package io.github.molu00.loganalyzer.locator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JavaLogFormatTest {

    private final JavaLogFormat format = new JavaLogFormat();
    private final ScanOptions own = ScanOptions.ofPackages("com.example");
    private List<String> sample;

    @BeforeEach
    void setUp() throws Exception {
        sample = LogText.lines(Files.readString(Path.of("sample-data/locator/java-sample.log")));
    }

    @Test
    void 範例log_找出5種錯誤共11次() {
        List<ErrorGroup> groups = ErrorLocator.group(format.scan(sample, own));
        assertEquals(11, groups.stream().mapToInt(ErrorGroup::count).sum());
        assertEquals(List.of("NullPointerException", "SocketTimeoutException", "SQLTransientConnectionException",
                "ERROR 訊息", "OutOfMemoryError"), groups.stream().map(ErrorGroup::type).toList());
    }

    @Test
    void 同一行程式發生的NPE_訊息裡的訂單編號不同也合併() {
        ErrorGroup npe = ErrorLocator.group(format.scan(sample, own)).getFirst();
        assertEquals(4, npe.count());
        assertEquals("com.example.trade.order.FeeCalculator.calculate(FeeCalculator.java:42)", npe.location());
        assertEquals("2026-12-10 09:12:44.514", npe.first().time());
        assertEquals("2026-12-10 15:22:51.642", npe.last().time());
    }

    @Test
    void ERROR行與後面的stacktrace算同一筆() {
        Finding npe = format.scan(sample, own).getFirst();
        assertEquals(LineKind.ERROR, npe.markAt(npe.startLine()));
        assertTrue(sample.get(npe.startLine() - 1).contains("ERROR"));
        assertTrue(sample.get(npe.endLine() - 1).contains("Thread.run"));
    }

    @Test
    void 標出CausedBy與根本原因_並從根本原因往外找自己的程式() {
        List<String> log = List.of(
                "2026-12-10 10:31:05.877 ERROR 1 --- [main] c.e.App : Failed to query",
                "org.springframework.jdbc.CannotGetJdbcConnectionException: Failed to obtain JDBC Connection",
                "\tat org.springframework.jdbc.core.JdbcTemplate.execute(JdbcTemplate.java:653)",
                "\tat com.example.account.AccountRepository.findBalance(AccountRepository.java:58)",
                "\tat com.example.web.AccountController.balance(AccountController.java:27)",
                "Caused by: java.lang.IllegalStateException: wrapper",
                "\tat com.zaxxer.hikari.pool.HikariPool.getConnection(HikariPool.java:179)",
                "\t... 3 more",
                "Caused by: java.sql.SQLTransientConnectionException: Connection is not available",
                "\tat com.zaxxer.hikari.pool.HikariPool.createTimeoutException(HikariPool.java:686)",
                "\t... 4 more");
        Finding f = format.scan(log, own).getFirst();
        assertEquals(1, f.startLine());
        assertEquals(11, f.endLine());
        assertEquals("SQLTransientConnectionException", f.type());
        assertEquals("Connection is not available", f.message());
        assertEquals(List.of("CannotGetJdbcConnectionException", "IllegalStateException", "SQLTransientConnectionException"),
                f.causeChain());
        assertEquals(LineKind.CAUSED_BY, f.markAt(6));
        assertEquals(LineKind.ROOT_CAUSE, f.markAt(9));
        assertEquals(LineKind.OWN_KEY, f.markAt(4));
        assertEquals(LineKind.OWN_CODE, f.markAt(5));
        assertEquals(LineKind.FRAME, f.markAt(3));
        assertEquals("com.example.account.AccountRepository.findBalance(AccountRepository.java:58)", f.location());
    }

    @Test
    void 沒有時間的例外_用前一行的時間推測() {
        Finding oom = format.scan(sample, own).getLast();
        assertEquals("OutOfMemoryError", oom.type());
        assertTrue(oom.timeApprox());
        assertEquals("約 2026-12-10 16:45:12.330", oom.displayTime());
        assertEquals("com.example.trade.report.ReportService.loadAllAccounts(ReportService.java:73)", oom.location());
    }

    @Test
    void WARN與INFO不算錯誤_訊息內容剛好有ERROR字樣也不算() {
        List<String> log = List.of(
                "2026-12-10 11:02:10.010  WARN 1 --- [main] c.e.Job : Retry 1/3 after SocketTimeoutException",
                "2026-12-10 11:02:11.000  INFO 1 --- [main] c.e.Job : order status=ERROR updated by user",
                "2026-12-10 11:02:12.000 DEBUG 1 --- [main] c.e.ErrorHandler : handler ready");
        assertTrue(format.scan(log, own).isEmpty());
    }

    @Test
    void Log4j格式的ERROR也找得到() {
        List<String> log = List.of("2026-12-10 09:00:00,123 [main] ERROR com.example.Batch - Batch failed: timeout");
        Finding f = format.scan(log, own).getFirst();
        assertEquals("ERROR 訊息", f.type());
        assertEquals("Batch failed: timeout", f.message());
    }

    @Test
    void 沒有設定自己的套件時_不標示自己的程式() {
        List<Finding> findings = format.scan(sample, ScanOptions.NONE);
        assertEquals(11, findings.size());
        assertTrue(findings.stream().allMatch(f -> f.location().isEmpty()));
        assertFalse(findings.stream().anyMatch(f -> f.marks().containsValue(LineKind.OWN_KEY)));
    }

    @Test
    void 多個套件用逗號隔開_套件名稱要完整比對() {
        ScanOptions options = ScanOptions.ofPackages("com.example, tw.demo");
        assertTrue(options.isOwnClass("tw.demo.App"));
        assertTrue(options.isOwnClass("com.example.trade.Order"));
        assertFalse(options.isOwnClass("com.examplefoo.Order"));
    }
}
