package io.github.molu00.loganalyzer;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * 程式進入點。
 *
 * 用法：
 *   java -jar log-analyzer.jar generate [輸出資料夾]   產生模擬 Log 與維修公告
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
            default -> printUsage();
        }
    }

    private static void printUsage() {
        System.out.println("""
                用法：
                  java -jar log-analyzer.jar generate [輸出資料夾]   產生模擬 Log 與維修公告
                """);
    }
}
