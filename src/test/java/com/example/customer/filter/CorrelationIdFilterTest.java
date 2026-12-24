package com.example.customer.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.customer.logging.LoggingConstants;
import java.util.UUID;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void clearMdc() {
        ThreadContext.clearMap();
    }

    @Test
    void echoesExistingUuidCorrelationIdAndClearsMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String correlationId = UUID.randomUUID().toString();
        request.addHeader(LoggingConstants.CORRELATION_ID_HEADER, correlationId);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) ->
                assertEquals(correlationId, ThreadContext.get(LoggingConstants.CORRELATION_ID)));

        assertEquals(correlationId, response.getHeader(LoggingConstants.CORRELATION_ID_HEADER));
        assertFalse(ThreadContext.containsKey(LoggingConstants.CORRELATION_ID));
    }

    @Test
    void replacesNonUuidCorrelationIdWithUuid() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(LoggingConstants.CORRELATION_ID_HEADER, "client-trace-123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> assertTrue(isUuid(
                ThreadContext.get(LoggingConstants.CORRELATION_ID))));

        assertTrue(isUuid(response.getHeader(LoggingConstants.CORRELATION_ID_HEADER)));
    }

    @Test
    void generatesUuidWhenHeaderIsMissingAndClearsMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            String value = ThreadContext.get(LoggingConstants.CORRELATION_ID);
            assertTrue(isUuid(value));
        });

        assertTrue(isUuid(response.getHeader(LoggingConstants.CORRELATION_ID_HEADER)));
        assertFalse(ThreadContext.containsKey(LoggingConstants.CORRELATION_ID));
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException | NullPointerException exception) {
            return false;
        }
    }
}
