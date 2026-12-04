package io.github.molu00.loganalyzer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 電信商維修公告的一個時段。 */
public record MaintenanceWindow(String carrier, LocalDateTime start, LocalDateTime end, String description) {

    /** 兩個時段是否有重疊。 */
    public boolean overlaps(String otherCarrier, LocalDateTime from, LocalDateTime to) {
        return carrier.equals(otherCarrier) && from.isBefore(end) && to.isAfter(start);
    }

    /** 讀取 CSV：carrier,start,end,description（第一行為標題）。 */
    public static List<MaintenanceWindow> load(Path file) throws IOException {
        List<MaintenanceWindow> windows = new ArrayList<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split(",", 4);
            if (parts.length < 3) {
                throw new IllegalArgumentException("維修公告第 " + (i + 1) + " 行格式錯誤：" + line);
            }
            windows.add(new MaintenanceWindow(
                    parts[0].strip(),
                    LocalDateTime.parse(parts[1].strip(), SampleLogGenerator.MINUTE_FORMAT),
                    LocalDateTime.parse(parts[2].strip(), SampleLogGenerator.MINUTE_FORMAT),
                    parts.length > 3 ? parts[3].strip() : ""));
        }
        return windows;
    }
}
