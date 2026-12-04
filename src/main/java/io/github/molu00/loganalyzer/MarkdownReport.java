package io.github.molu00.loganalyzer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 產生 Markdown 格式的報告，可以直接貼到團隊 Wiki，或在 GitHub 上閱讀。
 *
 * 報告是給維運人員自己用的工作工具，依照實際處理案件的流程設計：
 *   使用單位來信 → 維運排查 →（必要時）聯絡廠商 → 回覆使用單位
 * 所以最上面先列「需要處理的事項」，並附上可以直接修改後寄出的信件草稿。
 */
public class MarkdownReport {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FULL = SampleLogGenerator.TIME_FORMAT;

    private final KnowledgeBase kb;

    public MarkdownReport(KnowledgeBase kb) {
        this.kb = kb;
    }

    // ================= 每日異常分析報告 =================

    public String daily(Analyzer analyzer, LogParser.Result parsed, List<MaintenanceWindow> maintenance,
                        Analyzer.ClusterRule rule) {
        StringBuilder md = new StringBuilder();
        Analyzer.Summary s = analyzer.summary();
        List<Analyzer.CarrierIncident> incidents = analyzer.carrierIncidents(rule, maintenance);

        md.append("# Log 異常分析報告\n\n");
        md.append(String.format("- 分析期間：%s ～ %s%n", s.from().format(FULL), s.to().format(FULL)));
        md.append(String.format("- 總請求數：%d｜失敗：%d｜失敗率：%.1f%%%n", s.total(), s.failures(), s.failureRate() * 100));
        md.append(String.format("- 集中失敗判斷門檻：%d 分鐘內同一電信商失敗 %d 筆以上%n",
                rule.window().toMinutes(), rule.minFailures()));
        if (!parsed.badLineNumbers().isEmpty()) {
            md.append(String.format("- ⚠️ 有 %d 行格式無法解析，已略過（行號：%s）%n",
                    parsed.badLineNumbers().size(), parsed.badLineNumbers()));
        }

        // ---- 需要處理的事項 ----
        md.append("\n## 需要處理的事項\n\n");
        List<String> todos = new ArrayList<>();
        for (Analyzer.CarrierIncident i : incidents) {
            if (!i.announced()) {
                todos.add(String.format("🔴 **%s %s～%s 集中失敗 %d 筆，查無維修公告** → 聯繫電信商確認（草稿見下方）",
                        i.carrier(), i.start().format(HM), i.end().format(HM), i.failures()));
            }
        }
        for (Analyzer.CarrierIncident i : incidents) {
            if (i.announced()) {
                todos.add(String.format("🟡 %s %s～%s 失敗 %d 筆，落在已公告維修時段 → 使用單位來信時，可說明為電信商維修影響",
                        i.carrier(), i.start().format(HM), i.end().format(HM), i.failures()));
            }
        }
        for (Analyzer.GroupStat g : analyzer.byOsVersion()) {
            if (g.suspicious()) {
                todos.add(String.format("🟡 %s 失敗率 %.0f%%（%d／%d），明顯高於其他版本 → 相關案件可建議客戶更新手機系統",
                        g.key(), g.failureRate() * 100, g.failures(), g.total()));
            }
        }
        for (Analyzer.GroupStat g : analyzer.byModel()) {
            if (g.suspicious()) {
                todos.add(String.format("🟡 手機型號 %s 失敗率 %.0f%%（%d／%d），明顯偏高 → 建議以相同型號實測",
                        g.key(), g.failureRate() * 100, g.failures(), g.total()));
            }
        }
        for (Analyzer.MethodStat m : analyzer.methodStats()) {
            if (ErrorCodes.side(m.topErrorCode()) == ErrorCodes.Side.CONFIG) {
                todos.add(String.format("⚪ %s 共 %d 次請求，主要失敗原因為「%s」→ 若使用單位詢問，請引導改用已開通的驗證方式",
                        m.method(), m.total(), ErrorCodes.zhDescription(m.topErrorCode())));
            }
        }
        if (todos.isEmpty()) {
            md.append("今日無異常事項。\n");
        } else {
            todos.forEach(t -> md.append("- ").append(t).append('\n'));
        }

        // ---- 信件草稿 ----
        List<Analyzer.CarrierIncident> unannounced = incidents.stream().filter(i -> !i.announced()).toList();
        List<Analyzer.CarrierIncident> announced = incidents.stream().filter(Analyzer.CarrierIncident::announced).toList();
        if (!unannounced.isEmpty() || !announced.isEmpty()) {
            md.append("\n## 信件草稿\n\n");
            md.append("> 以下為草稿，寄出前請確認內容。\n\n");
        }
        for (Analyzer.CarrierIncident i : unannounced) {
            md.append(String.format("### 詢問電信商：%s %s～%s%n%n", i.carrier(), i.start().format(HM), i.end().format(HM)));
            md.append(blockquote(carrierInquiry(i)));
            md.append("相關請求編號（內部查詢用，不附於信件）：").append(String.join("、", i.reqIds())).append("\n\n");
        }
        for (Analyzer.CarrierIncident i : announced) {
            md.append(String.format("### 回覆使用單位：%s 維修期間驗證失敗%n%n", i.carrier()));
            md.append(blockquote(replyFor(i.topErrorCode())));
        }

        // ---- 明細 ----
        md.append("\n## 明細\n\n### 電信商集中失敗事件\n\n");
        if (incidents.isEmpty()) {
            md.append("無\n");
        } else {
            md.append("| 電信商 | 時段 | 失敗筆數 | 主要原因 | 維修公告 |\n|---|---|---:|---|---|\n");
            for (Analyzer.CarrierIncident i : incidents) {
                md.append(String.format("| %s | %s～%s | %d | %s | %s |%n",
                        i.carrier(), i.start().format(HM), i.end().format(HM), i.failures(),
                        ErrorCodes.zhDescription(i.topErrorCode()),
                        i.maintenance().map(w -> "✅ " + w.description()).orElse("❌ 查無公告")));
            }
        }

        md.append("\n### 錯誤碼統計\n\n| 錯誤碼 | 說明 | 分類 | 筆數 | 占失敗比例 |\n|---|---|---|---:|---:|\n");
        for (Analyzer.ErrorCodeStat e : analyzer.errorCodeStats()) {
            md.append(String.format("| %s | %s | %s | %d | %.1f%% |%n",
                    e.code(), e.description(), e.side().label(), e.count(), e.shareOfFailures() * 100));
        }

        md.append("\n### 手機系統版本\n\n");
        appendGroupTable(md, "系統版本", analyzer.byOsVersion());
        md.append("\n### 手機型號\n\n");
        appendGroupTable(md, "型號", analyzer.byModel());

        md.append("\n### 驗證方式\n\n| 驗證方式 | 請求 | 失敗 | 失敗率 | 主要原因 |\n|---|---:|---:|---:|---|\n");
        for (Analyzer.MethodStat m : analyzer.methodStats()) {
            md.append(String.format("| %s | %d | %d | %.1f%% | %s |%n", m.method(), m.total(), m.failures(),
                    m.failureRate() * 100, m.failures() == 0 ? "-" : ErrorCodes.zhDescription(m.topErrorCode())));
        }
        md.append("\n> 手機型號與系統版本的失敗率不含電信商端與服務設定類錯誤；★ 表示失敗率達整體平均 2 倍以上且樣本至少 5 筆。\n");
        return md.toString();
    }

    // ================= 單一使用者的案件排查紀錄 =================

    public String userCase(Analyzer analyzer, String userId) {
        StringBuilder md = new StringBuilder();
        List<LogEntry> records = analyzer.findByUser(userId);
        md.append("# 案件排查紀錄：").append(userId).append("\n\n");
        md.append("- 查詢時間：").append(LocalDateTime.now().format(FULL)).append('\n');
        md.append("- 來信單位：（請填寫）\n");
        md.append("- 來信內容摘要：（請填寫）\n");
        if (records.isEmpty()) {
            md.append("\n查無此使用者的紀錄。請確認使用者 ID 是否正確，或發生時間是否在本次 Log 範圍內。\n");
            return md.toString();
        }

        md.append("\n## Log 紀錄\n\n| 時間 | 請求編號 | 驗證方式 | 電信商 | 型號 | 系統 | 結果 |\n|---|---|---|---|---|---|---|\n");
        for (LogEntry e : records) {
            md.append(String.format("| %s | %s | %s | %s | %s | OS %s | %s |%n",
                    e.time().format(FULL), e.reqId(), e.method(), e.carrier(), e.model(), e.os(),
                    e.success() ? "成功" : "失敗 " + e.errorCode()));
        }

        List<LogEntry> fails = records.stream().filter(LogEntry::failed).toList();
        md.append(String.format("%n共 %d 筆，失敗 %d 筆。%n", records.size(), fails.size()));
        if (fails.isEmpty()) {
            md.append("\n此使用者在本次 Log 範圍內沒有失敗紀錄。\n");
            return md.toString();
        }

        String top = Analyzer.mostCommonErrorCode(fails);
        md.append(String.format("%n## 研判%n%n主要錯誤：**%s %s**（%s）%n",
                top, ErrorCodes.zhDescription(top), ErrorCodes.side(top).label()));

        kb.find(top).ifPresentOrElse(a -> {
            md.append("\n可能原因：\n\n");
            a.causes().forEach(c -> md.append("- ").append(c).append('\n'));
            md.append("\n## 排查步驟\n\n");
            a.steps().forEach(st -> md.append("- [ ] ").append(st).append('\n'));
            md.append("\n## 回覆使用單位（草稿）\n\n");
            md.append(blockquote(a.reply()));
            md.append("> （回覆中不寫錯誤碼；來信截圖已出現錯誤碼時，再對應說明）\n");
            if (a.needsEscalation()) {
                md.append("\n## 仍無法排除時：詢問").append(a.escalateTo()).append("（草稿）\n\n");
                md.append(blockquote(vendorInquiry(fails)));
                md.append("> （確認為系統端問題時，再提供 Log 紀錄）\n");
            }
        }, () -> md.append("\n建議：").append(ErrorCodes.side(top).nextStep()).append("（知識庫查無此錯誤碼）\n"));

        md.append("\n## 處理結果\n\n- 廠商回覆：（請填寫）\n- 最終原因：（請填寫）\n- 結案日期：（請填寫）\n");
        return md.toString();
    }

    // ================= 信件內容 =================

    /**
     * 詢問電信商的信：電信商異常沒有公版可用，語氣保持中立，只陳述時段與現象，請對方確認。
     */
    private String carrierInquiry(Analyzer.CarrierIncident i) {
        return String.format(
                "您好，本服務於 %s %s～%s 期間，%s 的門號認證共有 %d 筆驗證失敗。"
                        + "本時段查無 %s 的維修公告，想麻煩確認這個時段系統是否異常，謝謝。",
                i.start().toLocalDate(), i.start().format(HM), i.end().format(HM), i.carrier(), i.failures(),
                i.carrier());
    }

    /**
     * 詢問驗證服務廠商的信：附上使用者個資、使用環境與驗證時間。
     * Log 紀錄要等確認是系統端出問題時才提供，所以信裡不附請求編號。
     */
    private String vendorInquiry(List<LogEntry> fails) {
        LogEntry first = fails.getFirst();
        LogEntry last = fails.getLast();
        return String.format(
                "您好，以下使用者以%s驗證失敗，已請使用單位協助確認網路環境及所選電信商，仍無法驗證成功，"
                        + "想麻煩協助確認失敗原因，謝謝。%n"
                        + ">%n"
                        + "> - 使用者資料：（姓名、身分證字號、手機號碼，請自內部系統補上，並依公司規定方式傳送）%n"
                        + "> - 驗證時間：%s～%s，共失敗 %d 次%n"
                        + "> - 使用環境：手機 %s（OS %s），所選電信商 %s",
                methodName(first.method()), first.time().format(FULL), last.time().format(HM), fails.size(),
                first.model(), first.os(), first.carrier());
    }

    private String replyFor(String errorCode) {
        return kb.find(errorCode).map(KnowledgeBase.Article::reply)
                .orElse("經查該時段為電信商維修期間，造成驗證失敗，目前已恢復，再麻煩協助轉知客戶重新驗證，謝謝。");
    }

    // ================= 小工具 =================

    private static String methodName(String method) {
        return switch (method) {
            case SampleLogGenerator.MOBILE_ID -> "門號認證";
            case SampleLogGenerator.CITIZEN_CERT -> "自然人憑證";
            case SampleLogGenerator.FIN_CERT -> "金融憑證";
            default -> method;
        };
    }

    private static String blockquote(String text) {
        return "> " + text + "\n\n";
    }

    private static void appendGroupTable(StringBuilder md, String label, List<Analyzer.GroupStat> groups) {
        md.append("| ").append(label).append(" | 請求 | 失敗 | 失敗率 |\n|---|---:|---:|---:|\n");
        for (Analyzer.GroupStat g : groups) {
            md.append(String.format("| %s%s | %d | %d | %.1f%% |%n",
                    g.suspicious() ? "★ " : "", g.key(), g.total(), g.failures(), g.failureRate() * 100));
        }
    }
}
