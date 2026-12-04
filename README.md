# log-analyzer：維運案件查詢與 Log 異常分析工具

給**應用系統維運人員**自己使用的工作工具（開發中）。

- **歷史案件查詢網頁**（主功能）：使用單位來信報案時，輸入錯誤碼或關鍵字，快速找到以前類似的案件、當時的原因、處理方式與回覆內容。在自己的電腦上執行，只接受本機連線，不需要接任何環境。
- **Log 異常分析**（輔助功能）：讀入 Log，找出電信商集中失敗、比對維修公告、分析手機系統版本，產出排查步驟與信件草稿。

> 為什麼這樣設計：正式環境與 UAT 都有自己的機台與管控，不能隨意掛工具，也不應該把含個資的 Log 帶出來。所以主功能放在「整理自己的案件經驗」，完全不碰正式資料。詳見[需求規格](docs/requirements.md)。

> 所有範例資料皆為程式產生的模擬資料，情境為虛構的「簡訊驗證服務」，不含任何真實企業資料。

## 報告範例

- [每日異常分析報告](examples/daily-report.md)：需要處理的事項、詢問電信商與回覆使用單位的信件草稿、各項統計明細
- [案件排查紀錄](examples/case-F22.md)：單一使用者的 Log 紀錄、研判、排查步驟清單與信件草稿，可直接貼到 Wiki 保存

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

## 用 Docker 執行

不用安裝 Java，有 Docker 就能執行。

```bash
docker build -t log-analyzer .

# 用內建的模擬資料直接產生報告
docker run --rm log-analyzer

# 開啟案件查詢網頁（只綁定本機的 8080）
docker run --rm -p 127.0.0.1:8080:8080 log-analyzer web --server.address=0.0.0.0

# 分析自己的 Log：把資料夾掛載到 /data
docker run --rm -v "$(pwd)/sample-data:/data" log-analyzer \
  analyze /data/verify-service.log --maintenance /data/carrier-maintenance.csv --out /data/report.md
```

映像檔分兩階段建置：第一階段用 Maven 編譯並執行自動測試，第二階段只保留執行需要的 Java 執行環境與程式，並以非 root 使用者執行。

## 文件

- 需求規格：[docs/requirements.md](docs/requirements.md)
- 維運知識庫：[sample-data/knowledge-base.csv](sample-data/knowledge-base.csv)（可用 Excel 編輯）
- 範例案件：[sample-data/cases.csv](sample-data/cases.csv)（皆為虛構）

## 技術

Java 21、Spring Boot、Spring Security、Thymeleaf、Maven、JUnit 5、Docker、GitHub Actions（每次推送自動執行測試與 Docker 建置）
