package com.example.customer.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.customer.entity.Customer;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class CustomerRepositoryTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
    }

    @Autowired
    private CustomerRepository customerRepository;

    @Test
    void savesAndFindsCustomerByUuidAndEmail() {
        UUID id = UUID.randomUUID();
        UUID merchantId = UUID.randomUUID();
        Customer saved = customerRepository.saveAndFlush(
                new Customer(id, "Mahesh", "mahesh@example.com", "9876543210", merchantId));

        assertEquals(id, customerRepository.findById(id).orElseThrow().getCustomerId());
        assertEquals(saved.getCustomerId(),
                customerRepository.findByEmailIgnoreCase("MAHESH@example.com").orElseThrow().getCustomerId());
        assertEquals(Customer.CustomerStatus.ACTIVE, saved.getStatus());
        assertEquals(merchantId, customerRepository.findAllByMerchantIdOrderByCreatedAtAsc(merchantId)
                .get(0).getMerchantId());
    }

    @Test
    void enforcesUniqueEmailConstraint() {
        customerRepository.saveAndFlush(
                new Customer(UUID.randomUUID(), "First", "duplicate@example.com", "9876543210", UUID.randomUUID()));
        customerRepository.save(new Customer(UUID.randomUUID(), "Second", "duplicate@example.com", "9876543211",
                UUID.randomUUID()));

        assertThrows(DataIntegrityViolationException.class, () -> customerRepository.flush());
    }
}
