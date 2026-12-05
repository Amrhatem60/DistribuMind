-- Standalone starter migration for Catalog only.
-- If the team already has a shared V1__init.sql, merge these tables into that V1
-- instead of running two V1 migrations in the same application.
CREATE TABLE units (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code varchar(30) NOT NULL UNIQUE,
  name varchar(80) NOT NULL,
  allows_decimal boolean NOT NULL DEFAULT false
);
CREATE TABLE categories (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name varchar(100) NOT NULL,
  description varchar(500),
  parent_id uuid REFERENCES categories(id) ON DELETE RESTRICT,
  active boolean NOT NULL DEFAULT true
);
CREATE INDEX ix_categories_parent ON categories(parent_id);
CREATE TABLE products (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name varchar(150) NOT NULL,
  sku varchar(60) NOT NULL UNIQUE,
  description varchar(1000),
  category_id uuid NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
  unit_id uuid NOT NULL REFERENCES units(id) ON DELETE RESTRICT,
  status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  weight numeric(12,3) CHECK (weight IS NULL OR weight >= 0),
  volume numeric(12,3) CHECK (volume IS NULL OR volume >= 0)
);
CREATE INDEX ix_products_name ON products(name);
