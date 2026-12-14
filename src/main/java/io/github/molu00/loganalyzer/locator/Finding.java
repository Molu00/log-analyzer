package io.github.molu00.loganalyzer.locator;

import java.util.List;
import java.util.Map;

/**
 * 在 log 中找到的「一次」錯誤。
 *
 * @param startLine  錯誤開始的行號（從 1 開始）
 * @param endLine    錯誤結束的行號；stack trace 會跨很多行
 * @param time       發生時間（照 log 上的寫法）；找不到時為空字串
 * @param timeApprox 時間是不是從前面的行推測來的（例如沒有時間的 stack trace）
 * @param type       錯誤類型，例如 NullPointerException、記憶體不足（OOM）
 * @param message    錯誤訊息
 * @param location   錯誤位置：Java 是自己程式的那一行，系統 log 是主機與程式名稱
 * @param causeChain 例外鏈，例如 [CannotGetJdbcConnectionException, SQLTransientConnectionException]
 * @param signature  用來判斷「是不是同一種錯誤」的特徵，會去掉數字、IP 等每次都不同的部分
 * @param marks      需要特別標示的行（行號 → 標示方式）
 */
public record Finding(int startLine, int endLine, String time, boolean timeApprox,
                      String type, String message, String location, List<String> causeChain,
                      String signature, Map<Integer, LineKind> marks) {

    public Finding {
        causeChain = List.copyOf(causeChain);
        marks = Map.copyOf(marks);
    }

    public LineKind markAt(int lineNumber) {
        return marks.get(lineNumber);
    }

    /** 畫面上顯示的時間，推測的時間前面加「約」。 */
    public String displayTime() {
        if (time.isEmpty()) {
            return "-";
        }
        return timeApprox ? "約 " + time : time;
    }
}
