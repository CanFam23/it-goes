package com.it_goes.api.config.logging;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestLoggingFilterTests {
    private final RequestLoggingFilter filter = new RequestLoggingFilter();

    @Test
    void generatesRequestIdVisibleDuringRequestAndClearedAfter() throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(new MockHttpServletRequest("GET", "/trips"), response, (req, res) -> {
            seen.set(MDC.get(RequestLoggingFilter.REQUEST_ID));
            MDC.put(RequestLoggingFilter.USER_ID, "7");
        });

        assertThat(seen.get()).matches("[0-9a-f]{16}");
        assertThat(response.getHeader("X-Request-Id")).isEqualTo(seen.get());
        assertThat(MDC.get(RequestLoggingFilter.REQUEST_ID)).isNull();
        assertThat(MDC.get(RequestLoggingFilter.USER_ID)).isNull();
    }

    @Test
    void keepsSafeIncomingIdAndReplacesUnsafeOne() throws Exception {
        MockHttpServletRequest safe = new MockHttpServletRequest("GET", "/trips");
        safe.addHeader("X-Request-Id", "abc-123-def-456");
        MockHttpServletResponse safeResponse = new MockHttpServletResponse();
        filter.doFilter(safe, safeResponse, (req, res) -> {});
        assertThat(safeResponse.getHeader("X-Request-Id")).isEqualTo("abc-123-def-456");

        MockHttpServletRequest unsafe = new MockHttpServletRequest("GET", "/trips");
        unsafe.addHeader("X-Request-Id", "bad id\nforged log line");
        MockHttpServletResponse unsafeResponse = new MockHttpServletResponse();
        filter.doFilter(unsafe, unsafeResponse, (req, res) -> {});
        assertThat(unsafeResponse.getHeader("X-Request-Id")).matches("[0-9a-f]{16}");
    }
}
