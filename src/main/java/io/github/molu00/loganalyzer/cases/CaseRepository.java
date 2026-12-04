package io.github.molu00.loganalyzer.cases;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

/**
 * 案件資料存取：資料存在 CSV 檔，可以直接用 Excel 開啟、備份或交接。
 */
public class CaseRepository {

    static final String[] HEADERS = {"id", "date", "errorCode", "method", "carrier", "model", "os",
            "keywords", "symptom", "cause", "handling", "reply", "escalatedTo", "status"};

    private static final CSVFormat READ = CSVFormat.DEFAULT.builder()
            .setHeader(HEADERS).setSkipHeaderRecord(true).setTrim(true).get();
    private static final CSVFormat WRITE = CSVFormat.DEFAULT.builder()
            .setRecordSeparator("\n").get();

    private final Path file;

    public CaseRepository(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    /** 讀取全部案件，最新的排在前面。檔案不存在時視為沒有案件。 */
    public synchronized List<CaseRecord> findAll() throws IOException {
        if (!Files.exists(file)) {
            return List.of();
        }
        List<CaseRecord> cases = new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (CSVRecord r : READ.parse(reader)) {
                cases.add(new CaseRecord(
                        r.get("id"), LocalDate.parse(r.get("date")), r.get("errorCode"), r.get("method"),
                        r.get("carrier"), r.get("model"), r.get("os"), r.get("keywords"), r.get("symptom"),
                        r.get("cause"), r.get("handling"), r.get("reply"), r.get("escalatedTo"), r.get("status")));
            }
        }
        cases.sort(Comparator.comparing(CaseRecord::date).thenComparing(CaseRecord::id).reversed());
        return cases;
    }

    public Optional<CaseRecord> findById(String id) throws IOException {
        return findAll().stream().filter(c -> c.id().equals(id)).findFirst();
    }

    /** 新增一筆案件，自動編號（C-年份-流水號），回傳存好的案件。 */
    public synchronized CaseRecord add(CaseRecord draft) throws IOException {
        CaseRecord saved = new CaseRecord(nextId(draft.date()), draft.date(), draft.errorCode(), draft.method(),
                draft.carrier(), draft.model(), draft.os(), draft.keywords(), draft.symptom(), draft.cause(),
                draft.handling(), draft.reply(), draft.escalatedTo(), draft.status());

        boolean newFile = !Files.exists(file);
        if (file.toAbsolutePath().getParent() != null) {
            Files.createDirectories(file.toAbsolutePath().getParent());
        }
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             CSVPrinter printer = new CSVPrinter(writer, WRITE)) {
            if (newFile) {
                printer.printRecord((Object[]) HEADERS);
            }
            printer.printRecord(saved.id(), saved.date(), saved.errorCode(), saved.method(), saved.carrier(),
                    saved.model(), saved.os(), saved.keywords(), saved.symptom(), saved.cause(), saved.handling(),
                    saved.reply(), saved.escalatedTo(), saved.status());
        }
        return saved;
    }

    private String nextId(LocalDate date) throws IOException {
        String prefix = "C-" + date.getYear() + "-";
        int max = findAll().stream()
                .map(CaseRecord::id)
                .filter(id -> id.startsWith(prefix))
                .mapToInt(id -> Integer.parseInt(id.substring(prefix.length())))
                .max().orElse(0);
        return prefix + String.format("%03d", max + 1);
    }
}
