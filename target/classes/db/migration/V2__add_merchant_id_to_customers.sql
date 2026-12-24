ALTER TABLE customers
    ADD COLUMN merchant_id UUID;

CREATE INDEX idx_customers_merchant_id ON customers (merchant_id);
