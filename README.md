# log-analyzer：維運案件查詢與 Log 異常分析工具

給**應用系統維運人員**自己使用的工作工具。以「簡訊／身分驗證服務」的維運情境為題，與 AI（Claude）協作開發完成。

- **歷史案件查詢網頁**（主功能）：使用單位來信報案時，輸入錯誤碼或關鍵字，快速找到以前類似的案件、當時的原因、處理方式與回覆內容。在自己的電腦上執行，只接受本機連線，不需要接任何環境。
- **Log 錯誤定位器**：貼上或上傳 Java 應用程式 log 或 Linux 系統 log，自動找出錯誤、合併相同的錯誤並計數，標出 Caused by 與自己程式的那一行，顯示前後文。
- **Log 異常分析**（輔助功能）：讀入 Log，找出電信商集中失敗、比對維修公告、分析手機系統版本，產出排查步驟與信件草稿。

> 為什麼這樣設計：正式環境與 UAT 都有自己的機台與管控，不能隨意掛工具，也不應該把含個資的 Log 帶出來。所以主功能放在「整理自己的案件經驗」，完全不碰正式資料。詳見[需求規格](docs/requirements.md)。

> 所有範例資料皆為自行產生的模擬資料，情境、電信商、錯誤碼、案件、主機名稱與 log 內容皆為虛構，不含任何真實企業資料。

## 畫面

**用錯誤碼查詢歷史案件**：依相關程度排序，並帶出知識庫的常見原因與排查步驟。

![用錯誤碼查詢歷史案件](docs/images/search.png)

**處理中的案件**：依狀態分頁，追蹤還沒結案、等待廠商回覆的案件。

![處理中的案件](docs/images/open-cases.png)

**新增案件**：選擇憑證類驗證方式時，手機相關欄位自動停用並說明原因。

![新增案件表單](docs/images/form-certificate.png)

**個資防呆**：內容出現完整身分證字號或手機號碼時，拒絕儲存並提示改用遮罩格式。

![個資防呆提示](docs/images/pii-guard.png)

**已結案案件**：內容鎖定，需填寫原因才能重新開啟，每次狀態變更都留下異動紀錄。

![已結案案件與異動紀錄](docs/images/case-closed.png)

## Log 錯誤定位器

網頁上方的「Log 錯誤定位器」。選擇 log 格式後，貼上內容或上傳檔案，按「開始分析」；也可以按「載入範例 log」直接試用。

![Log 錯誤定位器：Java 應用程式 log](docs/images/locator-java.png)

**Java 應用程式 log**：找出 ERROR／FATAL 等級的 log 與 Exception、stack trace。例外一層包一層時，標出每個 Caused by 與最後的「根本原因」；並從根本原因往外找第一個屬於自己套件的那一行，標成「先從這裡查」。框架程式（Spring、JDK）連續很多行時會摺疊起來。

![Caused by、根本原因與自己程式的那一行](docs/images/locator-caused-by.png)

**Linux 系統 log**（syslog、/var/log/messages、journalctl 輸出）：依規則分類為記憶體不足（OOM）、程式異常終止、服務啟動失敗／異常結束、磁碟空間不足、磁碟 I/O 錯誤、登入失敗、連線失敗與其他錯誤。「0 errors」「error.log」「status=0/SUCCESS」這類看似錯誤的正常訊息不會被誤判。

![Linux 系統 log 的錯誤彙總](docs/images/locator-linux.png)

| 項目 | 做法 |
|---|---|
| 合併相同錯誤 | 把訊息中每次都不同的部分（數字、IP、檔案路徑、引號內的字串）換掉後比對；Java 例外以「根本原因 + 自己程式的那一行」判斷，同一行程式的錯誤即使訊息不同也會合併 |
| 次數與時間 | 每種錯誤顯示次數、第一次與最後一次出現的時間、所有行號；沒有時間的 stack trace 用前一行的時間推測，並標示「約」 |
| 前後文 | 可選擇前後顯示 0～10 行 |
| 切換格式 | 畫面上的按鈕切換 log 格式，有結果時直接用同一份 log 重新分析；選錯格式找不到錯誤時，提示改用能找到錯誤的格式 |
| 檔案編碼 | 支援 UTF-8、UTF-16（Windows PowerShell 匯出）與 Big5（繁體中文 Windows），Windows 與 Linux 換行都可 |
| 大小限制 | 檔案上限 10 MB、單次 20 萬行，超過時提示先用 grep 或 tail 擷取需要的時段 |
| 資料安全 | log 只在記憶體中分析，不寫入硬碟，也不傳送到其他地方；畫面上的 log 內容一律當成文字顯示，不會被瀏覽器執行 |

在伺服器上也可以直接用指令執行，不需要瀏覽器：

```bash
java -jar target/log-analyzer.jar locate sample-data/locator/java-sample.log --format java --package com.example
sudo java -jar target/log-analyzer.jar locate /var/log/messages --format linux --context 2   # 系統 log 通常需要 root 權限才能讀取
```

**新增其他格式**（例如 Python Traceback、C#／.NET）：新增一個類別實作 [`LogFormat`](src/main/java/io/github/molu00/loganalyzer/locator/LogFormat.java)，加到 `ErrorLocator.defaultFormats()`，並在 `sample-data/locator/` 放一份「格式代號-sample.log」範例。網頁的切換按鈕會自動出現，合併計數、前後文與畫面都不用改。

## 功能與設計重點

| 項目 | 做法 |
|---|---|
| 案件查詢 | 錯誤碼、關鍵字、症狀、原因、手機型號等欄位加權計分，相關度高的排前面；查詢錯誤碼時一併顯示知識庫說明 |
| 回覆範本 | 以「內部信件」口吻撰寫，結尾「再麻煩協助…，謝謝」；回覆中不寫錯誤碼（除非使用單位截圖已出現） |
| 已結案鎖定 | 結案後不能直接修改；重新開啟必須填寫原因 |
| 異動紀錄 | 新增、更新、結案、重新開啟都寫入只能追加的紀錄檔，記下時間、狀態變化、原因與操作者 |
| 避免覆蓋 | 每筆案件有版本號，畫面開太久或按「上一頁」送出舊資料時，伺服器會拒絕儲存 |
| 個資防呆 | 偵測完整身分證字號與手機號碼，要求以遮罩格式（如 F22****318）記錄 |
| 存取範圍 | 只綁定本機 127.0.0.1；啟用 CSRF 防護、禁止嵌入框架、頁面不快取 |
| 資料存放 | CSV 檔，可用 Excel 開啟；寫入時先寫暫存檔再整檔替換，避免寫到一半損毀 |
| Log 分析 | 同一電信商 5 分鐘內失敗 ≥ 3 筆視為集中失敗，比對維修公告；未公告者產生詢問電信商的信件草稿 |

## AI 協作開發紀錄

這個專案由我提出需求與判斷，AI 負責撰寫程式、測試與文件，我在每個階段實際操作、回饋並修正方向。

| 階段 | 我（維運人員）的判斷與決定 | AI 協助的部分 |
|---|---|---|
| 需求 | 定義要檢查的欄位：錯誤碼、時間、手機型號、使用者資料、電信商、驗證方式；多筆同時失敗時先查電信商維修公告 | 整理成需求規格、設計資料格式與模擬 Log |
| 規則 | 提供實務經驗：資料不符常見原因是使用 Wi-Fi、業務多用平板；憑證類驗證不需手機資料，但電腦版行動身分驗證仍會用到手機 | 把規則寫進分析邏輯、知識庫與表單 |
| 溝通方式 | 回覆對象是內部使用單位、不寫錯誤碼；詢問電信商語氣中立；確認是系統問題才調 Log | 依此改寫所有回覆範本與信件草稿，並加上自動測試防止錯誤碼混入回覆 |
| 方向調整 | 指出正式環境與 UAT 有管控、不能掛工具，也不該帶出含個資的 Log；工具應該是「查自己的歷史案件」，在公司電腦上使用而非手機 | 將主功能從 Log 分析改為歷史案件查詢網頁 |
| 測試回饋 | 實際操作時發現：結案後按「上一頁」還能回到編輯畫面 | 加上結案鎖定、版本檢查、異動紀錄、CSRF 與防快取設計 |
| 品質 | 驗收畫面、確認流程符合實務 | 撰寫 100 多項自動測試、Docker 映像、GitHub Actions 自動測試與建置 |
| Log 錯誤定位器 | 訂出需求：支援的格式、要標出 Caused by 與自己程式的那一行、相同錯誤合併計數、架構要方便加入 Python 與 C#、只用虛構的範例 log、推送前先確認改動 | 設計可擴充的格式架構、實作辨識規則與畫面、產生虛構範例 log、撰寫測試；實測時發現並修正大型檔案的速度、超過上限的錯誤畫面與誤判問題 |

## 使用方式

需要 Java 21 與 Maven。

```bash
mvn package
```

### 歷史案件查詢網頁

```bash
java -jar target/log-analyzer.jar web
```

用瀏覽器打開 http://localhost:8080 。要使用自己的案件檔：

```bash
java -jar target/log-analyzer.jar web --app.cases-file=/path/to/cases.csv
```

> 也可以在 GitHub 上用 Codespaces 開啟（已附 devcontainer 設定），執行上面的指令後，在「連接埠」分頁開啟 8080。

### Log 異常分析

```bash
# 產生模擬資料
java -jar target/log-analyzer.jar generate sample-data

# 每日異常分析（在畫面上顯示）
java -jar target/log-analyzer.jar analyze sample-data/verify-service.log --maintenance sample-data/carrier-maintenance.csv

# 每日異常分析（輸出 Markdown 報告）
java -jar target/log-analyzer.jar analyze sample-data/verify-service.log --maintenance sample-data/carrier-maintenance.csv --out report.md

# 查詢單一使用者，輸出案件排查紀錄
java -jar target/log-analyzer.jar user sample-data/verify-service.log "F22****318" --out case.md
```

報告範例：

- [每日異常分析報告](examples/daily-report.md)：需要處理的事項、詢問電信商與回覆使用單位的信件草稿、各項統計明細
- [案件排查紀錄](examples/case-F22.md)：單一使用者的 Log 紀錄、研判、排查步驟清單與信件草稿，可直接貼到 Wiki 保存

## 用 Docker 執行

不用安裝 Java，有 Docker 就能執行。

```bash
docker build -t log-analyzer .

# 用內建的模擬資料直接產生報告
docker run --rm log-analyzer

# 開啟網頁（只綁定本機的 8080）
docker run --rm -p 127.0.0.1:8080:8080 log-analyzer web --server.address=0.0.0.0

# 分析自己的 Log：把資料夾掛載到 /data
docker run --rm -v "$(pwd)/sample-data:/data" log-analyzer \
  analyze /data/verify-service.log --maintenance /data/carrier-maintenance.csv --out /data/report.md

# Log 錯誤定位：分析資料夾裡的應用程式 log（唯讀掛載）
docker run --rm -v "$(pwd)/logs:/data:ro" log-analyzer locate /data/app.log --format java --package com.example
```

映像檔分兩階段建置：第一階段用 Maven 編譯並執行自動測試，第二階段只保留執行需要的 Java 執行環境與程式，並以非 root 使用者執行。

## 測試

```bash
mvn test
```

涵蓋 Log 解析、集中失敗偵測、維修公告比對、案件查詢排序、結案鎖定與版本檢查、異動紀錄、個資偵測、Log 錯誤定位（例外鏈、自己程式的那一行、合併計數、誤判、檔案編碼）、網頁流程等。每次推送到 GitHub 都會由 GitHub Actions 自動執行測試並建置 Docker 映像。

**資安測試**：[`OwaspTop10Test`](src/test/java/io/github/molu00/loganalyzer/web/OwaspTop10Test.java) 依 [OWASP Top 10:2025](https://owasp.org/Top10/2025/) 的十個分類，實際啟動網頁並送出攻擊請求，確認防護有效，例如：不允許的主機名稱、路徑穿越、XSS、範本注入、CSV 公式注入、偽造的 CSRF 憑證、超過上限的上傳檔案、錯誤頁面是否洩漏內部資訊、被拒絕的請求是否留下紀錄。另外以 GitHub CodeQL 掃描程式碼、Dependabot 檢查套件漏洞。

## 文件

- 需求規格：[docs/requirements.md](docs/requirements.md)
- 需求訪談紀錄：[docs/interview.md](docs/interview.md)（含業務流程圖）
- 需求確認書：[docs/requirements-confirmation.md](docs/requirements-confirmation.md)（逐項附畫面）
- 需求文件的格式與撰寫規則：[.claude/skills/requirements-docs](.claude/skills/requirements-docs/SKILL.md)（讓 AI 每次產生的文件格式一致）
- 維運知識庫：[sample-data/knowledge-base.csv](sample-data/knowledge-base.csv)（可用 Excel 編輯）
- 範例案件：[sample-data/cases.csv](sample-data/cases.csv)（皆為虛構）
- Log 錯誤定位器範例：[Java 應用程式 log](sample-data/locator/java-sample.log)、[Linux 系統 log](sample-data/locator/linux-sample.log)（皆為虛構）

## 技術

Java 21、Spring Boot、Spring Security、Thymeleaf、Maven、JUnit 5、Docker、GitHub Actions
