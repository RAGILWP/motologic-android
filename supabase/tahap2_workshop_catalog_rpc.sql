-- ============================================================================
-- MOTOLOGIC — TAHAP 2: KECOCOKAN TIPE MOTOR & RPC KATALOG PUBLIK BENGKEL
-- Jalankan skrip ini di Supabase SQL Editor (non-destruktif & idempoten).
--
-- Tabel inventori aktual: public.inventory_items
-- Kolom aktual: id, workshop_id, item_code, name, stock_quantity, sell_price,
--               is_service, is_active
-- ============================================================================

-- 1. Tambah kolom kecocokan tipe motor & model pada public.inventory_items
ALTER TABLE public.inventory_items
    ADD COLUMN IF NOT EXISTS compatible_vehicle_types text[] NOT NULL DEFAULT ARRAY['Universal']::text[],
    ADD COLUMN IF NOT EXISTS compatible_models text;

-- Index GIN opsional untuk mempercepat filter kecocokan tipe motor
CREATE INDEX IF NOT EXISTS idx_inventory_items_compatible_vehicle_types
    ON public.inventory_items USING gin (compatible_vehicle_types);

-- 2. RPC SECURITY DEFINER: Katalog Publik Bengkel untuk Aplikasi Pengendara
--    - Aman Multi-Tenant: hanya mengembalikan item aktif milik p_workshop_id.
--    - TIDAK pernah mengekspos harga modal / HPP / buy_price / cost_price.
--    - Item jasa (is_service = true) selalu berstatus 'AVAILABLE' walau stock_quantity = 0.
CREATE OR REPLACE FUNCTION public.get_workshop_public_catalog(
    p_workshop_id uuid
)
RETURNS TABLE (
    id text,
    workshop_id text,
    name text,
    category text,
    selling_price bigint,
    stock_qty integer,
    stock_status text,
    compatible_vehicle_types text[],
    compatible_models text
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT
        i.id::text AS id,
        i.workshop_id::text AS workshop_id,
        coalesce(nullif(trim(i.name), ''), 'Item Bengkel') AS name,
        CASE
            WHEN coalesce(i.is_service, false) THEN 'Jasa'
            ELSE 'Sparepart'
        END AS category,
        round(greatest(coalesce(i.sell_price, 0), 0))::bigint AS selling_price,
        greatest(coalesce(i.stock_quantity, 0), 0)::integer AS stock_qty,
        CASE
            WHEN coalesce(i.is_service, false) THEN 'AVAILABLE'
            WHEN coalesce(i.stock_quantity, 0) <= 0 THEN 'OUT_OF_STOCK'
            WHEN coalesce(i.stock_quantity, 0) <= 3 THEN 'LOW'
            ELSE 'AVAILABLE'
        END AS stock_status,
        CASE
            WHEN i.compatible_vehicle_types IS NULL
              OR cardinality(i.compatible_vehicle_types) = 0
            THEN ARRAY['Universal']::text[]
            ELSE i.compatible_vehicle_types
        END AS compatible_vehicle_types,
        nullif(trim(coalesce(i.compatible_models, '')), '') AS compatible_models
    FROM public.inventory_items i
    WHERE auth.uid() IS NOT NULL
      AND p_workshop_id IS NOT NULL
      AND i.workshop_id = p_workshop_id
      AND coalesce(i.is_active, true) = true
    ORDER BY
        CASE
            WHEN coalesce(i.is_service, false) THEN 'Jasa'
            ELSE 'Sparepart'
        END ASC,
        lower(coalesce(i.name, '')) ASC;
$$;

REVOKE ALL ON FUNCTION public.get_workshop_public_catalog(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_workshop_public_catalog(uuid) TO authenticated;
