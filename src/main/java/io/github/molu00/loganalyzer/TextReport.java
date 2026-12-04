package io.github.molu00.loganalyzer;

import java.io.PrintStream;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 把分析結果印成純文字報告。 */
public class TextReport {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final PrintStream out;

    public TextReport(PrintStream out) {
        this.out = out;
    }

    public void printFull(Analyzer analyzer, LogParser.Result parsed, List<MaintenanceWindow> maintenance,
                          Analyzer.ClusterRule rule) {
        Analyzer.Summary s = analyzer.summary();
        out.println("==================== Log 異常分析報告 ====================");
        out.printf("分析期間：%s ～ %s%n",
                s.from().format(SampleLogGenerator.TIME_FORMAT), s.to().format(SampleLogGenerator.TIME_FORMAT));
        out.printf("總請求數：%d　失敗：%d　失敗率：%.1f%%%n", s.total(), s.failures(), s.failureRate() * 100);
        if (!parsed.badLineNumbers().isEmpty()) {
            out.printf("⚠ 有 %d 行格式無法解析，已略過（行號：%s）%n",
                    parsed.badLineNumbers().size(), parsed.badLineNumbers());
        }

        section("1. 錯誤碼統計");
        for (Analyzer.ErrorCodeStat e : analyzer.errorCodeStats()) {
            out.printf("  %s  %-14s %-6s %4d 筆（%4.1f%%）%n",
                    e.code(), e.description(), e.side().label(), e.count(), e.shareOfFailures() * 100);
        }

        section("2. 電信商集中失敗事件（" + rule.window().toMinutes() + " 分鐘內 ≥ " + rule.minFailures() + " 筆）");
        List<Analyzer.CarrierIncident> incidents = analyzer.carrierIncidents(rule, maintenance);
        if (incidents.isEmpty()) {
            out.println("  無");
        }
        for (Analyzer.CarrierIncident i : incidents) {
            out.printf("  %s  %s ～ %s  失敗 %d 筆，主要錯誤 %s%n",
                    i.carrier(), i.start().format(HM), i.end().format(HM), i.failures(), i.topErrorCode());
            if (i.announced()) {
                MaintenanceWindow w = i.maintenance().get();
                out.printf("        → 落在已公告維修時段（%s ～ %s %s），可回覆使用單位為電信商維修影響%n",
                        w.start().toLocalTime(), w.end().toLocalTime(), w.description());
            } else {
                out.println("        → ⚠ 查無維修公告，建議主動聯繫電信商確認是否異常");
            }
        }

        section("3. 手機系統版本（標 ★ 為失敗率異常偏高）");
        printGroups(analyzer.byOsVersion());

        section("4. 手機型號");
        printGroups(analyzer.byModel());

        section("5. 驗證方式");
        for (Analyzer.MethodStat m : analyzer.methodStats()) {
            out.printf("  %-13s 請求 %4d　失敗 %4d（%5.1f%%）　主要錯誤 %s%n",
                    m.method(), m.total(), m.failures(), m.failureRate() * 100, m.topErrorCode());
        }
        out.println();
    }

    public void printUser(Analyzer analyzer, String userId) {
        List<LogEntry> records = analyzer.findByUser(userId);
        out.println("==================== 使用者查詢：" + userId + " ====================");
        if (records.isEmpty()) {
            out.println("查無此使用者的紀錄");
            return;
        }
        for (LogEntry e : records) {
            out.printf("  %s  %s  %-12s %-6s %-10s OS %-3s %s%n",
                    e.time().format(SampleLogGenerator.TIME_FORMAT), e.reqId(), e.method(), e.carrier(), e.model(), e.os(),
                    e.success() ? "成功" : "失敗 " + e.errorCode() + " " + ErrorCodes.zhDescription(e.errorCode()));
        }
        List<LogEntry> fails = records.stream().filter(LogEntry::failed).toList();
        out.printf("共 %d 筆，失敗 %d 筆%n", records.size(), fails.size());
        if (!fails.isEmpty()) {
            String top = Analyzer.mostCommonErrorCode(fails);
            out.printf("最常見錯誤：%s %s → 建議：%s%n",
                    top, ErrorCodes.zhDescription(top), ErrorCodes.side(top).nextStep());
        }
        out.println();
    }

    private void printGroups(List<Analyzer.GroupStat> groups) {
        for (Analyzer.GroupStat g : groups) {
            out.printf("  %s %-10s 請求 %4d　失敗 %3d（%5.1f%%）%n",
                    g.suspicious() ? "★" : " ", g.key(), g.total(), g.failures(), g.failureRate() * 100);
        }
    }

    private void section(String title) {
        out.println();
        out.println("■ " + title);
    }
}
