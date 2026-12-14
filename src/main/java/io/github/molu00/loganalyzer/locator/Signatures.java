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

    /** 只看訊息的前面這幾個字就足以判斷是不是同一種錯誤，也避免超長訊息拖慢比對。 */
    static final int MAX_CHARS = 500;

    // 一律使用佔有型量詞（*+、++）且不重複群組，比對時間與長度成正比（避免 ReDoS）
    private static final Pattern QUOTED = Pattern.compile("\"[^\"]*+\"");
    private static final Pattern PATH = Pattern.compile("(?<![\\w:/])/[\\w.@/-]++");
    private static final Pattern UUID = Pattern.compile("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b");
    private static final Pattern IPV4 = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d++)?\\b");
    /** 0x 開頭，或 6 個字以上、同時有數字和 a-f 字母的十六進位字串（例如記憶體位址、雜湊值）。 */
    private static final Pattern HEX = Pattern.compile("\\b0x[0-9a-fA-F]++\\b|\\b[0-9a-fA-F]{6,}+\\b");
    /** 數字；接在英文字母後面的（例如 ssh2、ext4）是名稱的一部分，保留。 */
    private static final Pattern NUMBER = Pattern.compile("(?<![A-Za-z])\\d++");
    private static final Pattern SPACES = Pattern.compile("\\s++");

    private Signatures() {
    }

    static String normalize(String message) {
        String s = message.length() > MAX_CHARS ? message.substring(0, MAX_CHARS) : message;
        s = QUOTED.matcher(s).replaceAll("<str>");
        s = PATH.matcher(s).replaceAll("<path>");
        s = UUID.matcher(s).replaceAll("<id>");
        s = IPV4.matcher(s).replaceAll("<ip>");
        s = HEX.matcher(s).replaceAll(m -> isHexValue(m.group()) ? "<hex>" : m.group());
        s = NUMBER.matcher(s).replaceAll("<n>");
        return SPACES.matcher(s).replaceAll(" ").strip();
    }

    /** 純數字交給 NUMBER 處理；像 deadbeef 這種沒有數字的英文字不算。 */
    private static boolean isHexValue(String token) {
        return token.startsWith("0x") || (token.chars().anyMatch(Character::isDigit) && token.chars().anyMatch(Character::isLetter));
    }
}
