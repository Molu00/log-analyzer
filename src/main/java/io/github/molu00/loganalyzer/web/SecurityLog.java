package io.github.molu00.loganalyzer.web;

/** 寫入安全事件紀錄前，整理來自請求的文字。 */
final class SecurityLog {

    private static final int MAX = 100;

    private SecurityLog() {
    }

    /** 去掉換行等控制字元（避免偽造出假的紀錄行），並限制長度。 */
    static String clean(String value) {
        if (value == null) {
            return "-";
        }
        // \R 代表任何換行（含 CRLF 與 Unicode 的行分隔字元）。CodeQL 只認得 "\\R"、"\\n" 這類固定寫法是在去除換行，
        // 寫成 "[\r\n]" 雖然效果相同卻會被誤判成沒清理，所以用 \R；之後再把其他控制字元也換掉
        String s = value.replaceAll("\\R", "?").replaceAll("\\p{Cntrl}", "?");
        return s.length() > MAX ? s.substring(0, MAX) + "…" : s;
    }
}
