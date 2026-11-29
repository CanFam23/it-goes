package com.it_goes.api.config.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Runs before Spring Security. Gives every request a {@code requestId} in the logging context
 * (MDC) and the {@code X-Request-Id} response header, then writes one access line per request.
 * {@code AuthTokenFilter} adds {@code userId} to the MDC once the caller is authenticated.
 * Health checks are not access-logged. Query strings are left out of the access line.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID = "requestId";
    public static final String USER_ID = "userId";
    static final String HEADER = "X-Request-Id";
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final Logger logger = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        final String incoming = request.getHeader(HEADER);
        final String requestId = incoming != null && SAFE_ID.matcher(incoming).matches()
                ? incoming : UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        MDC.put(REQUEST_ID, requestId);
        response.setHeader(HEADER, requestId);
        final long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            final String path = request.getRequestURI().substring(request.getContextPath().length());
            if (!path.startsWith("/health")) {
                logger.info("{} {} -> {} in {} ms (user {})", request.getMethod(), path, response.getStatus(),
                        (System.nanoTime() - start) / 1_000_000, MDC.get(USER_ID) == null ? "anonymous" : MDC.get(USER_ID));
            }
            MDC.remove(USER_ID);
            MDC.remove(REQUEST_ID);
        }
    }
}
