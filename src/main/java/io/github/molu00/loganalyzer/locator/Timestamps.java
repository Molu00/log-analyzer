package io.github.molu00.loganalyzer.locator;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 取出每行開頭的時間，照原本的寫法顯示，不換算時區。 */
final class Timestamps {

    /**
     * 支援常見寫法：
     *   2026-12-10 09:12:44.512、2026-12-10T09:12:44+08:00（應用程式、journalctl -o short-iso）
     *   Dec 10 09:12:44（syslog、journalctl 預設）
     */
    private static final Pattern LEADING = Pattern.compile(
            "^\\[?(\\d{4}[-/]\\d{2}[-/]\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d{1,9})?(?:Z|[+-]\\d{2}:?\\d{2})?"
                    + "|[A-Z][a-z]{2} [ \\d]\\d \\d{2}:\\d{2}:\\d{2})");

    private Timestamps() {
    }

    static String leading(String line) {
        Matcher m = LEADING.matcher(line);
        return m.find() ? m.group(1) : "";
    }
}
