package io.github.molu00.loganalyzer.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.molu00.loganalyzer.KnowledgeBase;
import io.github.molu00.loganalyzer.cases.CaseRepository;
import io.github.molu00.loganalyzer.cases.CaseSearch;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

class CaseControllerTest {

    @TempDir
    Path dir;
    CaseRepository repo;
    MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        Path file = dir.resolve("cases.csv");
        Files.copy(Path.of("sample-data/cases.csv"), file);
        repo = new CaseRepository(file);
        KnowledgeBase kb = KnowledgeBase.load(Path.of("sample-data/knowledge-base.csv"));
        // 只測 Controller 的邏輯；畫面由 Thymeleaf 產生，這裡用簡單的 ViewResolver 代替
        mvc = MockMvcBuilders.standaloneSetup(new CaseController(repo, new CaseSearch(), kb))
                .setViewResolvers(new InternalResourceViewResolver("/templates/", ".html"))
                .build();
    }

    @Test
    void 搜尋含錯誤碼時_一併帶出知識庫() throws Exception {
        mvc.perform(get("/cases").param("q", "e4001 wifi"))
                .andExpect(status().isOk())
                .andExpect(view().name("cases"))
                .andExpect(model().attributeExists("article"));
    }

    @Test
    void 找不到的案件回傳404() throws Exception {
        mvc.perform(get("/cases/C-9999-999")).andExpect(status().isNotFound());
    }

    @Test
    void 新增案件成功後導到案件明細() throws Exception {
        int before = repo.findAll().size();

        mvc.perform(post("/cases")
                        .param("date", "2026-12-01").param("errorCode", "E4001").param("method", "MOBILE_ID")
                        .param("symptom", "測試症狀").param("cause", "測試原因").param("handling", "測試處理"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cases/C-2026-003"));

        assertEquals(before + 1, repo.findAll().size());
    }

    @Test
    void 內容含個資時不會存檔() throws Exception {
        int before = repo.findAll().size();

        mvc.perform(post("/cases")
                        .param("date", "2026-12-01").param("symptom", "客戶 A123456789 驗證失敗")
                        .param("cause", "原因").param("handling", "處理"))
                .andExpect(status().isOk())
                .andExpect(view().name("case-form"))
                .andExpect(model().attributeExists("errors"));

        assertEquals(before, repo.findAll().size());
    }

    @Test
    void 必填欄位沒填時不會存檔() throws Exception {
        int before = repo.findAll().size();
        mvc.perform(post("/cases").param("date", "2026-12-01"))
                .andExpect(view().name("case-form"));
        assertEquals(before, repo.findAll().size());
    }

    @Test
    void 憑證驗證時_電信商與裝置資訊一律不存() throws Exception {
        mvc.perform(post("/cases")
                        .param("date", "2026-12-01").param("method", "FIN_CERT")
                        .param("carrier", "TEL-A").param("device", "手機").param("model", "Nova-8").param("os", "14")
                        .param("symptom", "症狀").param("cause", "原因").param("handling", "處理"))
                .andExpect(status().is3xxRedirection());

        var saved = repo.findById("C-2026-003").orElseThrow();
        assertEquals("-", saved.carrier());
        assertEquals("-", saved.device());
        assertEquals("-", saved.model());
    }

    @Test
    void 用電腦驗證時_不存手機型號() throws Exception {
        mvc.perform(post("/cases")
                        .param("date", "2026-12-01").param("method", "MOBILE_ID").param("carrier", "TEL-A")
                        .param("device", "電腦").param("model", "Nova-8").param("os", "14")
                        .param("symptom", "症狀").param("cause", "原因").param("handling", "處理"))
                .andExpect(status().is3xxRedirection());

        var saved = repo.findById("C-2026-003").orElseThrow();
        assertEquals("電腦", saved.device());
        assertEquals("TEL-A", saved.carrier());
        assertEquals("-", saved.model());
    }

    @Test
    void 處理中分頁只列出未結案的案件() throws Exception {
        var result = mvc.perform(get("/cases").param("status", "open"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("countOpen", 2L))
                .andReturn();
        @SuppressWarnings("unchecked")
        var hits = (java.util.List<CaseSearch.Hit>) result.getModelAndView().getModel().get("hits");
        assertTrue(hits.stream().allMatch(h -> h.record().open()));
        assertEquals(2, hits.size());
    }

    @Test
    void 更新進度並結案() throws Exception {
        mvc.perform(post("/cases/C-2026-001")
                        .param("date", "2026-11-26").param("method", "MOBILE_ID").param("carrier", "TEL-B")
                        .param("device", "手機").param("model", "Nova-9").param("os", "14")
                        .param("symptom", "症狀").param("cause", "廠商確認：門號已攜碼").param("handling", "處理")
                        .param("escalatedTo", "驗證服務廠商").param("status", "結案"))
                .andExpect(redirectedUrl("/cases/C-2026-001"));

        var updated = repo.findById("C-2026-001").orElseThrow();
        assertEquals("結案", updated.status());
        assertEquals("廠商確認：門號已攜碼", updated.cause());
    }
}
