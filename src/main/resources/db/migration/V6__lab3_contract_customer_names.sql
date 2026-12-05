SET LOCAL lock_timeout = '2s';
LOCK TABLE customers IN ACCESS EXCLUSIVE MODE;

DROP TRIGGER customers_sync_names ON customers;
DROP FUNCTION sync_customer_names();

-- The validated checks let PostgreSQL set NOT NULL without scanning the table.
ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL;

ALTER TABLE customers
    DROP CONSTRAINT customers_first_name_present,
    DROP CONSTRAINT customers_last_name_present,
    DROP COLUMN full_name;
