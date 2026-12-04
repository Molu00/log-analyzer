package io.github.molu00.loganalyzer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 產生「簡訊驗證服務」的模擬 Log 與電信商維修公告。
 *
 * 所有資料皆為虛構：電信商以 TEL-A／TEL-B／TEL-C 表示，手機型號與錯誤碼也都是自訂的。
 * 個資欄位（身分證、姓名、手機）一律遮罩後才寫入 Log；生日不寫入 Log（個資最小化原則）。
 *
 * 驗證方式：這個虛構服務只開通了「門號認證」與「自然人憑證」，沒有開通「金融憑證」。
 * 門號認證才需要經過電信商，所以電信商欄位只對門號認證有意義，其他方式記為「-」。
 * 資料中刻意埋入幾種異常情境，讓分析工具有東西可以抓：
 *   1. TEL-B 在公告的維修時段（14:00～14:30）集中失敗
 *   2. TEL-C 在 10:15～10:30 突然集中失敗，但「沒有」公告維修 → 需要主動聯繫電信商
 *   3. 舊版系統（OS 9）的手機特別容易失敗
 *   4. 某位使用者反覆失敗（可用來示範使用者查詢）
 *   5. 一般零星的使用者端錯誤（輸錯驗證碼、逾時等）
 *
 * 使用固定的亂數種子，每次產生的內容都一樣，方便測試與重現。
 */
public class SampleLogGenerator {

    static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static final DateTimeFormatter MINUTE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String[] CARRIERS = {"TEL-A", "TEL-B", "TEL-C"};
    private static final String[] MODELS = {"Nova-8", "Nova-9", "Pixelon-5", "Galaxa-S3", "Lumio-2"};
    private static final String[] MODERN_OS = {"12", "13", "14"};
    private static final String[] SURNAMES = {"王", "李", "陳", "林", "張", "黃", "吳", "劉", "蔡", "楊"};
    private static final String[] GIVEN = {"明", "華", "婷", "安", "宇", "君", "傑", "芳", "文", "瑜"};

    /** 驗證方式。MOBILE_ID＝門號認證、CITIZEN_CERT＝自然人憑證、FIN_CERT＝金融憑證（本服務未開通）。 */
    static final String MOBILE_ID = "MOBILE_ID";
    static final String CITIZEN_CERT = "CITIZEN_CERT";
    static final String FIN_CERT = "FIN_CERT";

    /** 反覆失敗的使用者，用來示範「使用者查詢」功能。 */
    static final String REPEAT_FAIL_USER = "F22****318";

    private final Random random = new Random(20261120L);
    private final LocalDate day = LocalDate.of(2026, 11, 20);
    private int requestSeq = 0;

    public static void main(String[] args) throws IOException {
        Path outDir = Path.of(args.length > 0 ? args[0] : "sample-data");
        new SampleLogGenerator().writeTo(outDir);
    }

    /** 產生 verify-service.log 與 carrier-maintenance.csv 到指定資料夾。 */
    public void writeTo(Path outDir) throws IOException {
        Files.createDirectories(outDir);
        List<String> lines = generateLogLines();
        Files.write(outDir.resolve("verify-service.log"), lines, StandardCharsets.UTF_8);
        Files.write(outDir.resolve("carrier-maintenance.csv"), maintenanceLines(), StandardCharsets.UTF_8);
        System.out.printf("已產生 %d 行 Log 到 %s%n", lines.size(), outDir.toAbsolutePath());
    }

    /** 電信商維修公告（只公告了 TEL-A 夜間升級與 TEL-B 下午維護；TEL-C 的異常沒有公告）。 */
    List<String> maintenanceLines() {
        return List.of(
                "carrier,start,end,description",
                "TEL-A,2026-11-20 02:00,2026-11-20 04:00,系統升級",
                "TEL-B,2026-11-20 14:00,2026-11-20 14:30,核心網路例行維護");
    }

    List<String> generateLogLines() {
        List<String> lines = new ArrayList<>();
        LocalDateTime t = day.atStartOfDay();
        LocalDateTime end = day.plusDays(1).atStartOfDay();

        while (t.isBefore(end)) {
            // 白天（08～22 點）平均每 3～4 分鐘一筆，夜間比較少
            int hour = t.getHour();
            boolean daytime = hour >= 8 && hour < 22;
            int gapSeconds = daytime ? 150 + random.nextInt(120) : 600 + random.nextInt(900);

            // 維修或異常時段，請求會變多（使用者驗證不過會一直重試）
            if (inWindow(t, "10:15", "10:30") || inWindow(t, "14:00", "14:30")) {
                gapSeconds = 20 + random.nextInt(40);
            }

            t = t.plusSeconds(gapSeconds);
            if (!t.isBefore(end)) {
                break;
            }
            lines.add(buildLine(t));
        }
        return lines;
    }

    private String buildLine(LocalDateTime t) {
        String reqId = String.format("REQ-%06d", ++requestSeq);
        String method = randomMethod();
        String carrier = CARRIERS[random.nextInt(CARRIERS.length)];
        String model = MODELS[random.nextInt(MODELS.length)];
        // 約 8% 的使用者還在用舊版系統
        String os = random.nextInt(100) < 8 ? "9" : MODERN_OS[random.nextInt(MODERN_OS.length)];
        String user = randomMaskedUser();
        String name = randomMaskedName();
        String phone = randomMaskedPhone();

        // 異常時段裡，受影響電信商的使用者驗證不過會一直重試，所以這家的門號認證請求會特別多
        if (inWindow(t, "14:00", "14:30") && random.nextInt(100) < 60) {
            method = MOBILE_ID;
            carrier = "TEL-B";
        } else if (inWindow(t, "10:15", "10:30") && random.nextInt(100) < 60) {
            method = MOBILE_ID;
            carrier = "TEL-C";
        }

        // 偶爾讓反覆失敗的使用者出現
        boolean repeatUser = t.getHour() >= 9 && t.getHour() < 12 && random.nextInt(100) < 12;
        if (repeatUser) {
            user = REPEAT_FAIL_USER;
            name = "陳*婷";
            phone = "0921***563";
            method = MOBILE_ID;
            carrier = "TEL-A";
            model = "Nova-8";
            os = "14";
        }

        // 只有門號認證會經過電信商
        if (!method.equals(MOBILE_ID)) {
            carrier = "-";
        }

        String errorCode = decideError(t, method, carrier, os, repeatUser);

        String base = String.format(
                "%s %-5s [verify-api] reqId=%s user=%s name=%s phone=%s method=%s carrier=%s model=%s os=%s",
                t.format(TIME_FORMAT), errorCode == null ? "INFO" : "ERROR",
                reqId, user, name, phone, method, carrier, model, os);
        if (errorCode == null) {
            return base + " result=SUCCESS";
        }
        return base + " result=FAIL errorCode=" + errorCode + " msg=\"" + ErrorCodes.describe(errorCode) + "\"";
    }

    /** 決定這筆請求成功或失敗；回傳 null 代表成功。 */
    private String decideError(LocalDateTime t, String method, String carrier, String os, boolean repeatUser) {
        // 情境 5：選了本服務未開通的驗證方式
        if (method.equals(FIN_CERT)) {
            return "E5001";
        }
        // 情境 1：TEL-B 公告維修期間，大多數請求逾時
        if (carrier.equals("TEL-B") && inWindow(t, "14:00", "14:30") && random.nextInt(100) < 85) {
            return "E2001";
        }
        // 情境 2：TEL-C 未公告的異常，閘道回應錯誤
        if (carrier.equals("TEL-C") && inWindow(t, "10:15", "10:30") && random.nextInt(100) < 85) {
            return "E2002";
        }
        // 情境 3：舊版系統不支援
        if (os.equals("9") && random.nextInt(100) < 75) {
            return "E3001";
        }
        // 情境 4：反覆失敗的使用者（門號與所選電信商資料不符）
        if (repeatUser) {
            return "E4001";
        }
        // 情境 6：一般零星的使用者端錯誤，約 6%
        int roll = random.nextInt(100);
        if (roll < 3) {
            return "E1001";
        }
        if (roll < 5) {
            return "E1002";
        }
        if (roll < 6) {
            return "E4001";
        }
        return null;
    }

    private boolean inWindow(LocalDateTime t, String from, String to) {
        LocalTime time = t.toLocalTime();
        return !time.isBefore(LocalTime.parse(from)) && time.isBefore(LocalTime.parse(to));
    }

    /** 門號認證最常用，自然人憑證次之，少數人會選到未開通的金融憑證。 */
    private String randomMethod() {
        int roll = random.nextInt(100);
        if (roll < 75) {
            return MOBILE_ID;
        }
        if (roll < 93) {
            return CITIZEN_CERT;
        }
        return FIN_CERT;
    }

    private String randomMaskedName() {
        return SURNAMES[random.nextInt(SURNAMES.length)] + "*" + GIVEN[random.nextInt(GIVEN.length)];
    }

    private String randomMaskedPhone() {
        return String.format("09%02d***%03d", random.nextInt(100), random.nextInt(1000));
    }

    private String randomMaskedUser() {
        char letter = (char) ('A' + random.nextInt(26));
        return String.format("%c%d%d****%03d", letter, 1 + random.nextInt(2), random.nextInt(10), random.nextInt(1000));
    }
}
