package io.github.molu00.loganalyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 整合測試：用模擬資料跑完整流程，確認埋進去的每個案件都有被抓到。
 */
class SampleScenarioTest {

    @TempDir
    static Path dir;

    static Analyzer analyzer;
    static List<Analyzer.CarrierIncident> incidents;
    static MarkdownReport report;

    @BeforeAll
    static void setUp() throws Exception {
        new SampleLogGenerator().writeTo(dir);
        LogParser.Result parsed = new LogParser().parse(dir.resolve("verify-service.log"));
        assertTrue(parsed.badLineNumbers().isEmpty(), "模擬資料不應該有格式錯誤");
        analyzer = new Analyzer(parsed.entries());
        incidents = analyzer.carrierIncidents(Analyzer.ClusterRule.DEFAULT,
                MaintenanceWindow.load(dir.resolve("carrier-maintenance.csv")));
        report = new MarkdownReport(KnowledgeBase.load(Path.of("sample-data/knowledge-base.csv")));
    }

    @Test
    void 只抓到兩個電信商事件_沒有誤報() {
        assertEquals(2, incidents.size());
    }

    @Test
    void TEL_C未公告的異常被抓到_且標示為未公告() {
        Analyzer.CarrierIncident telC = incidents.stream().filter(i -> i.carrier().equals("TEL-C")).findFirst().orElseThrow();
        assertFalse(telC.announced());
        assertEquals(10, telC.start().getHour());
    }

    @Test
    void TEL_B維修期間的失敗被抓到_且對上維修公告() {
        Analyzer.CarrierIncident telB = incidents.stream().filter(i -> i.carrier().equals("TEL-B")).findFirst().orElseThrow();
        assertTrue(telB.announced());
        assertEquals("核心網路例行維護", telB.maintenance().orElseThrow().description());
    }

    @Test
    void 舊版系統OS9被標記為可疑() {
        assertTrue(analyzer.byOsVersion().stream().anyMatch(g -> g.key().equals("OS 9") && g.suspicious()));
        assertEquals(1, analyzer.byOsVersion().stream().filter(Analyzer.GroupStat::suspicious).count());
    }

    @Test
    void 未開通的金融憑證全部失敗() {
        Analyzer.MethodStat fin = analyzer.methodStats().stream()
                .filter(m -> m.method().equals("FIN_CERT")).findFirst().orElseThrow();
        assertEquals(fin.total(), fin.failures());
        assertEquals("E5001", fin.topErrorCode());
    }

    @Test
    void 反覆失敗的使用者都是門號與電信商不符() {
        List<LogEntry> records = analyzer.findByUser(SampleLogGenerator.REPEAT_FAIL_USER);
        assertFalse(records.isEmpty());
        assertTrue(records.stream().allMatch(e -> "E4001".equals(e.errorCode())));
    }

    @Test
    void 寄給電信商的信不附請求編號() {
        String md = report.daily(analyzer, new LogParser.Result(List.of(), List.of()), List.of(), Analyzer.ClusterRule.DEFAULT);
        String email = md.lines().filter(l -> l.startsWith("> 您好")).findFirst().orElseThrow();
        assertFalse(email.contains("REQ-"), "電信商信件不應附請求編號：" + email);
    }

    @Test
    void 寄給廠商的信不附請求編號() {
        String md = report.userCase(analyzer, SampleLogGenerator.REPEAT_FAIL_USER);
        String vendorSection = md.substring(md.indexOf("詢問驗證服務廠商"), md.indexOf("## 處理結果"));
        assertFalse(vendorSection.contains("REQ-"), "廠商信件在確認系統問題前不應附 Log");
    }
}
