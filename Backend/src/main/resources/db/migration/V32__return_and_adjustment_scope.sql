ALTER TABLE returns ADD COLUMN requested_by uuid REFERENCES users(id);
CREATE VIEW invoice_receiving_sites AS
SELECT DISTINCT i.invoice_id,f.warehouse_id
FROM invoice_items i JOIN fulfilment_items fi ON fi.id=i.fulfilment_item_id JOIN fulfilments f ON f.id=fi.fulfilment_id;

CREATE VIEW return_warehouse_sites AS
SELECT r.id AS return_id,s.warehouse_id FROM returns r JOIN invoice_receiving_sites s ON s.invoice_id=r.invoice_id
UNION SELECT i.return_id,i.restock_warehouse_id FROM return_items i WHERE i.restock_warehouse_id IS NOT NULL;
