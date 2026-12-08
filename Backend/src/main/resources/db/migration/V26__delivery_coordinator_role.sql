INSERT INTO roles (name) VALUES ('DELIVERY_COORDINATOR') ON CONFLICT (name) DO NOTHING;

CREATE INDEX ix_delivery_plans_driver_order
    ON delivery_plans(driver_user_id, planned_date DESC, created_at DESC, id);
