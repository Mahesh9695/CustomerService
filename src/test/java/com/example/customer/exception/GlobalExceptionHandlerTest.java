package com.example.customer.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.example.customer.dto.request.CustomerRequest;
import com.example.customer.logging.LoggingConstants;
import jakarta.validation.ConstraintViolationException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.logging.log4j.ThreadContext;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(Clock.systemUTC());
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    @BeforeEach
    void setUp() {
        request.setRequestURI("/api/v1/customers");
        ThreadContext.put(LoggingConstants.CORRELATION_ID, "test-correlation");
    }

    @AfterEach
    void tearDown() {
        ThreadContext.clearMap();
    }

    @Test
    void validationErrorUsesStandardBadRequestBody() throws Exception {
        BeanPropertyBindingResult bindingResult =
                new BeanPropertyBindingResult(new CustomerRequest(null, null, null, null), "request");
        bindingResult.addError(new FieldError("request", "customerName", "Customer name is required"));
        Method method = ValidationMethod.class.getDeclaredMethod("validate", CustomerRequest.class);
        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(new MethodParameter(method, 0), bindingResult);

        var response = handler.handleValidation(exception, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().status());
        assertEquals("/api/v1/customers", response.getBody().path());
        assertEquals("test-correlation", response.getBody().correlationId());
        assertTrue(response.getBody().message().contains("Customer name is required"));
    }

    @Test
    void handlesConstraintViolationAsBadRequest() {
        var response = handler.handleConstraintViolation(new ConstraintViolationException(Set.of()), request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void handlesDuplicateCustomerAsConflict() {
        var response = handler.handleDuplicate(new DuplicateCustomerException("Duplicate"), request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("Duplicate", response.getBody().message());
    }

    @Test
    void handlesCustomerNotFoundAsNotFound() {
        var response = handler.handleNotFound(new CustomerNotFoundException("Not found"), request);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void handlesResilienceFallbackAsServiceUnavailable() {
        var response = handler.handleServiceUnavailable(
                new CustomerServiceUnavailableException("Customer service is temporarily unavailable",
                        new IllegalStateException("private database detail")),
                request);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(503, response.getBody().status());
        assertEquals("Customer service is temporarily unavailable", response.getBody().message());
        assertEquals("test-correlation", response.getBody().correlationId());
    }

    @Test
    void handlesDatabaseConstraintWithoutExposingDatabaseDetails() {
        var response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("private database detail"), request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("The request conflicts with existing customer data", response.getBody().message());
        assertTrue(!response.getBody().message().contains("private"));
    }

    @Test
    void handlesMalformedJsonAsBadRequest() {
        var response = handler.handleMalformedRequest(
                new HttpMessageNotReadableException("bad json", mock(HttpInputMessage.class)), request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Malformed or unreadable JSON request", response.getBody().message());
    }

    @Test
    void hidesUnexpectedExceptionDetails() {
        var response = handler.handleUnexpected(new IllegalStateException("private detail"), request);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("An unexpected error occurred", response.getBody().message());
    }

    private static class ValidationMethod {
        void validate(CustomerRequest request) {
        }
    }
}
