package io.github.molu00.loganalyzer.locator;

/**
 * 畫面上顯示的一行 log。
 *
 * @param number 行號；被摺疊的區塊為 0
 * @param text   內容
 * @param kind   標示方式
 */
public record ExcerptLine(int number, String text, LineKind kind) {
}
