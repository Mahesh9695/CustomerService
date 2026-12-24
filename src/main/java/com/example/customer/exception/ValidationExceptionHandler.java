package com.example.customer.exception;

import java.util.Comparator;
import java.util.stream.Collectors;
import org.springframework.validation.BindingResult;

public class ValidationExceptionHandler {

    public String formatErrors(BindingResult bindingResult) {
        String errors = bindingResult.getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .distinct()
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.joining("; "));
        return errors.isBlank() ? "Request validation failed" : errors;
    }
}
