ALTER TABLE vehicles ADD COLUMN volume_capacity_m3 numeric(14,3) CHECK (volume_capacity_m3 > 0);
ALTER TABLE products ADD COLUMN dispatch_dimensions_verified boolean NOT NULL DEFAULT false;
ALTER TABLE products ADD CONSTRAINT ck_verified_dispatch_dimensions CHECK (
    NOT dispatch_dimensions_verified OR (weight IS NOT NULL AND weight > 0 AND volume IS NOT NULL AND volume > 0)
);
ALTER TABLE delivery_stops ADD COLUMN load_volume_m3 numeric CHECK (load_volume_m3 > 0);
