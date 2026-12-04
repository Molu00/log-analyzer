package io.github.molu00.loganalyzer.cases;

/**
 * 編輯期間案件已經被改過（例如開了兩個分頁，或從瀏覽器「上一頁」送出舊的表單）。
 * 這時拒絕存檔，避免舊資料蓋掉新資料。
 */
public class StaleCaseException extends RuntimeException {
    public StaleCaseException(String id) {
        super("案件 " + id + " 在你編輯期間已經被更新過");
    }
}
