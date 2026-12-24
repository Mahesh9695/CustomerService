package com.example.customer.filter;

import com.example.customer.logging.LoggingConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.ThreadContext;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LogManager.getLogger(CorrelationIdFilter.class);
    private static final Pattern VALID_CORRELATION_ID =
            Pattern.compile("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String suppliedId = request.getHeader(LoggingConstants.CORRELATION_ID_HEADER);
        String correlationId = suppliedId != null && VALID_CORRELATION_ID.matcher(suppliedId).matches()
                ? UUID.fromString(suppliedId).toString()
                : UUID.randomUUID().toString();

        ThreadContext.put(LoggingConstants.CORRELATION_ID, correlationId);
        response.setHeader(LoggingConstants.CORRELATION_ID_HEADER, correlationId);
        try {
            LOGGER.debug("Handling request; method={}, path={}", request.getMethod(), request.getRequestURI());
            filterChain.doFilter(request, response);
        } finally {
            ThreadContext.clearMap();
        }
    }
}
