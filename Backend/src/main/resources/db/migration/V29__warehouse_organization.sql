ALTER TABLE warehouses
    ADD COLUMN operational_active boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_warehouse_operational_active CHECK (NOT operational_active OR active);

CREATE TABLE warehouse_assignments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    warehouse_id uuid NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    kind varchar(20) NOT NULL CHECK (kind IN ('PRIMARY_MANAGER', 'MEMBER')),
    starts_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    assigned_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    assignment_reason varchar(500) NOT NULL CHECK (btrim(assignment_reason) <> ''),
    ends_at timestamptz,
    ended_by uuid REFERENCES users(id) ON DELETE RESTRICT,
    end_reason varchar(500),
    CHECK (
        (ends_at IS NULL AND ended_by IS NULL AND end_reason IS NULL)
        OR (ends_at IS NOT NULL AND ends_at >= starts_at AND ended_by IS NOT NULL
            AND end_reason IS NOT NULL AND btrim(end_reason) <> '')
    )
);

CREATE UNIQUE INDEX ux_warehouse_current_primary
    ON warehouse_assignments(warehouse_id) WHERE kind = 'PRIMARY_MANAGER' AND ends_at IS NULL;
CREATE UNIQUE INDEX ux_warehouse_current_membership
    ON warehouse_assignments(warehouse_id, user_id, kind) WHERE ends_at IS NULL;
CREATE INDEX ix_warehouse_assignment_history ON warehouse_assignments(warehouse_id, starts_at DESC);
CREATE INDEX ix_warehouse_assignment_user ON warehouse_assignments(user_id, warehouse_id) WHERE ends_at IS NULL;

CREATE VIEW current_warehouse_assignments AS
SELECT a.warehouse_id, a.user_id, a.kind
FROM warehouse_assignments a
JOIN users u ON u.id = a.user_id AND u.is_active
WHERE a.ends_at IS NULL AND a.starts_at <= clock_timestamp()
  AND EXISTS (
      SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
      WHERE ur.user_id = u.id
        AND (r.name = 'WAREHOUSE'
          OR (a.kind = 'MEMBER' AND r.name IN ('PURCHASING', 'DELIVERY_COORDINATOR')))
  );

CREATE FUNCTION check_warehouse_primary_presence() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    site uuid;
BEGIN
    IF TG_TABLE_NAME = 'warehouses' THEN
        site := NEW.id;
    ELSIF TG_OP = 'DELETE' THEN
        site := OLD.warehouse_id;
    ELSE
        site := NEW.warehouse_id;
    END IF;
    IF EXISTS (SELECT 1 FROM warehouses WHERE id = site AND operational_active)
       AND NOT EXISTS (
           SELECT 1 FROM current_warehouse_assignments
           WHERE warehouse_id = site AND kind = 'PRIMARY_MANAGER'
       ) THEN
        RAISE EXCEPTION 'An operational warehouse requires a current primary manager'
            USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER warehouse_primary_on_activation
    AFTER INSERT OR UPDATE ON warehouses DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_warehouse_primary_presence();
CREATE CONSTRAINT TRIGGER warehouse_primary_on_assignment
    AFTER INSERT OR UPDATE OR DELETE ON warehouse_assignments DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_warehouse_primary_presence();

CREATE FUNCTION check_warehouse_primary_eligibility() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    account uuid;
BEGIN
    IF TG_TABLE_NAME = 'users' THEN
        account := NEW.id;
    ELSIF TG_OP = 'DELETE' THEN
        account := OLD.user_id;
    ELSE
        account := NEW.user_id;
    END IF;
    IF EXISTS (
        SELECT 1 FROM warehouse_assignments
        WHERE user_id = account AND kind = 'PRIMARY_MANAGER' AND ends_at IS NULL
    ) AND NOT EXISTS (
        SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id = u.id
        JOIN roles r ON r.id = ur.role_id
        WHERE u.id = account AND u.is_active AND r.name = 'WAREHOUSE'
    ) THEN
        RAISE EXCEPTION 'Reassign or revoke primary warehouse management before removing eligibility'
            USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER warehouse_primary_assignment_eligibility
    AFTER INSERT OR UPDATE ON warehouse_assignments DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_warehouse_primary_eligibility();
CREATE CONSTRAINT TRIGGER warehouse_primary_user_eligibility
    AFTER UPDATE ON users DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_warehouse_primary_eligibility();
CREATE CONSTRAINT TRIGGER warehouse_primary_role_eligibility
    AFTER DELETE OR UPDATE ON user_roles DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_warehouse_primary_eligibility();
