package io.github.molu00.loganalyzer.cases;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

/**
 * 案件異動紀錄（稽核軌跡）。
 *
 * 每次新增、更新、結案、重新開啟都記一筆：時間、操作者、動作、狀態變化、說明。
 * 只會往後附加，程式不提供修改或刪除，方便事後追查「誰在什麼時候改了什麼」。
 */
public class CaseHistory {

    public record Entry(LocalDateTime time, String caseId, String action, String fromStatus, String toStatus,
                        String note, String user) {
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] HEADERS = {"time", "caseId", "action", "fromStatus", "toStatus", "note", "user"};

    private final Path file;
    private final String user;

    public CaseHistory(Path file, String user) {
        this.file = file;
        this.user = user;
    }

    /** 異動紀錄檔放在案件檔旁邊，例如 cases.csv → cases-history.csv。 */
    public static Path besides(Path casesFile) {
        String name = casesFile.getFileName().toString().replaceFirst("\\.csv$", "");
        return casesFile.toAbsolutePath().resolveSibling(name + "-history.csv");
    }

    public synchronized void record(String caseId, String action, String fromStatus, String toStatus, String note)
            throws IOException {
        boolean newFile = !Files.exists(file);
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setRecordSeparator("\n").get())) {
            if (newFile) {
                printer.printRecord((Object[]) HEADERS);
            }
            printer.printRecord(LocalDateTime.now().format(TIME), caseId, action, fromStatus, toStatus,
                    CsvSafety.escape(note == null || note.isBlank() ? "-" : note.strip()), CsvSafety.escape(user));
        }
    }

    /** 某個案件的所有異動，依時間先後排列。 */
    public synchronized List<Entry> forCase(String caseId) throws IOException {
        List<Entry> entries = new ArrayList<>();
        if (!Files.exists(file)) {
            return entries;
        }
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (CSVRecord r : format.parse(reader)) {
                if (r.get("caseId").equals(caseId)) {
                    entries.add(new Entry(LocalDateTime.parse(r.get("time"), TIME), r.get("caseId"),
                            r.get("action"), r.get("fromStatus"), r.get("toStatus"),
                            CsvSafety.unescape(r.get("note")), CsvSafety.unescape(r.get("user"))));
                }
            }
        }
        return entries;
    }
}
