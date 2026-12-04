package io.github.molu00.loganalyzer.cases;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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

    static final String[] HEADERS = {"id", "date", "errorCode", "method", "carrier", "device", "model", "os",
            "keywords", "symptom", "cause", "handling", "reply", "escalatedTo", "status"};

    /** 以檔案第一行當欄位名稱，欄位順序調整或舊檔缺少新欄位時也能正確讀取。 */
    private static final CSVFormat READ = CSVFormat.DEFAULT.builder()
            .setHeader().setSkipHeaderRecord(true).setTrim(true).get();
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
                        r.get("carrier"), field(r, "device"), r.get("model"), r.get("os"), r.get("keywords"),
                        r.get("symptom"), r.get("cause"), r.get("handling"), r.get("reply"), r.get("escalatedTo"),
                        r.get("status")));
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
        CaseRecord saved = withId(draft, nextId(draft.date()));
        List<CaseRecord> all = new ArrayList<>(findAll());
        all.add(saved);
        writeAll(all);
        return saved;
    }

    /** 修改既有案件（例如補上廠商回覆、改為結案）。 */
    public synchronized CaseRecord update(CaseRecord updated) throws IOException {
        List<CaseRecord> all = new ArrayList<>(findAll());
        int index = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id().equals(updated.id())) {
                index = i;
            }
        }
        if (index < 0) {
            throw new IllegalArgumentException("找不到案件 " + updated.id());
        }
        all.set(index, updated);
        writeAll(all);
        return updated;
    }

    /**
     * 整份重寫：先寫到暫存檔，成功後再取代原檔。
     * 這樣就算寫到一半程式中斷，原本的案件檔也不會壞掉。
     */
    private void writeAll(List<CaseRecord> cases) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "cases", ".tmp");
        List<CaseRecord> sorted = cases.stream().sorted(Comparator.comparing(CaseRecord::id)).toList();
        try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, WRITE)) {
            printer.printRecord((Object[]) HEADERS);
            for (CaseRecord c : sorted) {
                printer.printRecord(c.id(), c.date(), c.errorCode(), c.method(), c.carrier(), c.device(),
                        c.model(), c.os(), c.keywords(), c.symptom(), c.cause(), c.handling(), c.reply(),
                        c.escalatedTo(), c.status());
            }
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static CaseRecord withId(CaseRecord c, String id) {
        return new CaseRecord(id, c.date(), c.errorCode(), c.method(), c.carrier(), c.device(), c.model(), c.os(),
                c.keywords(), c.symptom(), c.cause(), c.handling(), c.reply(), c.escalatedTo(), c.status());
    }

    private static String field(CSVRecord r, String name) {
        return r.isMapped(name) ? r.get(name) : "-";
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
