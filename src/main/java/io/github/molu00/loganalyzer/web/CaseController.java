package io.github.molu00.loganalyzer.web;

import io.github.molu00.loganalyzer.ErrorCodes;
import io.github.molu00.loganalyzer.KnowledgeBase;
import io.github.molu00.loganalyzer.cases.CaseClosedException;
import io.github.molu00.loganalyzer.cases.CaseHistory;
import io.github.molu00.loganalyzer.cases.CaseRecord;
import io.github.molu00.loganalyzer.cases.CaseRepository;
import io.github.molu00.loganalyzer.cases.CaseSearch;
import io.github.molu00.loganalyzer.cases.PersonalDataGuard;
import io.github.molu00.loganalyzer.cases.StaleCaseException;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 案件查詢網頁。
 *
 * 流程設計重點：
 *   - 存檔後一律「重新導向」到案件頁（Post/Redirect/Get），重新整理不會重複送出
 *   - 已結案的案件鎖定，不能直接修改；要修改必須先「重新開啟」並填寫原因
 *   - 每個案件帶版本號，從「上一頁」或另一個分頁送出舊表單時會被拒絕，不會蓋掉新資料
 *   - 新增、更新、結案、重新開啟都寫入異動紀錄，事後可以追查
 */
@Controller
public class CaseController {

    /** 表單下拉選單的選項；與 case-form.html 一致。 */
    static final List<String> METHODS = List.of("MOBILE_ID", "CITIZEN_CERT", "FIN_CERT");
    static final List<String> DEVICES = List.of("手機", "平板", "電腦");
    static final List<String> ESCALATIONS = List.of("-", "電信商", "驗證服務廠商");
    static final List<String> STATUSES = List.of("結案", "處理中", "等待廠商回覆");
    static final int MAX_TEXT = 5_000;

    private final CaseRepository repository;
    private final CaseSearch search;
    private final KnowledgeBase kb;
    private final CaseHistory history;

    public CaseController(CaseRepository repository, CaseSearch search, KnowledgeBase kb, CaseHistory history) {
        this.repository = repository;
        this.search = search;
        this.kb = kb;
        this.history = history;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/cases";
    }

    /** 搜尋頁：輸入錯誤碼或關鍵字，列出最相近的歷史案件。 */
    @GetMapping("/cases")
    public String list(@RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "all") String status, Model model) throws IOException {
        List<CaseRecord> all = repository.findAll();
        List<CaseRecord> filtered = all.stream()
                .filter(c -> switch (status) {
                    case "open" -> c.open();
                    case "closed" -> !c.open();
                    default -> true;
                })
                .toList();
        model.addAttribute("q", q);
        model.addAttribute("status", status);
        model.addAttribute("hits", search.search(filtered, q));
        model.addAttribute("total", filtered.size());
        model.addAttribute("countAll", all.size());
        model.addAttribute("countOpen", all.stream().filter(CaseRecord::open).count());
        model.addAttribute("countClosed", all.stream().filter(c -> !c.open()).count());
        model.addAttribute("searching", !q.isBlank());
        // 搜尋字串裡有錯誤碼時，一併顯示知識庫的排查步驟
        Arrays.stream(q.strip().split("\\s+"))
                .map(String::toUpperCase)
                .filter(t -> t.matches("E\\d{4}"))
                .findFirst()
                .flatMap(kb::find)
                .ifPresent(a -> model.addAttribute("article", a));
        return "cases";
    }

    /** 案件明細：原因、處理方式、回覆內容、知識庫建議，以及異動紀錄。 */
    @GetMapping("/cases/{id}")
    public String detail(@PathVariable String id, Model model) throws IOException {
        CaseRecord c = find(id);
        model.addAttribute("c", c);
        model.addAttribute("errorName", ErrorCodes.zhDescription(c.errorCode()));
        model.addAttribute("methodName", methodName(c.method()));
        model.addAttribute("history", history.forCase(id));
        kb.find(c.errorCode()).ifPresent(a -> model.addAttribute("article", a));
        return "case-detail";
    }

    @GetMapping("/cases/new")
    public String newForm(@RequestParam(defaultValue = "") String errorCode, Model model) {
        CaseForm form = new CaseForm();
        form.setDate(LocalDate.now());
        form.setErrorCode(errorCode);
        kb.find(errorCode).ifPresent(a -> form.setReply(a.reply()));
        model.addAttribute("form", form);
        addFormOptions(model);
        return "case-form";
    }

    @PostMapping("/cases")
    public String create(@ModelAttribute("form") CaseForm form, Model model, RedirectAttributes redirect)
            throws IOException {
        form.setId(null);
        form.setVersion(0);
        if (!validate(form, model)) {
            return "case-form";
        }
        CaseRecord saved = repository.add(form.toRecord());
        history.record(saved.id(), "新增", "-", saved.status(), null);
        redirect.addFlashAttribute("message", "已新增案件 " + saved.id());
        return "redirect:/cases/" + saved.id();
    }

    /** 編輯案件：補上廠商回覆、最終原因，或改為結案。已結案的案件不能編輯。 */
    @GetMapping("/cases/{id}/edit")
    public String editForm(@PathVariable String id, Model model, RedirectAttributes redirect) throws IOException {
        CaseRecord c = find(id);
        if (!c.open()) {
            redirect.addFlashAttribute("error", "此案件已結案，不能直接編輯。如需修改，請先「重新開啟」並填寫原因。");
            return "redirect:/cases/" + id;
        }
        model.addAttribute("form", CaseForm.from(c));
        addFormOptions(model);
        return "case-form";
    }

    @PostMapping("/cases/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") CaseForm form, Model model,
                         RedirectAttributes redirect) throws IOException {
        CaseRecord before = find(id);
        form.setId(id);
        if (!validate(form, model)) {
            return "case-form";
        }
        try {
            CaseRecord saved = repository.update(form.toRecord(), form.getVersion());
            String action = !saved.open() ? "結案" : "更新";
            history.record(id, action, before.status(), saved.status(), null);
            redirect.addFlashAttribute("message", !saved.open() ? "案件 " + id + " 已結案" : "已更新案件 " + id);
        } catch (CaseClosedException e) {
            redirect.addFlashAttribute("error", "此案件已結案，這次的修改沒有存檔。如需修改，請先「重新開啟」並填寫原因。");
        } catch (StaleCaseException e) {
            redirect.addFlashAttribute("error",
                    "此案件在你編輯期間已經被更新過（可能是從「上一頁」或另一個分頁送出了舊的內容），這次的修改沒有存檔。請確認目前內容後再編輯。");
        }
        return "redirect:/cases/" + id;
    }

    /** 重新開啟已結案的案件，必須說明原因，並寫入異動紀錄。 */
    @PostMapping("/cases/{id}/reopen")
    public String reopen(@PathVariable String id, @RequestParam(defaultValue = "") String reason,
                         RedirectAttributes redirect) throws IOException {
        CaseRecord before = find(id);
        if (reason.isBlank()) {
            redirect.addFlashAttribute("error", "重新開啟案件時，請填寫原因。");
            return "redirect:/cases/" + id;
        }
        if (reason.length() > MAX_TEXT) {
            redirect.addFlashAttribute("error", "原因最多 " + MAX_TEXT + " 字。");
            return "redirect:/cases/" + id;
        }
        if (!PersonalDataGuard.findPersonalData(reason).isEmpty()) {
            redirect.addFlashAttribute("error", "原因疑似包含個資，請刪除或改用遮罩後再送出。");
            return "redirect:/cases/" + id;
        }
        CaseRecord saved = repository.reopen(id);
        history.record(id, "重新開啟", before.status(), saved.status(), reason);
        redirect.addFlashAttribute("message", "案件 " + id + " 已重新開啟");
        return "redirect:/cases/" + id;
    }

    /** 檢查必填欄位與個資；有問題時把錯誤訊息放進畫面，回傳 false。 */
    private boolean validate(CaseForm form, Model model) {
        List<String> errors = new ArrayList<>();
        if (form.getDate() == null) {
            errors.add("請填寫日期");
        }
        if (isBlank(form.getSymptom())) {
            errors.add("請填寫症狀");
        }
        if (isBlank(form.getCause())) {
            errors.add("請填寫原因（尚未確定可先寫「調查中」）");
        }
        if (isBlank(form.getHandling())) {
            errors.add("請填寫處理方式（尚未完成可先寫目前進度）");
        }
        List<String> pii = PersonalDataGuard.findPersonalData(form.getKeywords(), form.getSymptom(),
                form.getCause(), form.getHandling(), form.getReply(), form.getModel(), form.getCarrier());
        if (!pii.isEmpty()) {
            errors.add("內容疑似包含個資（" + String.join("、", pii) + "），請刪除或改用遮罩後再存檔");
        }
        // 下拉選單的值也要在伺服器端檢查：直接送出請求就能繞過畫面上的選單
        if (!isBlank(form.getErrorCode()) && !"-".equals(form.getErrorCode())
                && !ErrorCodes.allCodes().contains(form.getErrorCode())) {
            errors.add("錯誤碼不在清單中");
        }
        if (!METHODS.contains(form.getMethod())) {
            errors.add("驗證方式不在清單中");
        } else if (CaseRecord.usesDevice(form.getMethod()) && !DEVICES.contains(form.getDevice())) {
            errors.add("使用裝置不在清單中");
        }
        if (!ESCALATIONS.contains(form.getEscalatedTo())) {
            errors.add("轉介對象不在清單中");
        }
        if (!STATUSES.contains(form.getStatus())) {
            errors.add("處理狀態不在清單中");
        }
        if (Stream.of(form.getKeywords(), form.getSymptom(), form.getCause(), form.getHandling(), form.getReply(),
                form.getCarrier(), form.getModel(), form.getOs()).anyMatch(v -> v != null && v.length() > MAX_TEXT)) {
            errors.add("單一欄位最多 " + MAX_TEXT + " 字");
        }
        if (errors.isEmpty()) {
            return true;
        }
        model.addAttribute("errors", errors);
        addFormOptions(model);
        return false;
    }

    private CaseRecord find(String id) throws IOException {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到案件 " + id));
    }

    private void addFormOptions(Model model) {
        model.addAttribute("errorCodes", ErrorCodes.allCodes().stream()
                .map(code -> new String[]{code, code + " " + ErrorCodes.zhDescription(code)}).toList());
    }

    private static String methodName(String method) {
        return switch (method) {
            case "MOBILE_ID" -> "門號認證";
            case "CITIZEN_CERT" -> "自然人憑證";
            case "FIN_CERT" -> "金融憑證";
            default -> method;
        };
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
