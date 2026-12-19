-- The printable copy preserves posted financial values and the evidence available at issue.
CREATE TABLE invoice_documents (
    invoice_id uuid PRIMARY KEY REFERENCES invoices(id),
    snapshot jsonb NOT NULL CHECK (jsonb_typeof(snapshot) = 'object'),
    captured_at timestamptz NOT NULL DEFAULT now()
);

CREATE FUNCTION invoice_document_snapshot(
    target uuid, issuer jsonb, terms_days integer, historical boolean
) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT jsonb_build_object(
        'templateVersion', 1, 'legacy', historical, 'issuer', issuer,
        'number', i.invoice_number, 'issueDate', i.issue_date, 'dueDate', i.due_date,
        'termsDays', terms_days, 'currency', 'EGP',
        'customer', jsonb_build_object(
            'id', i.customer_id,
            'name', CASE WHEN NOT historical THEN c.name END,
            'code', CASE WHEN NOT historical THEN c.code END,
            'address', CASE WHEN NOT historical THEN c.address END),
        'lines', COALESCE(lines.items, '[]'::jsonb),
        'subtotal', CASE WHEN lines.net = i.total_amount THEN (lines.net + lines.discount)::text END,
        'discountTotal', lines.discount::text,
        'total', i.total_amount::text,
        'lineAmountsReconcile', COALESCE(lines.net = i.total_amount, false)
    )
    FROM invoices i
    JOIN customers c ON c.id = i.customer_id
    CROSS JOIN LATERAL (
        SELECT jsonb_agg(jsonb_build_object(
            'productId', item.product_id,
            'sku', CASE WHEN NOT historical THEN p.sku END,
            'name', CASE WHEN NOT historical THEN p.name END,
            'description', CASE WHEN NOT historical THEN p.description END,
            'unit', CASE WHEN NOT historical THEN u.code END,
            'quantity', item.quantity::text, 'unitPrice', item.unit_price::text,
            'discount', item.discount_amount::text, 'total', item.line_total::text
        ) ORDER BY item.id) AS items,
        sum(item.line_total) AS net, sum(item.discount_amount) AS discount
        FROM invoice_items item
        LEFT JOIN products p ON p.id = item.product_id
        LEFT JOIN units u ON u.id = p.unit_id
        WHERE item.invoice_id = i.id
    ) lines
    WHERE i.id = target
$$;

-- Legacy branding and catalog/customer descriptions were never captured.
-- Freeze recorded invoice amounts only, without asserting today's master data was present at issue.
INSERT INTO invoice_documents(invoice_id, snapshot)
SELECT i.id, invoice_document_snapshot(i.id, NULL, NULL, true)
FROM invoices i
WHERE i.status IN ('ISSUED', 'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE')
    OR (i.status = 'VOID' AND EXISTS (
        SELECT 1 FROM audit_events a WHERE a.action = 'INVOICE_ISSUED'
        AND a.entity_type = 'INVOICE' AND a.entity_id = i.id::text
    ));

CREATE FUNCTION prevent_invoice_document_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Issued invoice documents are immutable' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER invoice_documents_immutable
    BEFORE UPDATE OR DELETE OR TRUNCATE ON invoice_documents
    FOR EACH STATEMENT EXECUTE FUNCTION prevent_invoice_document_mutation();
