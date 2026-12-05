CREATE TABLE customers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(30) NOT NULL UNIQUE,
    name varchar(180) NOT NULL,
    contact_name varchar(150),
    phone varchar(30),
    email varchar(180),
    address text,
    credit_limit numeric(14,2) NOT NULL DEFAULT 0 CHECK (credit_limit >= 0),
    payment_terms_days int NOT NULL DEFAULT 30 CHECK (payment_terms_days >= 0),
    sales_rep_id uuid REFERENCES users(id) ON DELETE SET NULL,
    is_active boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE price_lists (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(150) NOT NULL,
    currency_code char(3) NOT NULL DEFAULT 'EGP',
    valid_from date,
    valid_to date,
    is_active boolean NOT NULL DEFAULT true,
    customer_id uuid REFERENCES customers(id) ON DELETE RESTRICT
);

CREATE TABLE price_list_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    price_list_id uuid NOT NULL REFERENCES price_lists(id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    min_qty numeric(14,3) NOT NULL DEFAULT 0 CHECK (min_qty >= 0),
    unit_price numeric(14,2) NOT NULL CHECK (unit_price >= 0),
    UNIQUE(price_list_id, product_id, min_qty)
);

CREATE TABLE sales_orders (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number varchar(30) NOT NULL UNIQUE,
    customer_id uuid NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    sales_rep_id uuid REFERENCES users(id) ON DELETE SET NULL,
    warehouse_id uuid REFERENCES warehouses(id) ON DELETE RESTRICT,
    order_date date NOT NULL,
    required_date date,
    payment_type varchar(10) NOT NULL DEFAULT 'CREDIT' CHECK (payment_type IN ('CASH','CREDIT')),
    status varchar(30) NOT NULL DEFAULT 'DRAFT',
    subtotal numeric(14,2) NOT NULL DEFAULT 0,
    discount_total numeric(14,2) NOT NULL DEFAULT 0,
    total_amount numeric(14,2) NOT NULL DEFAULT 0,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE sales_order_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    sales_order_id uuid NOT NULL REFERENCES sales_orders(id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity numeric(14,3) NOT NULL CHECK (quantity > 0),
    unit_price numeric(14,2) NOT NULL CHECK (unit_price >= 0),
    discount numeric(14,2) NOT NULL DEFAULT 0 CHECK (discount >= 0),
    line_total numeric(14,2) NOT NULL,
    reserved_qty numeric(14,3) NOT NULL DEFAULT 0 CHECK (reserved_qty >= 0),
    fulfilled_qty numeric(14,3) NOT NULL DEFAULT 0 CHECK (fulfilled_qty >= 0),
    invoiced_qty numeric(14,3) NOT NULL DEFAULT 0 CHECK (invoiced_qty >= 0),
    returned_qty numeric(14,3) NOT NULL DEFAULT 0 CHECK (returned_qty >= 0),
    unit_cost_snapshot numeric(14,4),
    CONSTRAINT ck_sales_order_quantities CHECK (
        fulfilled_qty <= quantity AND
        invoiced_qty <= fulfilled_qty AND
        returned_qty <= fulfilled_qty
    )
);

CREATE TABLE fulfilments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    fulfilment_number varchar(30) NOT NULL UNIQUE,
    sales_order_id uuid NOT NULL REFERENCES sales_orders(id) ON DELETE RESTRICT,
    warehouse_id uuid NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    status varchar(30) NOT NULL DEFAULT 'DRAFT',
    fulfilled_at timestamptz,
    fulfilled_by uuid REFERENCES users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE fulfilment_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    fulfilment_id uuid NOT NULL REFERENCES fulfilments(id) ON DELETE CASCADE,
    sales_order_item_id uuid NOT NULL REFERENCES sales_order_items(id) ON DELETE RESTRICT,
    product_id uuid NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity numeric(14,3) NOT NULL CHECK (quantity > 0),
    unit_cost numeric(14,4) NOT NULL CHECK (unit_cost >= 0)
);

CREATE TABLE invoices (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number varchar(30) NOT NULL UNIQUE,
    customer_id uuid NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    sales_order_id uuid REFERENCES sales_orders(id) ON DELETE RESTRICT,
    issue_date date NOT NULL,
    due_date date NOT NULL,
    total_amount numeric(14,2) NOT NULL CHECK (total_amount >= 0),
    amount_paid numeric(14,2) NOT NULL DEFAULT 0 CHECK (amount_paid >= 0),
    status varchar(30) NOT NULL DEFAULT 'DRAFT',
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE invoice_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    fulfilment_item_id uuid REFERENCES fulfilment_items(id) ON DELETE RESTRICT,
    product_id uuid NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity numeric(14,3) NOT NULL CHECK (quantity > 0),
    unit_price numeric(14,2) NOT NULL CHECK (unit_price >= 0),
    line_total numeric(14,2) NOT NULL
);

CREATE TABLE payments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_number varchar(30) NOT NULL UNIQUE,
    customer_id uuid NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    payment_date date NOT NULL,
    amount numeric(14,2) NOT NULL CHECK (amount > 0),
    method varchar(30),
    reference varchar(100),
    status varchar(30) NOT NULL DEFAULT 'RECORDED',
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE payment_allocations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id uuid NOT NULL REFERENCES payments(id) ON DELETE RESTRICT,
    invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
    allocated_amount numeric(14,2) NOT NULL CHECK (allocated_amount > 0),
    UNIQUE(payment_id, invoice_id)
);

CREATE TABLE credit_overrides (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id uuid NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    sales_order_id uuid REFERENCES sales_orders(id) ON DELETE RESTRICT,
    approved_by uuid NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    previous_limit numeric(14,2) NOT NULL,
    override_limit numeric(14,2) NOT NULL CHECK (override_limit >= 0),
    reason varchar(1000) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE vehicles (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    registration_number varchar(30) NOT NULL UNIQUE,
    capacity numeric(14,3) NOT NULL CHECK (capacity > 0),
    capacity_unit varchar(20) NOT NULL,
    is_active boolean NOT NULL DEFAULT true
);

CREATE TABLE delivery_plans (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_number varchar(30) NOT NULL UNIQUE,
    planned_date date NOT NULL,
    vehicle_id uuid REFERENCES vehicles(id) ON DELETE RESTRICT,
    driver_user_id uuid REFERENCES users(id) ON DELETE SET NULL,
    status varchar(30) NOT NULL DEFAULT 'DRAFT',
    delivery_cost numeric(14,2) CHECK (delivery_cost >= 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE delivery_stops (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id uuid NOT NULL REFERENCES delivery_plans(id) ON DELETE CASCADE,
    sales_order_id uuid NOT NULL REFERENCES sales_orders(id) ON DELETE RESTRICT,
    fulfilment_id uuid REFERENCES fulfilments(id) ON DELETE RESTRICT,
    stop_sequence int NOT NULL CHECK (stop_sequence >= 1),
    address_snapshot text,
    status varchar(30) NOT NULL DEFAULT 'PENDING',
    delivered_at timestamptz,
    UNIQUE(plan_id, stop_sequence)
);

CREATE TABLE returns (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    return_number varchar(30) NOT NULL UNIQUE,
    customer_id uuid NOT NULL REFERENCES customers(id) ON DELETE RESTRICT,
    sales_order_id uuid NOT NULL REFERENCES sales_orders(id) ON DELETE RESTRICT,
    invoice_id uuid REFERENCES invoices(id) ON DELETE RESTRICT,
    status varchar(30) NOT NULL DEFAULT 'REQUESTED',
    reason text,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE return_items (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    return_id uuid NOT NULL REFERENCES returns(id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    sales_order_item_id uuid NOT NULL REFERENCES sales_order_items(id) ON DELETE RESTRICT,
    quantity numeric(14,3) NOT NULL CHECK (quantity > 0),
    disposition varchar(30) NOT NULL CHECK (disposition IN ('RESTOCKABLE','DAMAGED','REJECTED')),
    restock_warehouse_id uuid REFERENCES warehouses(id) ON DELETE RESTRICT,
    reason text
);

CREATE TABLE credit_notes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    credit_note_number varchar(30) NOT NULL UNIQUE,
    invoice_id uuid NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
    return_id uuid REFERENCES returns(id) ON DELETE RESTRICT,
    amount numeric(14,2) NOT NULL CHECK (amount >= 0),
    status varchar(30) NOT NULL DEFAULT 'APPROVED'
);

CREATE TABLE demand_plans (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    from_date date NOT NULL,
    to_date date NOT NULL,
    coverage_days int NOT NULL CHECK (coverage_days BETWEEN 1 AND 365),
    warehouse_id uuid REFERENCES warehouses(id) ON DELETE RESTRICT,
    method varchar(100) NOT NULL,
    snapshot_json jsonb,
    created_by uuid REFERENCES users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE scenarios (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(180) NOT NULL,
    scenario_type varchar(100) NOT NULL,
    baseline_period varchar(100),
    snapshot_at timestamptz NOT NULL DEFAULT now(),
    inputs_json jsonb NOT NULL,
    status varchar(30) NOT NULL DEFAULT 'DRAFT',
    ai_summary text,
    created_by uuid REFERENCES users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE scenario_results (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    scenario_id uuid NOT NULL REFERENCES scenarios(id) ON DELETE CASCADE,
    metric_name varchar(100) NOT NULL,
    baseline_value numeric(18,4),
    scenario_value numeric(18,4),
    absolute_delta numeric(18,4),
    percentage_delta numeric(18,4),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE system_settings (
    key varchar(100) PRIMARY KEY,
    value varchar(500) NOT NULL,
    updated_by uuid REFERENCES users(id) ON DELETE SET NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE idempotency_keys (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operation varchar(100) NOT NULL,
    request_hash varchar(128) NOT NULL,
    response_json jsonb,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(operation, request_hash)
);

ALTER TABLE stock_balances
    ADD COLUMN IF NOT EXISTS avg_cost numeric(14,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0;

ALTER TABLE stock_movements
    ADD COLUMN IF NOT EXISTS unit_cost numeric(14,4),
    ADD COLUMN IF NOT EXISTS reason text;

ALTER TABLE stock_transfers
    ADD COLUMN IF NOT EXISTS dispatched_at timestamptz,
    ADD COLUMN IF NOT EXISTS received_at timestamptz,
    ADD COLUMN IF NOT EXISTS dispatched_by uuid REFERENCES users(id),
    ADD COLUMN IF NOT EXISTS received_by uuid REFERENCES users(id);
