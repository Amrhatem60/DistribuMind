
-- =========================================================
-- DistribuMind
-- V9: Catalog Integrity Constraints
-- PostgreSQL
-- =========================================================

-- ---------------------------------------------------------
-- 1. Detect existing duplicate data before creating indexes
-- ---------------------------------------------------------

DO $$
BEGIN

    IF EXISTS (
        SELECT 1
        FROM units
        GROUP BY LOWER(code)
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Duplicate unit codes found (case-insensitive). Resolve them before V9.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM products
        GROUP BY LOWER(sku)
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Duplicate product SKUs found (case-insensitive). Resolve them before V9.';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM categories
        GROUP BY
            LOWER(name),
            COALESCE(
                parent_id,
                '00000000-0000-0000-0000-000000000000'::UUID
            )
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Duplicate category names found under the same parent. Resolve them before V9.';
    END IF;

END $$;


-- ---------------------------------------------------------
-- 2. Case-insensitive unique unit codes
-- ---------------------------------------------------------

CREATE UNIQUE INDEX ux_units_code_ci
ON units (LOWER(code));


-- ---------------------------------------------------------
-- 3. Case-insensitive unique product SKUs
-- ---------------------------------------------------------

CREATE UNIQUE INDEX ux_products_sku_ci
ON products (LOWER(sku));


-- ---------------------------------------------------------
-- 4. Category name uniqueness within the same parent
-- ---------------------------------------------------------

CREATE UNIQUE INDEX ux_categories_name_parent_ci
ON categories (
    LOWER(name),
    COALESCE(
        parent_id,
        '00000000-0000-0000-0000-000000000000'::UUID
    )
);


-- ---------------------------------------------------------
-- 5. Prevent direct self-parent relationships
-- ---------------------------------------------------------

DO $$
BEGIN

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'ck_categories_not_self_parent'
          AND conrelid = 'categories'::regclass
    ) THEN

        ALTER TABLE categories
        ADD CONSTRAINT ck_categories_not_self_parent
        CHECK (
            parent_id IS NULL OR parent_id <> id
        );

    END IF;

END $$;


-- =========================================================
-- End of V9
-- =========================================================
