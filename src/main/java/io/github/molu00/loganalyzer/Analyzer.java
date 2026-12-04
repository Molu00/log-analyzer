package io.github.molu00.loganalyzer;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 分析邏輯。每個方法對應需求規格裡的一個功能，只負責「算」，不負責「印」。
 * 把計算和輸出分開，之後要改報告格式（文字、Markdown、HTML）都不用動到這裡，也比較好寫測試。
 */
public class Analyzer {

    /** 同時段集中失敗的判斷門檻（可調整）。 */
    public record ClusterRule(Duration window, int minFailures) {
        public static final ClusterRule DEFAULT = new ClusterRule(Duration.ofMinutes(5), 3);
    }

    // ---- 分析結果的資料結構 ----

    public record Summary(int total, int failures, LocalDateTime from, LocalDateTime to) {
        public double failureRate() {
            return total == 0 ? 0 : (double) failures / total;
        }
    }

    public record ErrorCodeStat(String code, String description, ErrorCodes.Side side, int count, double shareOfFailures) {
    }

    public record GroupStat(String key, int total, int failures, boolean suspicious) {
        public double failureRate() {
            return total == 0 ? 0 : (double) failures / total;
        }
    }

    public record CarrierIncident(String carrier, LocalDateTime start, LocalDateTime end, int failures,
                                  String topErrorCode, Optional<MaintenanceWindow> maintenance,
                                  List<String> reqIds) {
        public boolean announced() {
            return maintenance.isPresent();
        }
    }

    public record MethodStat(String method, int total, int failures, String topErrorCode) {
        public double failureRate() {
            return total == 0 ? 0 : (double) failures / total;
        }
    }

    private final List<LogEntry> entries;

    public Analyzer(List<LogEntry> entries) {
        this.entries = entries.stream().sorted(Comparator.comparing(LogEntry::time)).toList();
    }

    public Summary summary() {
        int failures = (int) entries.stream().filter(LogEntry::failed).count();
        LocalDateTime from = entries.isEmpty() ? null : entries.getFirst().time();
        LocalDateTime to = entries.isEmpty() ? null : entries.getLast().time();
        return new Summary(entries.size(), failures, from, to);
    }

    // ---- 功能 1：錯誤碼統計 ----

    public List<ErrorCodeStat> errorCodeStats() {
        List<LogEntry> failures = entries.stream().filter(LogEntry::failed).toList();
        Map<String, Long> counts = failures.stream()
                .collect(Collectors.groupingBy(LogEntry::errorCode, TreeMap::new, Collectors.counting()));
        return counts.entrySet().stream()
                .map(e -> new ErrorCodeStat(e.getKey(), ErrorCodes.zhDescription(e.getKey()),
                        ErrorCodes.side(e.getKey()), e.getValue().intValue(),
                        (double) e.getValue() / failures.size()))
                .sorted(Comparator.comparingInt(ErrorCodeStat::count).reversed())
                .toList();
    }

    // ---- 功能 2：使用者查詢 ----

    public List<LogEntry> findByUser(String userId) {
        return entries.stream().filter(e -> e.user().equalsIgnoreCase(userId)).toList();
    }

    // ---- 功能 3：手機型號／系統版本分析 ----

    /**
     * 依手機型號統計失敗率。
     * 只計算「可能跟裝置有關」的失敗：排除電信商端（避免電信商出事時誤判成某個型號有問題）和服務設定類錯誤。
     * 失敗率達整體平均 2 倍以上、且樣本數至少 5 筆，就標記為可疑。
     */
    public List<GroupStat> byModel() {
        return deviceGroupStats(LogEntry::model);
    }

    public List<GroupStat> byOsVersion() {
        return deviceGroupStats(e -> "OS " + e.os());
    }

    private List<GroupStat> deviceGroupStats(Function<LogEntry, String> keyOf) {
        Predicate<LogEntry> deviceRelatedFailure = e -> e.failed()
                && ErrorCodes.side(e.errorCode()) != ErrorCodes.Side.CARRIER
                && ErrorCodes.side(e.errorCode()) != ErrorCodes.Side.CONFIG;

        double baseline = entries.isEmpty() ? 0
                : (double) entries.stream().filter(deviceRelatedFailure).count() / entries.size();

        Map<String, List<LogEntry>> groups = entries.stream()
                .collect(Collectors.groupingBy(keyOf, TreeMap::new, Collectors.toList()));
        List<GroupStat> stats = new ArrayList<>();
        groups.forEach((key, list) -> {
            int failures = (int) list.stream().filter(deviceRelatedFailure).count();
            double rate = (double) failures / list.size();
            boolean suspicious = list.size() >= 5 && baseline > 0 && rate >= baseline * 2;
            stats.add(new GroupStat(key, list.size(), failures, suspicious));
        });
        stats.sort(Comparator.comparingDouble(GroupStat::failureRate).reversed());
        return stats;
    }

    // ---- 功能 4＋6：同時段集中失敗偵測，並比對維修公告 ----

    /**
     * 找出「同一電信商在短時間內多筆失敗」的事件。
     *
     * 做法：
     *   1. 每家電信商分開看，只取可能跟電信商有關的失敗。
     *   2. 用滑動時間窗：任一筆失敗往後 5 分鐘內（含自己）達 3 筆，這幾筆就標記為「集中失敗」。
     *   3. 標記的失敗如果彼此間隔不超過 5 分鐘，就合併成同一個事件。
     *   4. 每個事件再去比對維修公告，看是不是落在公告的維修時段內。
     */
    public List<CarrierIncident> carrierIncidents(ClusterRule rule, List<MaintenanceWindow> maintenance) {
        Map<String, List<LogEntry>> byCarrier = entries.stream()
                .filter(LogEntry::carrierRelatedFailure)
                .collect(Collectors.groupingBy(LogEntry::carrier, TreeMap::new, Collectors.toList()));

        List<CarrierIncident> incidents = new ArrayList<>();
        byCarrier.forEach((carrier, fails) -> {
            boolean[] inCluster = new boolean[fails.size()];
            int j = 0;
            for (int i = 0; i < fails.size(); i++) {
                LocalDateTime windowEnd = fails.get(i).time().plus(rule.window());
                if (j < i) {
                    j = i;
                }
                while (j + 1 < fails.size() && !fails.get(j + 1).time().isAfter(windowEnd)) {
                    j++;
                }
                if (j - i + 1 >= rule.minFailures()) {
                    for (int k = i; k <= j; k++) {
                        inCluster[k] = true;
                    }
                }
            }

            List<LogEntry> current = new ArrayList<>();
            for (int i = 0; i < fails.size(); i++) {
                if (!inCluster[i]) {
                    continue;
                }
                LogEntry e = fails.get(i);
                if (!current.isEmpty()
                        && Duration.between(current.getLast().time(), e.time()).compareTo(rule.window()) > 0) {
                    incidents.add(toIncident(carrier, current, maintenance));
                    current = new ArrayList<>();
                }
                current.add(e);
            }
            if (!current.isEmpty()) {
                incidents.add(toIncident(carrier, current, maintenance));
            }
        });
        incidents.sort(Comparator.comparing(CarrierIncident::start));
        return incidents;
    }

    private CarrierIncident toIncident(String carrier, List<LogEntry> fails, List<MaintenanceWindow> maintenance) {
        LocalDateTime start = fails.getFirst().time();
        LocalDateTime end = fails.getLast().time();
        Optional<MaintenanceWindow> match = maintenance.stream()
                .filter(w -> w.overlaps(carrier, start, end.plusSeconds(1)))
                .findFirst();
        return new CarrierIncident(carrier, start, end, fails.size(), mostCommonErrorCode(fails), match,
                fails.stream().map(LogEntry::reqId).toList());
    }

    // ---- 功能 5：驗證方式分析 ----

    public List<MethodStat> methodStats() {
        Map<String, List<LogEntry>> groups = entries.stream()
                .collect(Collectors.groupingBy(LogEntry::method, LinkedHashMap::new, Collectors.toList()));
        return groups.entrySet().stream()
                .map(e -> {
                    List<LogEntry> fails = e.getValue().stream().filter(LogEntry::failed).toList();
                    return new MethodStat(e.getKey(), e.getValue().size(), fails.size(), mostCommonErrorCode(fails));
                })
                .sorted(Comparator.comparingInt(MethodStat::total).reversed())
                .toList();
    }

    static String mostCommonErrorCode(List<LogEntry> fails) {
        return fails.stream()
                .filter(LogEntry::failed)
                .collect(Collectors.groupingBy(LogEntry::errorCode, TreeMap::new, Collectors.counting()))
                .entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("-");
    }
}
