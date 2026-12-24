package com.example.customer.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.customer.dto.request.CustomerRequest;
import com.example.customer.dto.response.CustomerResponse;
import com.example.customer.exception.GlobalExceptionHandler;
import com.example.customer.filter.CorrelationIdFilter;
import com.example.customer.service.CustomerService;
import java.time.Clock;
import java.util.UUID;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@ExtendWith(MockitoExtension.class)
class CustomerControllerTest {

    @Mock
    private CustomerService customerService;

    @InjectMocks
    private CustomerController customerController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(customerController)
                .setControllerAdvice(new GlobalExceptionHandler(Clock.systemUTC()))
                .setValidator(validator)
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    void createCustomerReturnsCreatedResponseAndInvokesService() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        when(customerService.createCustomer(any(CustomerRequest.class)))
                .thenReturn(new CustomerResponse(customerId, "Mahesh", "mahesh@example.com",
                        "9876543210", merchantId, "ACTIVE", LocalDateTime.now(), LocalDateTime.now()));

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":"Mahesh","email":"mahesh@example.com","phoneNumber":"9876543210",
                                 "merchantId":"%s"}
                                """.formatted(merchantId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.customerName").value("Mahesh"))
                .andExpect(jsonPath("$.merchantId").value(merchantId.toString()))
                .andExpect(jsonPath("$.email").value("mahesh@example.com"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(header().exists("X-Correlation-ID"));

        verify(customerService).createCustomer(any(CustomerRequest.class));
    }

    @Test
    void createCustomerRejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":" ","email":"mahesh@example.com","phoneNumber":"9876543210",
                                 "merchantId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Customer name is required")));
    }

    @Test
    void createCustomerRejectsInvalidEmail() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":"Mahesh","email":"invalid","phoneNumber":"9876543210",
                                 "merchantId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Email must be a valid email address")));
    }

    @Test
    void createCustomerRejectsMissingPhoneNumber() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":"Mahesh","email":"mahesh@example.com","merchantId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Phone number is required")));
    }

    @Test
    void createCustomerRejectsInvalidPhoneNumber() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":"Mahesh","email":"mahesh@example.com","phoneNumber":"12",
                                 "merchantId":"%s"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Phone number must contain 8 to 15 digits")));
    }

    @Test
    void createCustomerRejectsMissingMerchantId() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":"Mahesh","email":"mahesh@example.com","phoneNumber":"9876543210"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Merchant ID is required")));
    }

    @Test
    void getCustomersReturnsCustomerDetailsForMerchant() throws Exception {
        UUID merchantId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(customerService.getCustomersByMerchantId(merchantId)).thenReturn(List.of(
                new CustomerResponse(customerId, "Mahesh", "mahesh@example.com",
                        "9876543210", merchantId, "ACTIVE", LocalDateTime.now(), LocalDateTime.now())));

        mockMvc.perform(get("/api/v1/customers").param("merchantId", merchantId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerId").value(customerId.toString()))
                .andExpect(jsonPath("$[0].merchantId").value(merchantId.toString()))
                .andExpect(jsonPath("$[0].email").value("mahesh@example.com"));
    }

    @Test
    void getCustomersRejectsInvalidMerchantId() throws Exception {
        mockMvc.perform(get("/api/v1/customers").param("merchantId", "not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getCustomersRejectsMissingMerchantId() throws Exception {
        mockMvc.perform(get("/api/v1/customers"))
                .andExpect(status().isBadRequest());
    }
}
