package io.github.molu00.loganalyzer;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.molu00.loganalyzer.locator.ErrorLocator;
import io.github.molu00.loganalyzer.locator.LocatorResult;
import io.github.molu00.loganalyzer.locator.LocatorTextReport;
import io.github.molu00.loganalyzer.locator.LogText;
import io.github.molu00.loganalyzer.locator.ScanOptions;

/**
 * 程式進入點。
 *
 * 用法：
 *   java -jar log-analyzer.jar generate [輸出資料夾]
 *   java -jar log-analyzer.jar analyze &lt;Log 檔&gt; [--maintenance 維修公告.csv] [--window 分鐘] [--min 筆數] [--kb 知識庫.csv] [--out 報告.md]
 *   java -jar log-analyzer.jar user &lt;Log 檔&gt; &lt;使用者 ID&gt; [--kb 知識庫.csv] [--out 紀錄.md]
 *   java -jar log-analyzer.jar locate &lt;Log 檔&gt; [--format java|linux] [--package 套件] [--context 行數]
 */
public class Main {

    public static void main(String[] args) throws Exception {
        // 確保中文在各種終端機環境都能正常顯示
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        if (args.length == 0) {
            printUsage();
            return;
        }
        switch (args[0]) {
            case "generate" -> {
                Path outDir = Path.of(args.length > 1 ? args[1] : "sample-data");
                int lines = new SampleLogGenerator().writeTo(outDir);
                System.out.printf("已產生 %d 行 Log 到 %s%n", lines, outDir.toAbsolutePath());
            }
            case "web" -> org.springframework.boot.SpringApplication.run(
                    io.github.molu00.loganalyzer.web.WebApp.class, java.util.Arrays.copyOfRange(args, 1, args.length));
            case "analyze" -> analyze(args);
            case "user" -> user(args);
            case "locate" -> locate(args);
            default -> printUsage();
        }
    }

    private static void analyze(String[] args) throws Exception {
        if (args.length < 2) {
            printUsage();
            return;
        }
        Path logFile = Path.of(args[1]);
        Map<String, String> opts = options(args, 2);
        List<MaintenanceWindow> maintenance = opts.containsKey("--maintenance")
                ? MaintenanceWindow.load(Path.of(opts.get("--maintenance")))
                : List.of();
        Analyzer.ClusterRule rule = new Analyzer.ClusterRule(
                Duration.ofMinutes(Long.parseLong(opts.getOrDefault("--window",
                        String.valueOf(Analyzer.ClusterRule.DEFAULT.window().toMinutes())))),
                Integer.parseInt(opts.getOrDefault("--min",
                        String.valueOf(Analyzer.ClusterRule.DEFAULT.minFailures()))));

        LogParser.Result parsed = new LogParser().parse(logFile);
        Analyzer analyzer = new Analyzer(parsed.entries());
        if (opts.containsKey("--out")) {
            String md = new MarkdownReport(loadKnowledgeBase(logFile, opts)).daily(analyzer, parsed, maintenance, rule);
            write(Path.of(opts.get("--out")), md);
        } else {
            new TextReport(System.out).printFull(analyzer, parsed, maintenance, rule);
        }
    }

    private static void user(String[] args) throws Exception {
        if (args.length < 3) {
            printUsage();
            return;
        }
        Path logFile = Path.of(args[1]);
        Map<String, String> opts = options(args, 3);
        KnowledgeBase kb = loadKnowledgeBase(logFile, opts);
        LogParser.Result parsed = new LogParser().parse(logFile);
        Analyzer analyzer = new Analyzer(parsed.entries());
        if (opts.containsKey("--out")) {
            write(Path.of(opts.get("--out")), new MarkdownReport(kb).userCase(analyzer, args[2]));
        } else {
            new TextReport(System.out).printUser(analyzer, args[2], kb);
        }
    }

    /** Log 錯誤定位：找出錯誤、合併相同錯誤，並印出前後文。 */
    private static void locate(String[] args) throws Exception {
        if (args.length < 2) {
            printUsage();
            return;
        }
        Map<String, String> opts = options(args, 2);
        String text = LogText.decode(Files.readAllBytes(Path.of(args[1])));
        LocatorResult result = ErrorLocator.withDefaultFormats().locate(text,
                opts.getOrDefault("--format", "java"),
                ScanOptions.ofPackages(opts.getOrDefault("--package", "")),
                Integer.parseInt(opts.getOrDefault("--context", "3")));
        new LocatorTextReport(System.out).print(result);
    }

    /** 讀取「--名稱 值」形式的選項。 */
    private static Map<String, String> options(String[] args, int from) {
        Map<String, String> opts = new HashMap<>();
        for (int i = from; i < args.length; i += 2) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("參數格式錯誤：" + args[i]);
            }
            opts.put(args[i], args[i + 1]);
        }
        return opts;
    }

    /** 沒指定知識庫時，自動找 Log 同一個資料夾裡的 knowledge-base.csv。 */
    private static KnowledgeBase loadKnowledgeBase(Path logFile, Map<String, String> opts) throws Exception {
        Path kbFile = opts.containsKey("--kb")
                ? Path.of(opts.get("--kb"))
                : logFile.toAbsolutePath().resolveSibling("knowledge-base.csv");
        return Files.exists(kbFile) ? KnowledgeBase.load(kbFile) : KnowledgeBase.empty();
    }

    private static void write(Path out, String content) throws Exception {
        if (out.toAbsolutePath().getParent() != null) {
            Files.createDirectories(out.toAbsolutePath().getParent());
        }
        Files.writeString(out, content, StandardCharsets.UTF_8);
        System.out.println("報告已輸出：" + out.toAbsolutePath());
    }

    private static void printUsage() {
        System.out.println("""
                用法：
                  web                                       開啟歷史案件查詢網頁（http://localhost:8080）
                  generate [輸出資料夾]                     產生模擬 Log 與維修公告
                  analyze <Log 檔> [選項]                   產生異常分析報告
                      --maintenance <維修公告.csv>          比對電信商維修時段
                      --window <分鐘>                       集中失敗的時間窗（預設 5）
                      --min <筆數>                          集中失敗的最低筆數（預設 3）
                      --kb <知識庫.csv>                     指定知識庫（預設為 Log 同資料夾的 knowledge-base.csv）
                      --out <報告.md>                       輸出成 Markdown 報告（可貼到 Wiki）
                  user <Log 檔> <使用者 ID> [選項]          查詢單一使用者，附上知識庫的排查建議
                      --kb <知識庫.csv>                     指定知識庫
                      --out <紀錄.md>                       輸出成 Markdown 案件排查紀錄
                  locate <Log 檔> [選項]                    Log 錯誤定位：找出錯誤、合併計數、顯示前後文
                      --format <java|linux>                 log 格式（預設 java）
                      --package <套件>                      自己程式的套件，例如 com.example（標出自己程式的那一行）
                      --context <行數>                      錯誤前後顯示幾行（預設 3，最多 10）
                """);
    }
}
