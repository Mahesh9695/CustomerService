package com.example.customer.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

import com.example.customer.dto.request.CustomerRequest;
import com.example.customer.dto.response.CustomerResponse;
import com.example.customer.entity.Customer;
import com.example.customer.exception.CustomerServiceUnavailableException;
import com.example.customer.exception.DuplicateCustomerException;
import com.example.customer.repository.CustomerRepository;
import com.example.customer.service.impl.CustomerServiceImpl;
import com.example.customer.util.UuidGenerator;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessResourceException;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private UuidGenerator uuidGenerator;

    @InjectMocks
    private CustomerServiceImpl customerService;

    private UUID customerId;
    private UUID merchantId;

    @BeforeEach
    void setUp() {
        customerId = UUID.randomUUID();
        merchantId = UUID.randomUUID();
    }

    @Test
    void createCustomerGeneratesIdDefaultsStatusAndPersistsMappedCustomer() {
        CustomerRequest request = new CustomerRequest(" Mahesh ", "MAHESH@example.com ", "9876543210", merchantId);
        when(customerRepository.existsByEmailIgnoreCase("mahesh@example.com")).thenReturn(false);
        when(uuidGenerator.generate()).thenReturn(customerId);
        when(customerRepository.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse response = customerService.createCustomer(request);

        assertEquals(customerId, response.customerId());
        assertEquals("Mahesh", response.customerName());
        assertEquals("ACTIVE", response.status());
        assertEquals(merchantId, response.merchantId());
        verify(uuidGenerator).generate();
        verify(customerRepository).saveAndFlush(any(Customer.class));
    }

    @Test
    void createCustomerRejectsDuplicateEmailBeforeGeneratingId() {
        when(customerRepository.existsByEmailIgnoreCase("mahesh@example.com")).thenReturn(true);

        assertThrows(DuplicateCustomerException.class, () ->
                customerService.createCustomer(
                        new CustomerRequest("Mahesh", "mahesh@example.com", "9876543210", merchantId)));
    }

    @Test
    void createCustomerPropagatesRepositoryConstraintFailure() {
        when(customerRepository.existsByEmailIgnoreCase("mahesh@example.com")).thenReturn(false);
        when(uuidGenerator.generate()).thenReturn(customerId);
        when(customerRepository.saveAndFlush(any(Customer.class)))
                .thenThrow(new DataIntegrityViolationException("database constraint"));

        assertThrows(DataIntegrityViolationException.class, () ->
                customerService.createCustomer(
                        new CustomerRequest("Mahesh", "mahesh@example.com", "9876543210", merchantId)));
    }

    @Test
    void getCustomersByMerchantReturnsFullMappedCustomerDetails() {
        Customer customer = new Customer(customerId, "Mahesh", "mahesh@example.com", "9876543210", merchantId);
        when(customerRepository.findAllByMerchantIdOrderByCreatedAtAsc(merchantId))
                .thenReturn(List.of(customer));

        List<CustomerResponse> result = customerService.getCustomersByMerchantId(merchantId);

        assertEquals(1, result.size());
        assertEquals(customerId, result.get(0).customerId());
        assertEquals(merchantId, result.get(0).merchantId());
        assertEquals("Mahesh", result.get(0).customerName());
        assertEquals("mahesh@example.com", result.get(0).email());
        assertEquals("9876543210", result.get(0).phoneNumber());
        assertEquals("ACTIVE", result.get(0).status());
        verify(customerRepository, times(1)).findAllByMerchantIdOrderByCreatedAtAsc(merchantId);
    }

    @Test
    void registrationFallbackFailsExplicitlyInsteadOfReturningSuccess() {
        TransientDataAccessResourceException cause =
                new TransientDataAccessResourceException("database unavailable");
        CustomerRequest request = new CustomerRequest("Mahesh", "mahesh@example.com", "9876543210", merchantId);

        CustomerServiceUnavailableException exception = assertThrows(
                CustomerServiceUnavailableException.class,
                () -> customerService.createCustomerFallback(request, cause));

        assertEquals("Customer service is temporarily unavailable", exception.getMessage());
        assertEquals(cause, exception.getCause());
    }

    @Test
    void lookupFallbackFailsExplicitlyInsteadOfReturningAnEmptyList() {
        TransientDataAccessResourceException cause =
                new TransientDataAccessResourceException("database unavailable");

        CustomerServiceUnavailableException exception = assertThrows(
                CustomerServiceUnavailableException.class,
                () -> customerService.getCustomersByMerchantIdFallback(merchantId, cause));

        assertEquals("Customer service is temporarily unavailable", exception.getMessage());
        assertEquals(cause, exception.getCause());
    }

    @Test
    void fallbackDoesNotConvertDatabaseConstraintConflictsToServiceUnavailable() {
        DataIntegrityViolationException cause = new DataIntegrityViolationException("unique email constraint");
        CustomerRequest request = new CustomerRequest("Mahesh", "mahesh@example.com", "9876543210", merchantId);

        assertEquals(cause, assertThrows(DataIntegrityViolationException.class,
                () -> customerService.createCustomerFallback(request, cause)));
    }

    @Test
    void fallbackDoesNotConvertBusinessErrorsToServiceUnavailable() {
        DuplicateCustomerException cause = new DuplicateCustomerException("Duplicate email");
        CustomerRequest request = new CustomerRequest("Mahesh", "mahesh@example.com", "9876543210", merchantId);

        assertEquals(cause, assertThrows(DuplicateCustomerException.class,
                () -> customerService.createCustomerFallback(request, cause)));
    }
}
