ALTER TABLE inventory_reorder_levels ADD COLUMN target_quantity numeric(16,3)
    CHECK (target_quantity IS NULL OR target_quantity >= reorder_level);
