package io.github.molu00.loganalyzer;

import static io.github.molu00.loganalyzer.TestData.at;
import static io.github.molu00.loganalyzer.TestData.entry;
import static io.github.molu00.loganalyzer.TestData.fail;
import static io.github.molu00.loganalyzer.TestData.ok;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AnalyzerTest {

    private static final Analyzer.ClusterRule RULE = Analyzer.ClusterRule.DEFAULT;

    @Nested
    @DisplayName("電信商集中失敗偵測")
    class CarrierIncidents {

        @Test
        void 五分鐘內同一電信商失敗三筆_判定為集中失敗() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-C", "E2002"),
                    fail("10:02:00", "TEL-C", "E2002"),
                    fail("10:04:59", "TEL-C", "E2002")));

            List<Analyzer.CarrierIncident> incidents = a.carrierIncidents(RULE, List.of());

            assertEquals(1, incidents.size());
            assertEquals("TEL-C", incidents.getFirst().carrier());
            assertEquals(3, incidents.getFirst().failures());
        }

        @Test
        void 只有兩筆_未達門檻不算() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-C", "E2002"),
                    fail("10:01:00", "TEL-C", "E2002")));

            assertTrue(a.carrierIncidents(RULE, List.of()).isEmpty());
        }

        @Test
        void 三筆分散超過五分鐘_不算集中() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-C", "E2002"),
                    fail("10:04:00", "TEL-C", "E2002"),
                    fail("10:08:00", "TEL-C", "E2002")));

            assertTrue(a.carrierIncidents(RULE, List.of()).isEmpty());
        }

        @Test
        void 不同電信商各失敗一筆_不會被湊在一起() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-A", "E2002"),
                    fail("10:01:00", "TEL-B", "E2002"),
                    fail("10:02:00", "TEL-C", "E2002")));

            assertTrue(a.carrierIncidents(RULE, List.of()).isEmpty());
        }

        @Test
        void 裝置不支援與驗證方式未開通_不算電信商的問題() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-C", "E3001"),
                    fail("10:01:00", "TEL-C", "E3001"),
                    fail("10:02:00", "TEL-C", "E5001")));

            assertTrue(a.carrierIncidents(RULE, List.of()).isEmpty());
        }

        @Test
        void 相隔很久的兩波失敗_分成兩個事件() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-C", "E2002"),
                    fail("10:01:00", "TEL-C", "E2002"),
                    fail("10:02:00", "TEL-C", "E2002"),
                    fail("15:00:00", "TEL-C", "E2002"),
                    fail("15:01:00", "TEL-C", "E2002"),
                    fail("15:02:00", "TEL-C", "E2002")));

            assertEquals(2, a.carrierIncidents(RULE, List.of()).size());
        }

        @Test
        void 落在維修公告時段_標記為已公告() {
            Analyzer a = new Analyzer(List.of(
                    fail("14:05:00", "TEL-B", "E2001"),
                    fail("14:06:00", "TEL-B", "E2001"),
                    fail("14:07:00", "TEL-B", "E2001")));
            List<MaintenanceWindow> maintenance = List.of(
                    new MaintenanceWindow("TEL-B", at("14:00:00"), at("14:30:00"), "例行維護"));

            assertTrue(a.carrierIncidents(RULE, maintenance).getFirst().announced());
        }

        @Test
        void 維修公告是別家電信商_不能算數() {
            Analyzer a = new Analyzer(List.of(
                    fail("14:05:00", "TEL-C", "E2002"),
                    fail("14:06:00", "TEL-C", "E2002"),
                    fail("14:07:00", "TEL-C", "E2002")));
            List<MaintenanceWindow> maintenance = List.of(
                    new MaintenanceWindow("TEL-B", at("14:00:00"), at("14:30:00"), "例行維護"));

            assertFalse(a.carrierIncidents(RULE, maintenance).getFirst().announced());
        }

        @Test
        void 門檻可以調整() {
            Analyzer a = new Analyzer(List.of(
                    fail("10:00:00", "TEL-C", "E2002"),
                    fail("10:01:00", "TEL-C", "E2002")));

            Analyzer.ClusterRule strict = new Analyzer.ClusterRule(java.time.Duration.ofMinutes(5), 2);
            assertEquals(1, a.carrierIncidents(strict, List.of()).size());
        }
    }

    @Nested
    @DisplayName("手機系統版本分析")
    class OsVersion {

        @Test
        void 失敗率明顯偏高的版本會被標記() {
            List<LogEntry> entries = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                entries.add(entry(String.format("09:%02d:00", i), "U", "TEL-A", "Nova-8", "14", null));
            }
            for (int i = 0; i < 5; i++) {
                entries.add(entry(String.format("10:%02d:00", i), "U", "TEL-A", "Nova-8", "9", "E3001"));
            }

            List<Analyzer.GroupStat> stats = new Analyzer(entries).byOsVersion();

            Analyzer.GroupStat os9 = stats.stream().filter(g -> g.key().equals("OS 9")).findFirst().orElseThrow();
            Analyzer.GroupStat os14 = stats.stream().filter(g -> g.key().equals("OS 14")).findFirst().orElseThrow();
            assertTrue(os9.suspicious());
            assertFalse(os14.suspicious());
        }

        @Test
        void 電信商出事造成的失敗_不會誤判成某個版本有問題() {
            List<LogEntry> entries = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                entries.add(entry(String.format("09:%02d:00", i), "U", "TEL-A", "Nova-8", "14", null));
            }
            for (int i = 0; i < 5; i++) {
                entries.add(entry(String.format("10:%02d:00", i), "U", "TEL-B", "Nova-8", "12", "E2001"));
            }

            List<Analyzer.GroupStat> stats = new Analyzer(entries).byOsVersion();

            assertTrue(stats.stream().noneMatch(Analyzer.GroupStat::suspicious));
        }
    }

    @Test
    void 錯誤碼統計依筆數由多到少排列() {
        Analyzer a = new Analyzer(List.of(
                fail("10:00:00", "TEL-A", "E1001"),
                fail("10:10:00", "TEL-A", "E4001"),
                fail("10:20:00", "TEL-A", "E4001"),
                ok("10:30:00", "TEL-A")));

        List<Analyzer.ErrorCodeStat> stats = a.errorCodeStats();

        assertEquals("E4001", stats.getFirst().code());
        assertEquals(2, stats.getFirst().count());
        assertEquals(2.0 / 3, stats.getFirst().shareOfFailures(), 0.0001);
    }

    @Test
    void 使用者查詢不分大小寫() {
        Analyzer a = new Analyzer(List.of(
                entry("10:00:00", "F22****318", "TEL-A", "Nova-8", "14", "E4001"),
                entry("10:05:00", "A11****111", "TEL-A", "Nova-8", "14", null)));

        assertEquals(1, a.findByUser("f22****318").size());
    }
}
