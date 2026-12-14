package io.github.molu00.loganalyzer.locator;

import java.util.regex.Pattern;

/**
 * 把錯誤訊息裡「每次都不一樣」的部分換掉，用來判斷是不是同一種錯誤。
 *
 * 例如這兩行：
 *   Failed password for root from 192.0.2.45 port 52144 ssh2
 *   Failed password for root from 192.0.2.46 port 40022 ssh2
 * 都會變成：
 *   Failed password for root from <ip> port <n> ssh2
 * 所以會被合併計數。檔案路徑、引號內的字串（例如網址、請求內容）也視為每次不同的部分。
 */
final class Signatures {

    private static final Pattern QUOTED = Pattern.compile("\"[^\"]*\"");
    private static final Pattern PATH = Pattern.compile("(?<![\\w:/])/[\\w.@-]+(?:/[\\w.@-]*)*");
    private static final Pattern UUID = Pattern.compile("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b");
    private static final Pattern IPV4 = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?\\b");
    private static final Pattern HEX = Pattern.compile("\\b(?:0x[0-9a-fA-F]+|[0-9a-fA-F]*\\d[0-9a-fA-F]*[a-fA-F][0-9a-fA-F]*|[0-9a-fA-F]*[a-fA-F][0-9a-fA-F]*\\d[0-9a-fA-F]*)\\b");
    /** 數字；接在英文字母後面的（例如 ssh2、ext4）是名稱的一部分，保留。 */
    private static final Pattern NUMBER = Pattern.compile("(?<![A-Za-z])\\d+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Signatures() {
    }

    static String normalize(String message) {
        String s = QUOTED.matcher(message).replaceAll("<str>");
        s = PATH.matcher(s).replaceAll("<path>");
        s = UUID.matcher(s).replaceAll("<id>");
        s = IPV4.matcher(s).replaceAll("<ip>");
        s = HEX.matcher(s).replaceAll(m -> m.group().length() >= 6 ? "<hex>" : m.group());
        s = NUMBER.matcher(s).replaceAll("<n>");
        return SPACES.matcher(s).replaceAll(" ").strip();
    }
}
