package io.github.molu00.loganalyzer.locator;

/** 畫面上每一行 log 的標示方式。 */
public enum LineKind {
    /** 錯誤前後的一般內容。 */
    CONTEXT("ctx", ""),
    /** 錯誤區塊內、沒有特別標示的行。 */
    BODY("body", ""),
    /** stack trace 中不屬於自己程式的框架程式（Spring、JDK 等）。 */
    FRAME("frame", ""),
    /** 錯誤發生的那一行（ERROR 訊息、例外名稱、系統錯誤）。 */
    ERROR("err", "錯誤"),
    /** Caused by：引發上一個例外的原因。 */
    CAUSED_BY("cause", "Caused by"),
    /** 最後一個 Caused by，也就是最根本的原因。 */
    ROOT_CAUSE("root", "根本原因"),
    /** stack trace 中屬於自己程式的行。 */
    OWN_CODE("own", "自己的程式"),
    /** 最該先查的那一行：最接近根本原因的自己程式。 */
    OWN_KEY("own-key", "先從這裡查"),
    /** 畫面上被摺疊起來的框架程式。 */
    FOLD("fold", "");

    private final String css;
    private final String label;

    LineKind(String css, String label) {
        this.css = css;
        this.label = label;
    }

    public String css() {
        return css;
    }

    public String label() {
        return label;
    }
}
