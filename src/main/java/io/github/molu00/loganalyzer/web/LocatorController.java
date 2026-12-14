package io.github.molu00.loganalyzer.web;

import io.github.molu00.loganalyzer.locator.ErrorLocator;
import io.github.molu00.loganalyzer.locator.LocatorResult;
import io.github.molu00.loganalyzer.locator.LogFormat;
import io.github.molu00.loganalyzer.locator.LogText;
import io.github.molu00.loganalyzer.locator.ScanOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Log 錯誤定位器網頁。
 *
 * 貼上或上傳 log 後，在記憶體中分析並直接顯示結果：
 * 上傳的內容不會寫入硬碟，也不會送到其他地方（log 可能含有個資或系統資訊）。
 * 檔案大小上限在 application.properties 設定；超過時瀏覽器端會先擋下，
 * 伺服器端則回應 413 並顯示 templates/error/413.html。
 */
@Controller
public class LocatorController {

    static final int DEFAULT_CONTEXT = 3;
    static final String DEFAULT_PACKAGES = "com.example";
    /** 超過這個長度的內容不放回輸入框，避免頁面太大、瀏覽器變慢。 */
    static final int MAX_REFILL_CHARS = 2_000_000;

    private final ErrorLocator locator;
    private final Path samplesDir;

    public LocatorController(ErrorLocator locator, @Value("${app.locator-samples-dir}") Path samplesDir) {
        this.locator = locator;
        this.samplesDir = samplesDir;
    }

    @GetMapping("/locator")
    public String page(@RequestParam(defaultValue = "java") String format, Model model) {
        prepare(model, knownFormat(format), "", DEFAULT_CONTEXT, DEFAULT_PACKAGES);
        return "locator";
    }

    @PostMapping("/locator")
    public String analyze(@RequestParam(defaultValue = "java") String format,
                          @RequestParam(defaultValue = "") String text,
                          @RequestParam(required = false) MultipartFile file,
                          @RequestParam(defaultValue = "" + DEFAULT_CONTEXT) int contextLines,
                          @RequestParam(defaultValue = "") String ownPackages,
                          @RequestParam(defaultValue = "false") boolean sample,
                          Model model) throws IOException {
        LogFormat logFormat = knownFormat(format);
        String source = "貼上的內容";
        if (sample) {
            Path samplePath = sampleFile(logFormat).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "這個格式沒有範例 log"));
            text = LogText.decode(Files.readAllBytes(samplePath));
            source = "範例 log：" + samplePath.getFileName();
            if (ownPackages.isBlank()) {
                ownPackages = DEFAULT_PACKAGES;
            }
        } else if (file != null && !file.isEmpty()) {
            text = LogText.decode(file.getBytes());
            source = "上傳的檔案：" + displayName(file.getOriginalFilename());
        }

        prepare(model, logFormat, text, contextLines, ownPackages);
        if (text.isBlank()) {
            model.addAttribute("error", "請貼上 log，或選擇要上傳的檔案。");
            return "locator";
        }
        ScanOptions options = ScanOptions.ofPackages(ownPackages);
        try {
            LocatorResult result = locator.locate(text, logFormat.id(), options, contextLines);
            model.addAttribute("result", result);
            model.addAttribute("source", source);
            if (result.findings().isEmpty()) {
                // 選錯格式時，提示改用能找到錯誤的格式
                model.addAttribute("suggestions", locator.countByFormat(text, options).entrySet().stream()
                        .filter(e -> e.getValue() > 0 && !e.getKey().id().equals(logFormat.id()))
                        .map(Map.Entry::getKey)
                        .toList());
            }
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
        }
        return "locator";
    }

    private void prepare(Model model, LogFormat format, String text, int contextLines, String ownPackages) {
        model.addAttribute("formats", locator.formats());
        model.addAttribute("format", format);
        model.addAttribute("text", text);
        model.addAttribute("textTooLong", text.length() > MAX_REFILL_CHARS);
        model.addAttribute("contextLines", Math.clamp(contextLines, 0, ErrorLocator.MAX_CONTEXT));
        model.addAttribute("contextChoices", List.of(0, 1, 2, 3, 5, 10));
        model.addAttribute("ownPackages", ownPackages);
        model.addAttribute("sampleFormats", locator.formats().stream()
                .filter(f -> sampleFile(f).isPresent())
                .map(LogFormat::id)
                .toList());
    }

    private LogFormat knownFormat(String id) {
        return locator.format(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "不支援的 log 格式：" + id));
    }

    /** 範例檔命名規則：sample-data/locator/格式代號-sample.log */
    private Optional<Path> sampleFile(LogFormat format) {
        Path path = samplesDir.resolve(format.id() + "-sample.log");
        return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }

    /** 只顯示檔名，不顯示使用者電腦上的完整路徑。 */
    private static String displayName(String original) {
        if (original == null || original.isBlank()) {
            return "（未命名）";
        }
        String name = original.replace('\\', '/');
        return name.substring(name.lastIndexOf('/') + 1);
    }
}
