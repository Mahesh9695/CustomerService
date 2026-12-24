CREATE TABLE customers
(
    customer_id  UUID         NOT NULL,
    customer_name VARCHAR(150) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    phone_number  VARCHAR(15)  NOT NULL,
    status        VARCHAR(30)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL,
    CONSTRAINT pk_customers PRIMARY KEY (customer_id),
    CONSTRAINT uk_customers_email UNIQUE (email),
    CONSTRAINT ck_customers_status CHECK (status IN ('ACTIVE'))
);

CREATE INDEX idx_customers_customer_name ON customers (customer_name);
