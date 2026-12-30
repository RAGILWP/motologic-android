-- ============================================================================
-- MOTOLOGIC — TAHAP 3: DESKRIPSI PANJANG STOK & PENGUATAN SOFT DELETE RLS
-- Jalankan skrip ini di Supabase SQL Editor (non-destruktif & idempoten).
-- ============================================================================

-- 1. Tambah kolom description pada public.inventory_items
ALTER TABLE public.inventory_items
    ADD COLUMN IF NOT EXISTS description text;

-- 2. Pastikan kebijakan RLS UPDATE pada public.inventory_items mengizinkan
--    role owner maupun admin pada bengkel miliknya (termasuk untuk soft delete is_active = false)
DROP POLICY IF EXISTS "inventory_items_update_owner_admin" ON public.inventory_items;
CREATE POLICY "inventory_items_update_owner_admin"
    ON public.inventory_items
    FOR UPDATE
    TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.workshop_members wm
            WHERE wm.workshop_id = inventory_items.workshop_id
              AND wm.profile_id = auth.uid()
              AND lower(coalesce(wm.role, '')) IN ('owner', 'admin')
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.workshop_members wm
            WHERE wm.workshop_id = inventory_items.workshop_id
              AND wm.profile_id = auth.uid()
              AND lower(coalesce(wm.role, '')) IN ('owner', 'admin')
        )
    );

-- 3. Perbarui RPC SECURITY DEFINER katalog publik bengkel agar ikut mengekspos description
--    Tetap aman Multi-Tenant & TIDAK pernah mengekspos harga modal / HPP / buy_price.
DROP FUNCTION IF EXISTS public.get_workshop_public_catalog(uuid);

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
    compatible_models text,
    description text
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
        nullif(trim(coalesce(i.compatible_models, '')), '') AS compatible_models,
        nullif(trim(coalesce(i.description, '')), '') AS description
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
