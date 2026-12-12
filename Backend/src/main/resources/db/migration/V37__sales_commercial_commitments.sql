CREATE TABLE sales_credit_exception_requests (
    id uuid PRIMARY KEY,
    sales_order_id uuid NOT NULL REFERENCES sales_orders(id),
    customer_id uuid NOT NULL REFERENCES customers(id),
    order_version bigint NOT NULL CHECK (order_version >= 0),
    commercial_amount numeric(14,2) NOT NULL CHECK (commercial_amount >= 0),
    projected_exposure numeric(14,2) NOT NULL CHECK (projected_exposure >= 0),
    approved_excess numeric(14,2) NOT NULL CHECK (approved_excess > 0 AND approved_excess <= projected_exposure),
    reason text NOT NULL CHECK (btrim(reason) <> ''),
    expires_at timestamptz NOT NULL DEFAULT (clock_timestamp() + interval '24 hours')
);

CREATE INDEX ix_sales_credit_exception_order ON sales_credit_exception_requests(sales_order_id);

CREATE TABLE sales_commercial_commitments (
    sales_order_id uuid PRIMARY KEY REFERENCES sales_orders(id),
    order_version bigint NOT NULL CHECK (order_version >= 0),
    terms_days integer NOT NULL CHECK (terms_days >= 0),
    payment_id uuid REFERENCES payments(id),
    prepaid_amount numeric(14,2) NOT NULL CHECK (prepaid_amount >= 0),
    credit_exception_id uuid UNIQUE REFERENCES sales_credit_exception_requests(id),
    command_id uuid UNIQUE,
    requested_version bigint,
    CHECK ((payment_id IS NULL) = (prepaid_amount = 0)),
    CHECK (payment_id IS NULL OR credit_exception_id IS NULL)
);

CREATE INDEX ix_sales_commercial_commitment_payment ON sales_commercial_commitments(payment_id)
    WHERE payment_id IS NOT NULL;
