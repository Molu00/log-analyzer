package io.github.molu00.loganalyzer.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import io.github.molu00.loganalyzer.locator.ErrorLocator;
import io.github.molu00.loganalyzer.locator.LocatorResult;
import io.github.molu00.loganalyzer.locator.LogFormat;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

class LocatorControllerTest {

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        // 只測 Controller 的邏輯；畫面由 Thymeleaf 產生，這裡用簡單的 ViewResolver 代替
        mvc = MockMvcBuilders.standaloneSetup(
                        new LocatorController(ErrorLocator.withDefaultFormats(), Path.of("sample-data/locator")))
                .setViewResolvers(new InternalResourceViewResolver("/templates/", ".html"))
                .build();
    }

    @Test
    void 開啟頁面_預設Java格式_兩種格式都有範例() throws Exception {
        mvc.perform(get("/locator"))
                .andExpect(status().isOk())
                .andExpect(view().name("locator"))
                .andExpect(model().attribute("sampleFormats", List.of("java", "linux")))
                .andExpect(model().attributeDoesNotExist("result"));
    }

    @Test
    void 貼上log分析() throws Exception {
        String log = "Dec 10 03:20:41 app-01 kernel: Out of memory: Killed process 7781 (java)";
        LocatorResult result = result(mvc.perform(multipart("/locator").param("format", "linux").param("text", log))
                .andExpect(status().isOk())
                .andExpect(model().attribute("source", "貼上的內容"))
                .andReturn());
        assertEquals("記憶體不足（OOM）", result.groups().getFirst().type());
    }

    @Test
    void 上傳檔案分析_只顯示檔名不顯示電腦上的路徑() throws Exception {
        byte[] bytes = Files.readAllBytes(Path.of("sample-data/locator/linux-sample.log"));
        MockMultipartFile file = new MockMultipartFile("file", "C:\\Users\\ops\\Desktop\\messages.log", "text/plain", bytes);
        LocatorResult result = result(mvc.perform(multipart("/locator").file(file).param("format", "linux"))
                .andExpect(model().attribute("source", "上傳的檔案：messages.log"))
                .andReturn());
        assertEquals(23, result.findings().size());
    }

    @Test
    void 上傳的檔案優先於貼上的內容() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "app.log", "text/plain",
                "2026-12-10 09:00:00 ERROR 1 --- [main] c.e.App : from file".getBytes(StandardCharsets.UTF_8));
        LocatorResult result = result(mvc.perform(multipart("/locator").file(file).param("text", "pasted"))
                .andReturn());
        assertEquals("from file", result.findings().getFirst().message());
    }

    @Test
    void 載入範例log_預設帶入範例的套件名稱() throws Exception {
        LocatorResult result = result(mvc.perform(multipart("/locator").param("format", "java").param("sample", "true"))
                .andExpect(model().attribute("source", "範例 log：java-sample.log"))
                .andExpect(model().attribute("ownPackages", "com.example"))
                .andReturn());
        assertEquals(5, result.groups().size());
    }

    @Test
    void 沒有內容時提示使用者() throws Exception {
        mvc.perform(multipart("/locator").param("text", "   "))
                .andExpect(model().attribute("error", "請貼上 log，或選擇要上傳的檔案。"))
                .andExpect(model().attributeDoesNotExist("result"));
    }

    @Test
    void 選錯格式找不到錯誤時_建議改用其他格式() throws Exception {
        String javaLog = "Exception in thread \"main\" java.lang.IllegalStateException: boom\n\tat com.example.App.main(App.java:5)";
        MvcResult r = mvc.perform(multipart("/locator").param("format", "linux").param("text", javaLog)).andReturn();
        @SuppressWarnings("unchecked")
        List<LogFormat> suggestions = (List<LogFormat>) r.getModelAndView().getModel().get("suggestions");
        assertEquals(List.of("java"), suggestions.stream().map(LogFormat::id).toList());
    }

    @Test
    void 不支援的格式回傳400() throws Exception {
        mvc.perform(get("/locator").param("format", "cobol")).andExpect(status().isBadRequest());
        mvc.perform(multipart("/locator").param("format", "cobol").param("text", "x")).andExpect(status().isBadRequest());
    }

    private static LocatorResult result(MvcResult r) {
        Object result = r.getModelAndView().getModel().get("result");
        assertTrue(result instanceof LocatorResult, "應該有分析結果");
        return (LocatorResult) result;
    }
}
