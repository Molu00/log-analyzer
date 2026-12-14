package io.github.molu00.loganalyzer.web;

import io.github.molu00.loganalyzer.KnowledgeBase;
import io.github.molu00.loganalyzer.cases.CaseHistory;
import io.github.molu00.loganalyzer.cases.CaseRepository;
import io.github.molu00.loganalyzer.cases.CaseSearch;
import io.github.molu00.loganalyzer.locator.ErrorLocator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * 歷史案件查詢網頁。
 *
 * 給維運人員自己在電腦上使用：預設只接受本機（127.0.0.1）連線，其他電腦連不進來。
 * 資料檔位置可以在啟動時調整，例如：
 *   java -jar log-analyzer.jar web --app.cases-file=D:/維運/cases.csv
 */
@SpringBootApplication
public class WebApp {

    @Bean
    CaseRepository caseRepository(@Value("${app.cases-file}") String casesFile) {
        return new CaseRepository(Path.of(casesFile));
    }

    @Bean
    KnowledgeBase knowledgeBase(@Value("${app.kb-file}") String kbFile) throws IOException {
        Path path = Path.of(kbFile);
        return Files.exists(path) ? KnowledgeBase.load(path) : KnowledgeBase.empty();
    }

    /** 異動紀錄放在案件檔旁邊；操作者記錄為目前登入電腦的使用者名稱。 */
    @Bean
    CaseHistory caseHistory(CaseRepository repository) {
        return new CaseHistory(CaseHistory.besides(repository.file()), System.getProperty("user.name", "unknown"));
    }

    @Bean
    CaseSearch caseSearch() {
        return new CaseSearch();
    }

    /** Log 錯誤定位器：支援的格式在 ErrorLocator.defaultFormats() 裡設定。 */
    @Bean
    ErrorLocator errorLocator() {
        return ErrorLocator.withDefaultFormats();
    }
}
