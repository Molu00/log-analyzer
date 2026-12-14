package io.github.molu00.loganalyzer.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AllowedHostFilterTest {

    private final AllowedHostFilter filter = new AllowedHostFilter(List.of("localhost", "127.0.0.1", ".app.github.dev"));

    @Test
    void 本機與Codespaces的主機名稱可以連線() {
        assertTrue(filter.isAllowed("localhost"));
        assertTrue(filter.isAllowed("LOCALHOST"));
        assertTrue(filter.isAllowed("127.0.0.1"));
        assertTrue(filter.isAllowed("my-space-8080.app.github.dev"));
    }

    @Test
    void 其他網域一律拒絕_包括刻意長得很像的網域() {
        assertFalse(filter.isAllowed("evil.example"));
        assertFalse(filter.isAllowed("localhost.evil.example"));
        assertFalse(filter.isAllowed("app.github.dev.evil.example"));
        assertFalse(filter.isAllowed("evilapp.github.dev"));
        assertFalse(filter.isAllowed(""));
        assertFalse(filter.isAllowed(null));
    }

    @Test
    void 不允許的主機回傳403_不會進到網頁() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cases");
        request.setServerName("rebind.evil.example");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(403, response.getStatus());
        assertEquals(null, chain.getRequest());
    }
}
