package io.github.molu00.loganalyzer.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 只接受指定主機名稱的請求，防止 DNS rebinding 攻擊。
 *
 * 工具只綁定 127.0.0.1，但惡意網站可以把自己的網域「改指向」127.0.0.1，
 * 讓瀏覽器以為是同一個網站，進而讀取這台電腦上的網頁內容（連 CSRF 憑證都讀得到）。
 * 這類請求的 Host 會是惡意網站的網域，所以只要檢查 Host 是不是預期的名稱就能擋下。
 *
 * 允許清單在 application.properties 的 app.allowed-hosts 設定；以「.」開頭代表該網域底下的所有主機
 * （例如 .app.github.dev 是 GitHub Codespaces 轉送連接埠時使用的網域）。
 */
public class AllowedHostFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AllowedHostFilter.class);

    private final List<String> allowed;

    public AllowedHostFilter(List<String> allowedHosts) {
        this.allowed = allowedHosts.stream().map(h -> h.strip().toLowerCase(Locale.ROOT)).filter(h -> !h.isEmpty()).toList();
    }

    boolean isAllowed(String host) {
        if (host == null || host.isEmpty()) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        return allowed.stream().anyMatch(a -> a.startsWith(".") ? h.endsWith(a) : h.equals(a));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isAllowed(request.getServerName())) {
            // 留下紀錄：連續出現代表可能有人在嘗試攻擊
            log.warn("[資安] 拒絕不允許的主機名稱：{}，來源 {}", SecurityLog.clean(request.getServerName()), request.getRemoteAddr());
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "不允許的主機名稱");
            return;
        }
        chain.doFilter(request, response);
    }
}
