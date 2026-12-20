-- A separate authority record preserves the actor/site provenance of privileged warehouse commands.
-- It is not a primary or member assignment and cannot grant warehouse-scoped access.
ALTER TABLE warehouse_assignments DROP CONSTRAINT warehouse_assignments_kind_check;
ALTER TABLE warehouse_assignments ADD CONSTRAINT warehouse_assignments_kind_check
    CHECK (kind IN ('PRIMARY_MANAGER','MEMBER','SUPER_ADMIN_ACCESS'));

CREATE OR REPLACE VIEW current_warehouse_assignments AS
SELECT a.warehouse_id, a.user_id, a.kind
FROM warehouse_assignments a
JOIN users u ON u.id = a.user_id AND u.is_active
WHERE a.kind IN ('PRIMARY_MANAGER','MEMBER')
  AND a.ends_at IS NULL AND a.starts_at <= clock_timestamp()
  AND EXISTS (
      SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
      WHERE ur.user_id = u.id
        AND (r.name = 'WAREHOUSE'
          OR (a.kind = 'MEMBER' AND r.name IN ('PURCHASING', 'DELIVERY_COORDINATOR')))
  );
