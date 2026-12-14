package io.github.molu00.loganalyzer.web;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.session.DisableEncodeUrlFilter;

/**
 * 網頁安全設定。
 *
 * 這是只給自己用、只接受本機連線的工具，所以不需要登入；但仍然開啟以下保護：
 *   - CSRF 防護：每個表單都帶一組隨機憑證，其他網站無法偷偷替你送出表單
 *     （就算只開在 localhost，瀏覽器裡的其他網頁仍可能對 localhost 發出請求）
 *   - 不快取頁面：按「上一頁」時瀏覽器會重新向伺服器取得最新內容，不會顯示舊的表單
 *   - 禁止被嵌入其他網頁（防點擊劫持）等 Spring Security 預設的安全標頭
 *   - Content-Security-Policy：只執行本網站的 JavaScript 檔案，就算有內容沒被正確跳脫，
 *     插入的 &lt;script&gt; 或 onclick 也不會執行（所以頁面上不寫內嵌程式碼，都放在 static/js）
 *   - 檢查 Host 名稱，防止 DNS rebinding（見 {@link AllowedHostFilter}）
 */
@Configuration
public class SecurityConfig {

    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "img-src 'self' data:; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            @Value("${app.allowed-hosts}") List<String> allowedHosts) throws Exception {
        http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN)))
                .addFilterBefore(new AllowedHostFilter(allowedHosts), DisableEncodeUrlFilter.class);
        return http.build();
    }

    /** 不使用帳號密碼登入；提供空的使用者清單，避免 Spring Security 自動產生預設密碼。 */
    @Bean
    UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }
}
