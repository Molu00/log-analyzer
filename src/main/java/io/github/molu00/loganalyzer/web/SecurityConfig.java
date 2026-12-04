package io.github.molu00.loganalyzer.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 網頁安全設定。
 *
 * 這是只給自己用、只接受本機連線的工具，所以不需要登入；但仍然開啟以下保護：
 *   - CSRF 防護：每個表單都帶一組隨機憑證，其他網站無法偷偷替你送出表單
 *     （就算只開在 localhost，瀏覽器裡的其他網頁仍可能對 localhost 發出請求）
 *   - 不快取頁面：按「上一頁」時瀏覽器會重新向伺服器取得最新內容，不會顯示舊的表單
 *   - 禁止被嵌入其他網頁（防點擊劫持）等 Spring Security 預設的安全標頭
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    /** 不使用帳號密碼登入；提供空的使用者清單，避免 Spring Security 自動產生預設密碼。 */
    @Bean
    UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }
}
