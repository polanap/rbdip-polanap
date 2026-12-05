-- On a live database, build this index concurrently before applying V5.
CREATE UNIQUE INDEX IF NOT EXISTS customers_name_contact_uidx
    ON customers (first_name, last_name, address, phone) NULLS NOT DISTINCT;

DO $$
BEGIN
    IF NOT (SELECT indisvalid FROM pg_index WHERE indexrelid = 'customers_name_contact_uidx'::regclass) THEN
        RAISE EXCEPTION 'customers_name_contact_uidx is invalid';
    END IF;
END
$$;
