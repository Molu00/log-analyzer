package io.github.molu00.loganalyzer.web;

import io.github.molu00.loganalyzer.ErrorCodes;
import io.github.molu00.loganalyzer.KnowledgeBase;
import io.github.molu00.loganalyzer.cases.CaseRecord;
import io.github.molu00.loganalyzer.cases.CaseRepository;
import io.github.molu00.loganalyzer.cases.CaseSearch;
import io.github.molu00.loganalyzer.cases.PersonalDataGuard;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.HttpStatus;

@Controller
public class CaseController {

    private final CaseRepository repository;
    private final CaseSearch search;
    private final KnowledgeBase kb;

    public CaseController(CaseRepository repository, CaseSearch search, KnowledgeBase kb) {
        this.repository = repository;
        this.search = search;
        this.kb = kb;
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
        java.util.Arrays.stream(q.strip().split("\\s+"))
                .map(String::toUpperCase)
                .filter(t -> t.matches("E\\d{4}"))
                .findFirst()
                .flatMap(kb::find)
                .ifPresent(a -> model.addAttribute("article", a));
        return "cases";
    }

    /** 案件明細：原因、處理方式、回覆內容，以及知識庫對這個錯誤碼的建議。 */
    @GetMapping("/cases/{id}")
    public String detail(@PathVariable String id, Model model) throws IOException {
        CaseRecord c = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到案件 " + id));
        model.addAttribute("c", c);
        model.addAttribute("errorName", ErrorCodes.zhDescription(c.errorCode()));
        model.addAttribute("methodName", switch (c.method()) {
            case "MOBILE_ID" -> "門號認證";
            case "CITIZEN_CERT" -> "自然人憑證";
            case "FIN_CERT" -> "金融憑證";
            default -> c.method();
        });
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
        if (!validate(form, model)) {
            return "case-form";
        }
        CaseRecord saved = repository.add(form.toRecord());
        redirect.addFlashAttribute("message", "已新增案件 " + saved.id());
        return "redirect:/cases/" + saved.id();
    }

    /** 編輯案件：補上廠商回覆、最終原因，或把狀態改為結案。 */
    @GetMapping("/cases/{id}/edit")
    public String editForm(@PathVariable String id, Model model) throws IOException {
        CaseRecord c = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到案件 " + id));
        model.addAttribute("form", CaseForm.from(c));
        addFormOptions(model);
        return "case-form";
    }

    @PostMapping("/cases/{id}")
    public String update(@PathVariable String id, @ModelAttribute("form") CaseForm form, Model model,
                         RedirectAttributes redirect) throws IOException {
        if (repository.findById(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到案件 " + id);
        }
        form.setId(id);
        if (!validate(form, model)) {
            return "case-form";
        }
        repository.update(form.toRecord());
        redirect.addFlashAttribute("message", "已更新案件 " + id);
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
        if (errors.isEmpty()) {
            return true;
        }
        model.addAttribute("errors", errors);
        addFormOptions(model);
        return false;
    }

    private void addFormOptions(Model model) {
        model.addAttribute("errorCodes", ErrorCodes.allCodes().stream()
                .map(code -> new String[]{code, code + " " + ErrorCodes.zhDescription(code)}).toList());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
