ALTER TABLE sales_order_items ADD COLUMN price_list_id uuid REFERENCES price_lists(id) ON DELETE RESTRICT;
