-- Codes of deleted links. A new link with one of them would receive the visits to the old one.
CREATE TABLE retired_codes (
    code VARCHAR(50) PRIMARY KEY,
    retired_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE FUNCTION retire_resource_code()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO retired_codes (code, retired_at) VALUES (OLD.code, now()) ON CONFLICT (code) DO NOTHING;

    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER resources_retire_code
AFTER DELETE ON resources
FOR EACH ROW
EXECUTE FUNCTION retire_resource_code();

-- Fails as the UNIQUE constraint of resources.code does, so the application handles both as the same collision.
CREATE FUNCTION prevent_retired_code()
RETURNS TRIGGER AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM retired_codes WHERE code = NEW.code) THEN
        RAISE EXCEPTION 'The code belonged to a deleted link and violates "resources_code_key"'
            USING ERRCODE = 'unique_violation', CONSTRAINT = 'resources_code_key';
    END IF;

    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

-- AFTER, and not BEFORE: an insert that waited for a concurrent delete of the same code must see it retired.
CREATE TRIGGER resources_prevent_retired_code
AFTER INSERT OR UPDATE OF code ON resources
FOR EACH ROW
EXECUTE FUNCTION prevent_retired_code();
