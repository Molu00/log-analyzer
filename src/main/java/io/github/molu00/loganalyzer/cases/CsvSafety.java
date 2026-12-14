package io.github.molu00.loganalyzer.cases;

/**
 * 防止 CSV 公式注入（CSV Injection）。
 *
 * 案件檔會用 Excel 開啟。如果某個欄位以 = + - @ 開頭，Excel 會把它當成公式執行，
 * 例如 =HYPERLINK(...) 可以做出惡意連結。來信內容常是直接貼上的，所以寫入檔案前，
 * 在這類內容前面加上單引號，Excel 就會當成一般文字；讀回程式時再把單引號拿掉。
 */
final class CsvSafety {

    private CsvSafety() {
    }

    static String escape(String value) {
        return needsQuote(value) ? "'" + value : value;
    }

    static String unescape(String value) {
        return value != null && value.startsWith("'") ? value.substring(1) : value;
    }

    private static boolean needsQuote(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        char first = value.charAt(0);
        // 單引號開頭也要加：確保讀回時拿掉的一定是我們加上的那一個
        return first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r' || first == '\''
                || (first == '-' && value.length() > 1);
    }
}
