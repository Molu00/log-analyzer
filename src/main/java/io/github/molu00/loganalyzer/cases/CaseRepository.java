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
            "keywords", "symptom", "cause", "handling", "reply", "escalatedTo", "status", "version"};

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
                        r.get("id"), LocalDate.parse(r.get("date")), text(r, "errorCode"), text(r, "method"),
                        text(r, "carrier"), field(r, "device"), text(r, "model"), text(r, "os"), text(r, "keywords"),
                        text(r, "symptom"), text(r, "cause"), text(r, "handling"), text(r, "reply"),
                        text(r, "escalatedTo"), text(r, "status"),
                        r.isMapped("version") ? Integer.parseInt(r.get("version")) : 0));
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

    /**
     * 修改既有案件（例如補上廠商回覆、改為結案）。
     *
     * @param expectedVersion 開始編輯時看到的版本；跟目前版本不同，代表編輯期間已被改過，拒絕存檔
     * @throws CaseClosedException 案件已結案（要修改請先 {@link #reopen}）
     * @throws StaleCaseException  編輯期間案件已被更新
     */
    public synchronized CaseRecord update(CaseRecord updated, int expectedVersion) throws IOException {
        List<CaseRecord> all = new ArrayList<>(findAll());
        int index = indexOf(all, updated.id());
        CaseRecord current = all.get(index);
        if (!current.open()) {
            throw new CaseClosedException(current.id());
        }
        if (current.version() != expectedVersion) {
            throw new StaleCaseException(current.id());
        }
        CaseRecord saved = updated.withStatus(updated.status(), current.version() + 1);
        all.set(index, saved);
        writeAll(all);
        return saved;
    }

    /** 重新開啟已結案的案件，狀態改回「處理中」。 */
    public synchronized CaseRecord reopen(String id) throws IOException {
        List<CaseRecord> all = new ArrayList<>(findAll());
        int index = indexOf(all, id);
        CaseRecord current = all.get(index);
        if (current.open()) {
            return current;
        }
        CaseRecord saved = current.withStatus("處理中", current.version() + 1);
        all.set(index, saved);
        writeAll(all);
        return saved;
    }

    private static int indexOf(List<CaseRecord> all, String id) {
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalArgumentException("找不到案件 " + id);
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
                // 文字欄位都經過 CsvSafety，避免用 Excel 開啟時被當成公式執行
                printer.printRecord(c.id(), c.date(), CsvSafety.escape(c.errorCode()), CsvSafety.escape(c.method()),
                        CsvSafety.escape(c.carrier()), CsvSafety.escape(c.device()), CsvSafety.escape(c.model()),
                        CsvSafety.escape(c.os()), CsvSafety.escape(c.keywords()), CsvSafety.escape(c.symptom()),
                        CsvSafety.escape(c.cause()), CsvSafety.escape(c.handling()), CsvSafety.escape(c.reply()),
                        CsvSafety.escape(c.escalatedTo()), CsvSafety.escape(c.status()), c.version());
            }
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static CaseRecord withId(CaseRecord c, String id) {
        return new CaseRecord(id, c.date(), c.errorCode(), c.method(), c.carrier(), c.device(), c.model(), c.os(),
                c.keywords(), c.symptom(), c.cause(), c.handling(), c.reply(), c.escalatedTo(), c.status(), 0);
    }

    /** 舊版檔案沒有的欄位（例如 device）視為「-」。 */
    private static String field(CSVRecord r, String name) {
        return r.isMapped(name) ? CsvSafety.unescape(r.get(name)) : "-";
    }

    private static String text(CSVRecord r, String name) {
        return CsvSafety.unescape(r.get(name));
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
