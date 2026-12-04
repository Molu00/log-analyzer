package io.github.molu00.loganalyzer;

import java.time.LocalDateTime;

/**
 * 一筆驗證請求的 Log 紀錄。
 *
 * @param errorCode 成功時為 null
 * @param carrier   只有門號認證會經過電信商，其他驗證方式為 "-"
 */
public record LogEntry(
        LocalDateTime time,
        String level,
        String reqId,
        String user,
        String name,
        String phone,
        String method,
        String carrier,
        String model,
        String os,
        boolean success,
        String errorCode) {

    public boolean failed() {
        return !success;
    }

    /** 這筆失敗是否可能跟電信商有關（排除裝置不支援、服務未開通這類與電信商無關的原因）。 */
    public boolean carrierRelatedFailure() {
        if (success || "-".equals(carrier)) {
            return false;
        }
        ErrorCodes.Side side = ErrorCodes.side(errorCode);
        return side != ErrorCodes.Side.DEVICE && side != ErrorCodes.Side.CONFIG;
    }
}
