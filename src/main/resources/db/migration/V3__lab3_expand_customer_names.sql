SET LOCAL lock_timeout = '2s';

ALTER TABLE customers
    ADD COLUMN first_name VARCHAR(255),
    ADD COLUMN last_name VARCHAR(255);

-- Keep the original API spelling. The first space splits the name if
-- something follows it. A single component uses an empty last_name.
CREATE FUNCTION customer_name_parts(full_name TEXT) RETURNS TEXT[]
LANGUAGE SQL IMMUTABLE STRICT PARALLEL SAFE
AS $$
    SELECT CASE
        WHEN separator BETWEEN 1 AND length(full_name) - 1
            THEN ARRAY[left(full_name, separator - 1), substr(full_name, separator + 1)]
        ELSE ARRAY[full_name, '']
    END
    FROM (SELECT strpos(full_name, ' ') AS separator) AS split
$$;

CREATE FUNCTION sync_customer_names() RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    parts TEXT[];
BEGIN
    IF NEW.first_name IS NULL OR NEW.last_name IS NULL
        OR (TG_OP = 'UPDATE' AND NEW.full_name IS DISTINCT FROM OLD.full_name) THEN
        parts := customer_name_parts(NEW.full_name);
        NEW.first_name := parts[1];
        NEW.last_name := parts[2];
    ELSE
        NEW.full_name := NEW.first_name
            || CASE WHEN NEW.last_name = '' THEN '' ELSE ' ' || NEW.last_name END;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER customers_sync_names
    BEFORE INSERT OR UPDATE ON customers
    FOR EACH ROW EXECUTE FUNCTION sync_customer_names();

ALTER TABLE customers
    ADD CONSTRAINT customers_first_name_present CHECK (first_name IS NOT NULL) NOT VALID,
    ADD CONSTRAINT customers_last_name_present CHECK (last_name IS NOT NULL) NOT VALID;
