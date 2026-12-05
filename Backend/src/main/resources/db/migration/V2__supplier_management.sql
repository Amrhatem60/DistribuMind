CREATE TABLE suppliers (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name varchar(160) NOT NULL,
  contact_person varchar(120),
  email varchar(160),
  phone varchar(40),
  address varchar(500),
  tax_number varchar(80) UNIQUE,
  active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_suppliers_name ON suppliers(name);
CREATE INDEX ix_suppliers_active ON suppliers(active);
