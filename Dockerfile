# ---- 第一階段：用 Maven 編譯並打包（含執行自動測試）----
FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /src
# 先只複製 pom.xml 下載套件，程式碼有改時才不用每次重新下載
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
COPY sample-data ./sample-data
RUN mvn -B -q package

# ---- 第二階段：只放執行需要的東西，映像檔比較小 ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/log-analyzer.jar /app/log-analyzer.jar
# 內建一份模擬資料與知識庫，不掛載資料夾也能直接試用
COPY sample-data /app/sample-data

# 以非 root 使用者執行，降低權限風險
RUN useradd --system --uid 10001 analyzer
USER analyzer

# 要分析自己的 Log 或保存自己的案件時，把資料夾掛載到 /data
VOLUME ["/data"]
# 案件查詢網頁（web 指令）使用的連接埠
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/log-analyzer.jar"]
CMD ["analyze", "/app/sample-data/verify-service.log", "--maintenance", "/app/sample-data/carrier-maintenance.csv"]
