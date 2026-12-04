package io.github.molu00.loganalyzer.cases;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/**
 * 一筆歷史案件紀錄。
 *
 * 只記錄排查需要的資訊（症狀、原因、處理方式、回覆內容），不記錄任何個資。
 *
 * 驗證裝置、手機型號、系統版本、電信商只有「門號認證」才有意義；
 * 憑證類驗證（自然人憑證、金融憑證）這些欄位一律為「-」。
 *
 * @param device      驗證裝置：手機、平板、電腦
 * @param keywords    搜尋用的關鍵字，多個時用頓號「、」分隔，例如「Wi-Fi、平板」
 * @param escalatedTo 有轉介時填對象（電信商、驗證服務廠商），沒有則為「-」
 * @param version     每次修改加 1，用來偵測「編輯期間資料已被改過」的情況
 */
public record CaseRecord(
        String id,
        LocalDate date,
        String errorCode,
        String method,
        String carrier,
        String device,
        String model,
        String os,
        String keywords,
        String symptom,
        String cause,
        String handling,
        String reply,
        String escalatedTo,
        String status,
        int version) {

    public List<String> keywordList() {
        return Arrays.stream(keywords.split("[、,，]")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** 結案以外的狀態（處理中、等待廠商回覆）都算未結案。 */
    public boolean open() {
        return !CLOSED.equals(status);
    }

    public static final String CLOSED = "結案";

    /** 只有門號認證需要記錄電信商與裝置資訊（用電腦網頁驗證也是走門號認證，同樣會用到手機）。 */
    public static boolean usesDevice(String method) {
        return "MOBILE_ID".equals(method);
    }

    /** 複製一份並改掉狀態與版本，其他欄位不變。 */
    public CaseRecord withStatus(String newStatus, int newVersion) {
        return new CaseRecord(id, date, errorCode, method, carrier, device, model, os, keywords, symptom, cause,
                handling, reply, escalatedTo, newStatus, newVersion);
    }

    public boolean escalated() {
        return escalatedTo != null && !escalatedTo.isBlank() && !escalatedTo.equals("-");
    }
}
