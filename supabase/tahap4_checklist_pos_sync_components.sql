-- ============================================================================
-- MOTOLOGIC — TAHAP 4: CHECKLIST PESANAN WO, POS AUTO-CART & KOMPONEN DISERVIS
-- Jalankan skrip ini di Supabase SQL Editor (non-destruktif & idempoten).
-- ============================================================================

-- 1. Tambah kolom serviced_components pada public.work_orders
--    Menyimpan daftar komponen yang telah diservis/diganti oleh mekanik
--    (mis. ARRAY['Oli Mesin', 'Rantai & Gir', 'Kampas Rem']).
ALTER TABLE public.work_orders
    ADD COLUMN IF NOT EXISTS serviced_components text[] NOT NULL DEFAULT ARRAY[]::text[];

CREATE INDEX IF NOT EXISTS idx_work_orders_serviced_components
    ON public.work_orders USING gin (serviced_components);

-- 2. RPC SECURITY DEFINER untuk sinkronisasi otomatis komponen yang diservis
--    ke aplikasi pengguna motor (motologic-garage) berdasarkan kepemilikan motor/WO.
DROP FUNCTION IF EXISTS public.get_rider_serviced_component_updates();

CREATE OR REPLACE FUNCTION public.get_rider_serviced_component_updates()
RETURNS TABLE (
    work_order_id uuid,
    transaction_id uuid,
    nopol text,
    workshop_name text,
    odometer_km integer,
    serviced_components text[],
    updated_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT
        wo.id AS work_order_id,
        wo.transaction_id,
        wo.nopol,
        coalesce(nullif(trim(w.name), ''), 'Bengkel Mitra MotoLogic') AS workshop_name,
        wo.odometer_km,
        wo.serviced_components,
        wo.updated_at
    FROM public.work_orders wo
    LEFT JOIN public.workshops w
        ON w.id = wo.workshop_id
    WHERE auth.uid() IS NOT NULL
      AND (
          lower(coalesce(wo.status, '')) IN ('done', 'completed')
          OR wo.transaction_id IS NOT NULL
      )
      AND cardinality(coalesce(wo.serviced_components, ARRAY[]::text[])) > 0
      AND (
          wo.created_by = auth.uid()
          OR EXISTS (
              SELECT 1
              FROM public.garage_vehicles gv
              WHERE gv.user_id = auth.uid()
                AND public.normalize_plate_number(gv.plate_number) <> ''
                AND public.normalize_plate_number(gv.plate_number) =
                    public.normalize_plate_number(wo.nopol)
          )
      )
    ORDER BY wo.updated_at DESC NULLS LAST
    LIMIT 100;
$$;

REVOKE ALL ON FUNCTION public.get_rider_serviced_component_updates() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_rider_serviced_component_updates() TO authenticated;
