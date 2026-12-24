package com.example.customer.service.impl;

import com.example.customer.dto.request.CustomerRequest;
import com.example.customer.dto.response.CustomerResponse;
import com.example.customer.entity.Customer;
import com.example.customer.exception.CustomerServiceUnavailableException;
import com.example.customer.exception.DuplicateCustomerException;
import com.example.customer.repository.CustomerRepository;
import com.example.customer.service.CustomerService;
import com.example.customer.util.UuidGenerator;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.Locale;
import java.util.List;
import java.util.UUID;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerServiceImpl implements CustomerService {

    private static final Logger LOGGER = LogManager.getLogger(CustomerServiceImpl.class);

    private final CustomerRepository customerRepository;
    private final UuidGenerator uuidGenerator;

    public CustomerServiceImpl(CustomerRepository customerRepository, UuidGenerator uuidGenerator) {
        this.customerRepository = customerRepository;
        this.uuidGenerator = uuidGenerator;
    }

    @Override
    @CircuitBreaker(name = "customerDatabase", fallbackMethod = "createCustomerFallback")
    @Retry(name = "customerDatabase")
    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (customerRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateCustomerException("A customer with this email address already exists");
        }

        Customer customer = new Customer(
                uuidGenerator.generate(),
                request.customerName().trim(),
                normalizedEmail,
                request.phoneNumber().trim(),
                request.merchantId());

        Customer savedCustomer = customerRepository.saveAndFlush(customer);
        LOGGER.info("Customer registered successfully");
        return toResponse(savedCustomer);
    }

    @Override
    @CircuitBreaker(name = "customerDatabase", fallbackMethod = "getCustomersByMerchantIdFallback")
    @Retry(name = "customerDatabase")
    @Transactional(readOnly = true)
    public List<CustomerResponse> getCustomersByMerchantId(UUID merchantId) {
        return customerRepository.findAllByMerchantIdOrderByCreatedAtAsc(merchantId).stream()
                .map(this::toResponse)
                .toList();
    }

    public CustomerResponse createCustomerFallback(CustomerRequest request, Throwable cause) {
        throw unavailableOrPropagate(cause, "Customer registration unavailable; database resilience fallback invoked");
    }

    public List<CustomerResponse> getCustomersByMerchantIdFallback(UUID merchantId, Throwable cause) {
        throw unavailableOrPropagate(cause, "Customer lookup unavailable; database resilience fallback invoked");
    }

    private CustomerServiceUnavailableException unavailableOrPropagate(Throwable cause, String logMessage) {
        if (cause instanceof DataIntegrityViolationException integrityException) {
            throw integrityException;
        }
        if (!(cause instanceof DataAccessException) && !(cause instanceof CallNotPermittedException)) {
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Unexpected checked exception from resilience fallback", cause);
        }

        LOGGER.error(logMessage, cause);
        return new CustomerServiceUnavailableException("Customer service is temporarily unavailable", cause);
    }

    private CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getCustomerId(),
                customer.getCustomerName(),
                customer.getEmail(),
                customer.getPhoneNumber(),
                customer.getMerchantId(),
                customer.getStatus().name(),
                customer.getCreatedAt(),
                customer.getUpdatedAt());
    }
}
