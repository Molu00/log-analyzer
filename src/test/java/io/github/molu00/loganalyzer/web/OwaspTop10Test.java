package io.github.molu00.loganalyzer.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.CookieManager;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * 依 OWASP Top 10:2025 分類的資安測試。
 *
 * 實際啟動網頁伺服器，用真正的 HTTP 請求「攻擊」它，確認防護有效（不是只看程式碼）。
 * 每次推送到 GitHub，CI 都會重新執行這些測試。
 * 參考：https://owasp.org/Top10/2025/
 */
@SpringBootTest(classes = WebApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class OwaspTop10Test {

    private static final Path DATA_DIR;
    private static final Path CASES;

    static {
        try {
            DATA_DIR = Files.createTempDirectory("owasp-test");
            CASES = DATA_DIR.resolve("cases.csv");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void dataFiles(DynamicPropertyRegistry registry) {
        registry.add("app.cases-file", CASES::toString);
    }

    @Value("${local.server.port}")
    int port;

    HttpClient client;
    String csrf;

    @BeforeEach
    void setUp() throws Exception {
        Files.copy(Path.of("sample-data/cases.csv"), CASES, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.deleteIfExists(DATA_DIR.resolve("cases-history.csv"));
        client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        csrf = csrfToken(get("/cases/new").body());
    }

    // ---- A01 存取控制失效 ----

    @Nested
    @DisplayName("A01 存取控制失效")
    class A01 {

        @Test
        void 不允許的主機名稱一律拒絕_防DNS_rebinding() throws Exception {
            assertEquals(403, rawStatus("rebind.evil.example"));
            assertEquals(200, rawStatus("localhost"));
        }

        @Test
        void 路徑穿越讀不到程式設定檔() throws Exception {
            for (String path : List.of("/js/%2e%2e/%2e%2e/application.properties", "/%2e%2e/pom.xml",
                    "/js/..%2f..%2fapplication.properties")) {
                HttpResponse<String> r = get(path);
                assertTrue(r.statusCode() >= 400, path + " 應該被拒絕");
                assertFalse(r.body().contains("app.cases-file"), path + " 不可讀到設定檔內容");
            }
        }

        @Test
        void 範例檔只能讀固定的格式_不能指定任意路徑() throws Exception {
            assertEquals(400, post("/locator", Map.of("format", "../../etc/passwd", "sample", "true")).statusCode());
        }

        @Test
        void 已結案的案件_直接送出修改也不會存檔() throws Exception {
            String before = Files.readString(CASES);
            post("/cases/C-2025-001", Map.of("version", "0", "date", "2025-01-01", "method", "MOBILE_ID",
                    "symptom", "竄改", "cause", "竄改", "handling", "竄改", "status", "處理中", "escalatedTo", "-"));
            assertEquals(before, Files.readString(CASES));
        }
    }

    // ---- A02 安全設定錯誤 ----

    @Nested
    @DisplayName("A02 安全設定錯誤")
    class A02 {

        @Test
        void 每個頁面都有安全標頭() throws Exception {
            for (String path : List.of("/cases", "/locator", "/cases/new")) {
                HttpResponse<String> r = get(path);
                assertEquals(SecurityConfig.CONTENT_SECURITY_POLICY, header(r, "Content-Security-Policy"), path);
                assertEquals("DENY", header(r, "X-Frame-Options"), path);
                assertEquals("nosniff", header(r, "X-Content-Type-Options"), path);
                assertEquals("same-origin", header(r, "Referrer-Policy"), path);
                assertTrue(header(r, "Cache-Control").contains("no-store"), path);
            }
        }

        @Test
        void 沒有開放管理介面與TRACE方法() throws Exception {
            assertEquals(404, get("/actuator").statusCode());
            assertEquals(404, get("/actuator/env").statusCode());
            HttpResponse<String> trace = client.send(HttpRequest.newBuilder(uri("/cases"))
                    .method("TRACE", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(405, trace.statusCode());
        }

        @Test
        void 預設只接受本機連線() throws Exception {
            String properties = Files.readString(Path.of("src/main/resources/application.properties"));
            assertTrue(properties.contains("server.address=127.0.0.1"));
        }
    }

    // ---- A03 軟體供應鏈失效 ----

    @Nested
    @DisplayName("A03 軟體供應鏈失效")
    class A03 {

        /** 檢查的是 GitHub 上的設定檔；Docker 建置時不會複製 .github 資料夾，這時略過，由 CI 的測試步驟檢查。 */
        @BeforeEach
        void needsRepositoryFiles() {
            assumeTrue(Files.isDirectory(Path.of(".github")), "沒有 .github 資料夾（例如在 Docker 中建置）");
        }

        @Test
        void GitHub_Actions都以完整commit_SHA固定版本() throws Exception {
            Pattern uses = Pattern.compile("uses:\\s*(\\S+)");
            try (Stream<Path> files = Files.list(Path.of(".github/workflows"))) {
                for (Path f : files.toList()) {
                    Matcher m = uses.matcher(Files.readString(f));
                    while (m.find()) {
                        assertTrue(m.group(1).matches("[\\w./-]+@[0-9a-f]{40}"), f + " 未固定版本：" + m.group(1));
                    }
                }
            }
        }

        @Test
        void 有設定Dependabot自動檢查套件更新() {
            assertTrue(Files.exists(Path.of(".github/dependabot.yml")));
        }
    }

    // ---- A04 加密機制失效 ----

    @Nested
    @DisplayName("A04 加密機制失效")
    class A04 {

        @Test
        void 程式碼與設定檔中沒有寫死的密碼或金鑰() throws Exception {
            Pattern secret = Pattern.compile(
                    "(?i)(password|passwd|secret|api[_-]?key|token)\\s*[=:]\\s*\"?[^\\s\"$]{6,}|-----BEGIN [A-Z ]*PRIVATE KEY-----|AKIA[0-9A-Z]{16}|gh[pousr]_[A-Za-z0-9]{30,}");
            try (Stream<Path> files = Files.walk(Path.of("src/main"))) {
                List<String> hits = files.filter(Files::isRegularFile)
                        .filter(f -> secret.matcher(read(f)).find())
                        .map(Path::toString).toList();
                assertEquals(List.of(), hits);
            }
        }

        @Test
        void Session_cookie只能由伺服器讀取_且不跨網站傳送() throws Exception {
            HttpClient fresh = HttpClient.newHttpClient();
            HttpResponse<String> r = fresh.send(HttpRequest.newBuilder(uri("/cases/new")).build(), HttpResponse.BodyHandlers.ofString());
            String cookie = header(r, "Set-Cookie");
            assertTrue(cookie.contains("HttpOnly"), cookie);
            assertTrue(cookie.contains("SameSite=Strict"), cookie);
        }
    }

    // ---- A05 注入 ----

    @Nested
    @DisplayName("A05 注入")
    class A05 {

        static final String XSS = "<script>alert(1)</script><img src=x onerror=alert(2)>";

        @Test
        void 儲存型XSS_案件內容的HTML會被跳脫() throws Exception {
            HttpResponse<String> saved = post("/cases", caseForm("症狀 " + XSS));
            String location = header(saved, "Location");
            String page = get(URI.create(location).getPath()).body();
            assertFalse(page.contains(XSS));
            assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        }

        @Test
        void 反射型XSS_搜尋字串的HTML會被跳脫() throws Exception {
            String page = get("/cases?q=" + enc(XSS)).body();
            assertFalse(page.contains(XSS));
        }

        @Test
        void Log內容的HTML會被跳脫() throws Exception {
            String page = post("/locator", Map.of("format", "linux", "text", "Dec 10 09:00:01 h app[1]: error " + XSS)).body();
            assertFalse(page.contains(XSS));
            assertTrue(page.contains("&lt;script&gt;"));
        }

        @Test
        void 範本注入_輸入的運算式不會被執行() throws Exception {
            String page = get("/cases?q=" + enc("__${7*7}__ ${T(java.lang.Runtime)}")).body();
            assertTrue(page.contains("__${7*7}__"), "應該原樣顯示，而不是被執行");
        }

        @Test
        void CSV公式注入_寫入檔案時加上單引號() throws Exception {
            post("/cases", caseForm("=HYPERLINK(\"http://evil.example\",\"點我\")"));
            assertTrue(Files.readString(CASES).contains("'=HYPERLINK"));
        }
    }

    // ---- A06 不安全的設計 ----

    @Nested
    @DisplayName("A06 不安全的設計")
    class A06 {

        @Test
        void 送出舊版本的資料不會蓋掉新資料() throws Exception {
            Map<String, String> form = Map.of("version", "0", "date", "2026-11-20", "method", "MOBILE_ID", "device", "手機",
                    "symptom", "第一次修改", "cause", "原因", "handling", "處理", "status", "處理中", "escalatedTo", "-");
            post("/cases/C-2026-001", form);
            String afterFirst = Files.readString(CASES);
            post("/cases/C-2026-001", Map.of("version", "0", "date", "2026-11-20", "method", "MOBILE_ID", "device", "手機",
                    "symptom", "用舊版本覆蓋", "cause", "原因", "handling", "處理", "status", "處理中", "escalatedTo", "-"));
            assertEquals(afterFirst, Files.readString(CASES));
        }

        @Test
        void 內容含個資時拒絕存檔() throws Exception {
            String before = Files.readString(CASES);
            post("/cases", caseForm("客戶 A123456789 手機 0912-345-678"));
            assertEquals(before, Files.readString(CASES));
        }

        @Test
        void 上傳超過大小上限的檔案會被拒絕() throws Exception {
            String boundary = "----owasp";
            byte[] big = new byte[11 * 1024 * 1024];
            byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n" + csrf
                    + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"big.log\"\r\n"
                    + "Content-Type: text/plain\r\n\r\n").getBytes(StandardCharsets.UTF_8);
            byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
            HttpResponse<String> r = client.send(HttpRequest.newBuilder(uri("/locator"))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArrays(List.of(head, big, tail))).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(413, r.statusCode());
        }
    }

    // ---- A07 身分驗證失效 ----

    @Nested
    @DisplayName("A07 身分驗證失效")
    class A07 {

        /** 這是只給自己在本機使用的工具，設計上不需要登入；改以「只接受本機」與 CSRF 防護取代。 */
        @Test
        void 沒有CSRF憑證的表單送出一律拒絕() throws Exception {
            String before = Files.readString(CASES);
            HttpResponse<String> r = client.send(HttpRequest.newBuilder(uri("/cases"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form(caseForm("沒有憑證")))).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(403, r.statusCode());
            assertEquals(before, Files.readString(CASES));
        }

        @Test
        void 偽造的CSRF憑證一律拒絕() throws Exception {
            csrf = "forged-token";
            assertEquals(403, post("/cases", caseForm("偽造憑證")).statusCode());
        }

        @Test
        void 沒有預設帳號密碼() {
            assertFalse(read(Path.of("src/main/resources/application.properties")).contains("spring.security.user"));
        }
    }

    // ---- A08 軟體或資料完整性失效 ----

    @Nested
    @DisplayName("A08 軟體或資料完整性失效")
    class A08 {

        @Test
        void 重新開啟結案案件必須填原因_並留下異動紀錄() throws Exception {
            post("/cases/C-2025-001/reopen", Map.of("reason", ""));
            assertFalse(Files.exists(DATA_DIR.resolve("cases-history.csv")));
            post("/cases/C-2025-001/reopen", Map.of("reason", "同一客戶再次發生"));
            String history = Files.readString(DATA_DIR.resolve("cases-history.csv"));
            assertTrue(history.contains("C-2025-001") && history.contains("重新開啟") && history.contains("同一客戶再次發生"));
        }

        @Test
        void 下拉選單以外的值不會存檔() throws Exception {
            String before = Files.readString(CASES);
            Map<String, String> form = new java.util.HashMap<>(caseForm("症狀"));
            form.put("status", "已刪除");
            post("/cases", form);
            assertEquals(before, Files.readString(CASES));
        }
    }

    // ---- A09 安全紀錄與警示失效 ----

    @Nested
    @DisplayName("A09 安全紀錄與警示失效")
    class A09 {

        @Test
        void 被拒絕的主機名稱會留下紀錄_且不會被偽造換行(CapturedOutput output) throws Exception {
            rawStatus("evil.example");
            assertTrue(output.getOut().contains("[資安] 拒絕不允許的主機名稱：evil.example"));
        }

        @Test
        void CSRF驗證失敗會留下紀錄(CapturedOutput output) throws Exception {
            csrf = "forged-token";
            post("/cases", caseForm("偽造"));
            assertTrue(output.getOut().contains("[資安] 拒絕請求 POST /cases"));
        }

        @Test
        void 紀錄中的控制字元會被替換() {
            assertEquals("a?b?c", SecurityLog.clean("a\nb\rc"));
        }
    }

    // ---- A10 例外狀況處理不當 ----

    @Nested
    @DisplayName("A10 例外狀況處理不當")
    class A10 {

        @Test
        void 格式錯誤的輸入回應400_不是500() throws Exception {
            assertEquals(400, post("/locator", Map.of("text", "x", "contextLines", "abc")).statusCode());
            assertEquals(400, post("/cases", Map.of("date", "not-a-date", "symptom", "a", "cause", "b", "handling", "c")).statusCode());
            assertEquals(400, post("/cases/C-2026-001", Map.of("version", "abc")).statusCode());
        }

        @Test
        void 錯誤頁面不洩漏程式內部資訊() throws Exception {
            for (HttpResponse<String> r : List.of(
                    getHtml("/cases/NOPE"),
                    postHtml("/locator", Map.of("text", "x", "contextLines", "abc")))) {
                String body = r.body();
                assertTrue(body.contains("發生錯誤"), body);
                for (String leak : List.of("Exception", "at io.github", "at org.springframework", "java.", "trace")) {
                    assertFalse(body.contains(leak), "錯誤頁面不應出現：" + leak);
                }
            }
        }

        @Test
        void 不存在的案件回應404() throws Exception {
            assertEquals(404, get("/cases/C-9999-999").statusCode());
            assertEquals(404, post("/cases/C-9999-999/reopen", Map.of("reason", "x")).statusCode());
        }
    }

    // ---- 工具 ----

    private Map<String, String> caseForm(String symptom) {
        return Map.of("date", "2026-12-01", "method", "MOBILE_ID", "device", "手機", "symptom", symptom,
                "cause", "原因", "handling", "處理", "status", "處理中", "escalatedTo", "-");
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getHtml(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).header("Accept", "text/html").build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, Map<String, String> fields) throws Exception {
        return client.send(postRequest(path, fields).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postHtml(String path, Map<String, String> fields) throws Exception {
        return client.send(postRequest(path, fields).header("Accept", "text/html").build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder postRequest(String path, Map<String, String> fields) {
        String body = form(fields) + "&_csrf=" + enc(csrf);
        return HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream().map(e -> enc(e.getKey()) + "=" + enc(e.getValue())).collect(Collectors.joining("&"));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String header(HttpResponse<?> r, String name) {
        return r.headers().firstValue(name).orElse("");
    }

    private static String csrfToken(String html) {
        Matcher m = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
        assertTrue(m.find(), "頁面上應該有 CSRF 憑證");
        return m.group(1);
    }

    private static String read(Path f) {
        try {
            return Files.readString(f);
        } catch (IOException e) {
            return "";
        }
    }

    /** Java 的 HttpClient 不允許自訂 Host 標頭，所以直接用 Socket 送出請求。 */
    private int rawStatus(String host) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            OutputStream out = socket.getOutputStream();
            out.write(("GET /cases HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            InputStream in = socket.getInputStream();
            String statusLine = new String(in.readNBytes(12), StandardCharsets.US_ASCII);
            return Integer.parseInt(statusLine.substring(9, 12));
        }
    }
}
