package io.github.molu00.loganalyzer.web;

import io.github.molu00.loganalyzer.cases.CaseRecord;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** 新增／編輯案件表單的欄位。 */
public class CaseForm {

    private String id;
    private int version;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;
    private String errorCode = "";
    private String method = "MOBILE_ID";
    private String carrier = "";
    private String device = "手機";
    private String model = "";
    private String os = "";
    private String keywords = "";
    private String symptom = "";
    private String cause = "";
    private String handling = "";
    private String reply = "";
    private String escalatedTo = "-";
    private String status = "結案";

    /**
     * 轉成案件紀錄。憑證類驗證不需要電信商與裝置資訊，一律存成「-」。
     * 門號認證就算是在電腦網頁操作，驗證時仍會用到手機，所以手機型號照樣記錄。
     */
    CaseRecord toRecord() {
        boolean mobile = CaseRecord.usesDevice(method);
        return new CaseRecord(id, date, clean(errorCode), clean(method),
                mobile ? clean(carrier) : "-",
                mobile ? clean(device) : "-",
                mobile ? clean(model) : "-",
                mobile ? clean(os) : "-",
                clean(keywords), clean(symptom), clean(cause), clean(handling), clean(reply), clean(escalatedTo),
                clean(status), version);
    }

    /** 編輯時，把既有案件帶進表單；「-」顯示成空白。 */
    static CaseForm from(CaseRecord c) {
        CaseForm f = new CaseForm();
        f.id = c.id();
        f.version = c.version();
        f.date = c.date();
        f.errorCode = blank(c.errorCode());
        f.method = c.method();
        f.carrier = blank(c.carrier());
        f.device = c.device().equals("-") ? "手機" : c.device();
        f.model = blank(c.model());
        f.os = blank(c.os());
        f.keywords = blank(c.keywords());
        f.symptom = blank(c.symptom());
        f.cause = blank(c.cause());
        f.handling = blank(c.handling());
        f.reply = blank(c.reply());
        f.escalatedTo = c.escalatedTo();
        f.status = c.status();
        return f;
    }

    private static String blank(String s) {
        return "-".equals(s) ? "" : s;
    }

    /** 空白欄位存成「-」，CSV 用 Excel 開啟時比較好看。 */
    private static String clean(String s) {
        return s == null || s.isBlank() ? "-" : s.strip();
    }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getDevice() { return device; }
    public void setDevice(String device) { this.device = device; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String errorCode) { this.errorCode = errorCode; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getCarrier() { return carrier; }
    public void setCarrier(String carrier) { this.carrier = carrier; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getOs() { return os; }
    public void setOs(String os) { this.os = os; }
    public String getKeywords() { return keywords; }
    public void setKeywords(String keywords) { this.keywords = keywords; }
    public String getSymptom() { return symptom; }
    public void setSymptom(String symptom) { this.symptom = symptom; }
    public String getCause() { return cause; }
    public void setCause(String cause) { this.cause = cause; }
    public String getHandling() { return handling; }
    public void setHandling(String handling) { this.handling = handling; }
    public String getReply() { return reply; }
    public void setReply(String reply) { this.reply = reply; }
    public String getEscalatedTo() { return escalatedTo; }
    public void setEscalatedTo(String escalatedTo) { this.escalatedTo = escalatedTo; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
