# log-analyzer

簡訊驗證服務 Log 異常分析工具（開發中）。

給**應用系統維運人員**使用的排查工具：讀入系統 Log，自動找出電信商集中失敗、比對維修公告、分析手機系統版本與驗證方式，並依維運知識庫產出排查步驟與信件草稿。

> 所有範例資料皆為程式產生的模擬資料，情境為虛構的「簡訊驗證服務」，不含任何真實企業資料。

## 報告範例

- [每日異常分析報告](examples/daily-report.md)：需要處理的事項、詢問電信商與回覆使用單位的信件草稿、各項統計明細
- [案件排查紀錄](examples/case-F22.md)：單一使用者的 Log 紀錄、研判、排查步驟清單與信件草稿，可直接貼到 Wiki 保存

## 使用方式

需要 Java 21 與 Maven。

```bash
mvn package
```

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

# 分析自己的 Log：把資料夾掛載到 /data
docker run --rm -v "$(pwd)/sample-data:/data" log-analyzer \
  analyze /data/verify-service.log --maintenance /data/carrier-maintenance.csv --out /data/report.md
```

映像檔分兩階段建置：第一階段用 Maven 編譯並執行自動測試，第二階段只保留執行需要的 Java 執行環境與程式，並以非 root 使用者執行。

## 文件

- 需求規格：[docs/requirements.md](docs/requirements.md)
- 維運知識庫：[sample-data/knowledge-base.csv](sample-data/knowledge-base.csv)（可用 Excel 編輯）

## 技術

Java 21、Maven、JUnit 5、Docker、GitHub Actions（每次推送自動執行測試與 Docker 建置）
