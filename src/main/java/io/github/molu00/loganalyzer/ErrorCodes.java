package io.github.molu00.loganalyzer;

import java.util.List;
import java.util.Map;

/**
 * 錯誤碼對照表（虛構）。
 *
 * 錯誤碼依「問題出在哪一端」分類，方便維運人員判斷下一步要找誰：
 *   E1xxx 使用者端、E2xxx 電信商端、E3xxx 裝置端、E4xxx 資料端、E5xxx 服務設定
 */
public final class ErrorCodes {

    public enum Side {
        USER("使用者端", "引導使用者重新操作"),
        CARRIER("電信商端", "確認電信商是否維修，必要時聯繫電信商"),
        DEVICE("裝置端", "建議使用者更新手機系統"),
        DATA("資料端", "請使用者確認門號所屬電信商"),
        CONFIG("服務設定", "告知使用者改用已開通的驗證方式"),
        UNKNOWN("未分類", "查看詳細 Log 進一步確認");

        private final String label;
        private final String nextStep;

        Side(String label, String nextStep) {
            this.label = label;
            this.nextStep = nextStep;
        }

        public String label() {
            return label;
        }

        /** 遇到這類錯誤時，維運人員建議的下一步。 */
        public String nextStep() {
            return nextStep;
        }
    }

    private record Info(String message, String zhDescription, Side side) {
    }

    private static final Map<String, Info> CODES = Map.of(
            "E1001", new Info("Invalid OTP", "驗證碼輸入錯誤", Side.USER),
            "E1002", new Info("OTP expired", "驗證碼逾時", Side.USER),
            "E2001", new Info("Carrier gateway timeout", "電信商閘道逾時", Side.CARRIER),
            "E2002", new Info("Carrier gateway error", "電信商回應異常", Side.CARRIER),
            "E3001", new Info("Device not supported", "裝置系統版本不支援", Side.DEVICE),
            "E4001", new Info("Subscriber data mismatch", "門號與所選電信商資料不符", Side.DATA),
            "E5001", new Info("Verification method not enabled", "驗證方式未開通", Side.CONFIG));

    private ErrorCodes() {
    }

    /** 所有錯誤碼，依代碼排序。 */
    public static List<String> allCodes() {
        return CODES.keySet().stream().sorted().toList();
    }

    /** Log 裡記錄的英文訊息。 */
    public static String describe(String code) {
        Info info = CODES.get(code);
        return info == null ? "Unknown error" : info.message();
    }

    /** 報告裡顯示的中文說明。 */
    public static String zhDescription(String code) {
        Info info = CODES.get(code);
        return info == null ? "未知錯誤" : info.zhDescription();
    }

    public static Side side(String code) {
        Info info = CODES.get(code);
        return info == null ? Side.UNKNOWN : info.side();
    }
}
