package io.github.molu00.loganalyzer.web;

import io.github.molu00.loganalyzer.cases.CaseRecord;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** 新增案件表單的欄位。 */
public class CaseForm {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;
    private String errorCode = "";
    private String method = "MOBILE_ID";
    private String carrier = "";
    private String model = "";
    private String os = "";
    private String keywords = "";
    private String symptom = "";
    private String cause = "";
    private String handling = "";
    private String reply = "";
    private String escalatedTo = "-";
    private String status = "結案";

    CaseRecord toDraft() {
        return new CaseRecord(null, date, clean(errorCode), clean(method), clean(carrier), clean(model), clean(os),
                clean(keywords), clean(symptom), clean(cause), clean(handling), clean(reply), clean(escalatedTo),
                clean(status));
    }

    /** 空白欄位存成「-」，CSV 用 Excel 開啟時比較好看。 */
    private static String clean(String s) {
        return s == null || s.isBlank() ? "-" : s.strip();
    }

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
