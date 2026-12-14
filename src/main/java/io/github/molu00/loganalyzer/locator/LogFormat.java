package io.github.molu00.loganalyzer.locator;

import java.util.List;

/**
 * 一種 log 格式的「錯誤辨識規則」。
 *
 * 每種格式（Java、Linux 系統 log……）各寫一個類別實作這個介面，
 * 只負責「從 log 的每一行找出錯誤」；合併計數、前後文、畫面都由共用的 {@link ErrorLocator} 處理。
 *
 * 要新增格式（例如 Python Traceback、C#／.NET）時：
 *   1. 新增一個類別實作這個介面
 *   2. 加到 {@link ErrorLocator#defaultFormats()} 清單
 *   3. （可選）在 sample-data/locator/ 放一份「格式代號-sample.log」範例
 * 網頁上的切換按鈕會自動出現，其他程式不用改。
 */
public interface LogFormat {

    /** 格式代號，用在網址與範例檔名，例如 "java"。 */
    String id();

    /** 按鈕上顯示的名稱。 */
    String label();

    /** 這個格式會找哪些錯誤，顯示在按鈕下方。 */
    String description();

    /** 是否需要「自己程式的套件名稱」來標出自己程式的那一行。 */
    default boolean usesOwnPackages() {
        return false;
    }

    /**
     * 找出 log 中的錯誤。
     *
     * @param lines   log 的每一行（第 1 行是 lines.get(0)）
     * @param options 使用者在畫面上設定的選項
     * @return 依出現順序排列的錯誤，每一筆可以跨多行（例如 stack trace）
     */
    List<Finding> scan(List<String> lines, ScanOptions options);
}
