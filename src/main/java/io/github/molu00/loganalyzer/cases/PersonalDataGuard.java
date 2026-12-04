package io.github.molu00.loganalyzer.cases;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 個資防呆：存檔前檢查案件內容有沒有不小心貼上個資。
 *
 * 使用單位來信常附上客戶個資，整理案件時很容易順手複製貼上，
 * 所以在存檔前擋下來，提醒改用遮罩或刪除。
 *
 * 生日不做自動檢查：案件描述裡常會寫到發生日期，格式跟生日一樣，自動擋會誤判。
 * 改在輸入畫面上提醒「不要填寫生日」。
 */
public final class PersonalDataGuard {

    /** 完整的身分證字號：1 個英文字母 + 9 個數字（遮罩過的 A12****789 不會被擋）。 */
    private static final Pattern NATIONAL_ID = Pattern.compile("(?<![A-Za-z0-9])[A-Za-z][12]\\d{8}(?!\\d)");
    /** 完整的手機號碼：09 開頭共 10 碼，允許中間有 - 或空白。 */
    private static final Pattern MOBILE = Pattern.compile("(?<!\\d)09\\d{2}[-\\s]?\\d{3}[-\\s]?\\d{3}(?!\\d)");

    private PersonalDataGuard() {
    }

    /** 回傳發現的個資類型；沒有發現時回傳空清單。 */
    public static List<String> findPersonalData(String... texts) {
        List<String> found = new ArrayList<>();
        String all = String.join(" ", texts);
        if (NATIONAL_ID.matcher(all).find()) {
            found.add("身分證字號");
        }
        if (MOBILE.matcher(all).find()) {
            found.add("手機號碼");
        }
        return found;
    }
}
