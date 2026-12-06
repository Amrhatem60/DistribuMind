ALTER TABLE delivery_plans ADD COLUMN dispatched_at timestamptz;
ALTER TABLE delivery_plans ADD COLUMN completed_at timestamptz;
ALTER TABLE delivery_stops ADD COLUMN failed_at timestamptz;
ALTER TABLE delivery_stops ADD COLUMN proof_reference varchar(180);
ALTER TABLE delivery_stops ADD COLUMN load_weight_kg numeric(21,6);

CREATE INDEX ix_delivery_plan_vehicle_date_status ON delivery_plans(vehicle_id, planned_date, status);
CREATE INDEX ix_delivery_stop_sales_order ON delivery_stops(sales_order_id);
