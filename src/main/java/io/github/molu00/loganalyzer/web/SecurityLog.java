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
        // 先明確去掉換行（CodeQL 認得這種寫法），再把其他控制字元也換掉
        String s = value.replaceAll("[\r\n]", "?").replaceAll("\\p{Cntrl}", "?");
        return s.length() > MAX ? s.substring(0, MAX) + "…" : s;
    }
}
