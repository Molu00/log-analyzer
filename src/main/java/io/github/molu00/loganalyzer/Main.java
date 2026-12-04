package io.github.molu00.loganalyzer;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * 程式進入點。
 *
 * 用法：
 *   java -jar log-analyzer.jar generate [輸出資料夾]
 *   java -jar log-analyzer.jar analyze &lt;Log 檔&gt; [--maintenance 維修公告.csv] [--window 分鐘] [--min 筆數]
 *   java -jar log-analyzer.jar user &lt;Log 檔&gt; &lt;使用者 ID&gt; [--kb 知識庫.csv]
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
            case "generate" -> new SampleLogGenerator().writeTo(Path.of(args.length > 1 ? args[1] : "sample-data"));
            case "analyze" -> analyze(args);
            case "user" -> user(args);
            default -> printUsage();
        }
    }

    private static void analyze(String[] args) throws Exception {
        if (args.length < 2) {
            printUsage();
            return;
        }
        Path logFile = Path.of(args[1]);
        List<MaintenanceWindow> maintenance = List.of();
        Duration window = Analyzer.ClusterRule.DEFAULT.window();
        int min = Analyzer.ClusterRule.DEFAULT.minFailures();
        for (int i = 2; i + 1 < args.length; i += 2) {
            switch (args[i]) {
                case "--maintenance" -> maintenance = MaintenanceWindow.load(Path.of(args[i + 1]));
                case "--window" -> window = Duration.ofMinutes(Long.parseLong(args[i + 1]));
                case "--min" -> min = Integer.parseInt(args[i + 1]);
                default -> throw new IllegalArgumentException("不認得的參數：" + args[i]);
            }
        }
        LogParser.Result parsed = new LogParser().parse(logFile);
        new TextReport(System.out).printFull(new Analyzer(parsed.entries()), parsed, maintenance,
                new Analyzer.ClusterRule(window, min));
    }

    private static void user(String[] args) throws Exception {
        if (args.length < 3) {
            printUsage();
            return;
        }
        Path logFile = Path.of(args[1]);
        // 沒指定知識庫時，自動找 Log 同一個資料夾裡的 knowledge-base.csv
        Path kbFile = args.length > 4 && args[3].equals("--kb")
                ? Path.of(args[4])
                : logFile.toAbsolutePath().resolveSibling("knowledge-base.csv");
        KnowledgeBase kb = Files.exists(kbFile) ? KnowledgeBase.load(kbFile) : KnowledgeBase.empty();
        LogParser.Result parsed = new LogParser().parse(logFile);
        new TextReport(System.out).printUser(new Analyzer(parsed.entries()), args[2], kb);
    }

    private static void printUsage() {
        System.out.println("""
                用法：
                  generate [輸出資料夾]                     產生模擬 Log 與維修公告
                  analyze <Log 檔> [選項]                   產生異常分析報告
                      --maintenance <維修公告.csv>          比對電信商維修時段
                      --window <分鐘>                       集中失敗的時間窗（預設 5）
                      --min <筆數>                          集中失敗的最低筆數（預設 3）
                  user <Log 檔> <使用者 ID> [--kb 知識庫.csv]  查詢單一使用者的所有紀錄，並附上知識庫的排查建議
                """);
    }
}
