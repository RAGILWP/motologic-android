-- ============================================================================
-- MOTOLOGIC — TAHAP 3: JADWAL BOOKING, KERANJANG KONSUMEN & HARGA REKOMENDASI
-- Jalankan skrip ini di Supabase SQL Editor (non-destruktif & idempoten).
-- ============================================================================

-- 1. Tambah kolom jadwal booking, rincian keranjang konsumen, estimasi total,
--    dan estimasi biaya rekomendasi mekanik pada public.work_orders
ALTER TABLE public.work_orders
    ADD COLUMN IF NOT EXISTS scheduled_date date,
    ADD COLUMN IF NOT EXISTS scheduled_time text,
    ADD COLUMN IF NOT EXISTS booking_items jsonb,
    ADD COLUMN IF NOT EXISTS estimated_total bigint,
    ADD COLUMN IF NOT EXISTS next_service_estimated_price bigint;

-- Constraint non-negatif (idempoten)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_work_orders_estimated_total_non_negative'
    ) THEN
        ALTER TABLE public.work_orders
            ADD CONSTRAINT chk_work_orders_estimated_total_non_negative
            CHECK (estimated_total IS NULL OR estimated_total >= 0);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_work_orders_next_service_price_non_negative'
    ) THEN
        ALTER TABLE public.work_orders
            ADD CONSTRAINT chk_work_orders_next_service_price_non_negative
            CHECK (next_service_estimated_price IS NULL OR next_service_estimated_price >= 0);
    END IF;
END $$;

-- Index ringan untuk pengurutan jadwal antrean bengkel
CREATE INDEX IF NOT EXISTS idx_work_orders_workshop_scheduled
    ON public.work_orders (workshop_id, scheduled_date, scheduled_time);

-- 2. Perbarui RPC SECURITY DEFINER rekomendasi servis berikutnya agar ikut
--    mengembalikan next_service_estimated_price ke aplikasi konsumen (motologic-garage)
DROP FUNCTION IF EXISTS public.get_rider_next_service_recommendations();

CREATE OR REPLACE FUNCTION public.get_rider_next_service_recommendations()
RETURNS TABLE (
    work_order_id uuid,
    transaction_id uuid,
    workshop_id uuid,
    nopol text,
    workshop_name text,
    mechanic_name text,
    odometer_km integer,
    next_service_note text,
    next_service_km integer,
    next_service_date date,
    next_service_estimated_price bigint,
    updated_at timestamptz
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT DISTINCT ON (public.normalize_plate_number(wo.nopol))
        wo.id AS work_order_id,
        wo.transaction_id,
        wo.workshop_id,
        wo.nopol,
        coalesce(nullif(trim(w.name), ''), 'Bengkel Mitra MotoLogic') AS workshop_name,
        nullif(trim(coalesce(p.full_name, '')), '') AS mechanic_name,
        wo.odometer_km,
        nullif(trim(coalesce(wo.next_service_note, '')), '') AS next_service_note,
        wo.next_service_km,
        wo.next_service_date,
        wo.next_service_estimated_price,
        wo.updated_at
    FROM public.work_orders wo
    LEFT JOIN public.workshops w
        ON w.id = wo.workshop_id
    LEFT JOIN public.profiles p
        ON p.id = wo.mechanic_id
    WHERE auth.uid() IS NOT NULL
      AND lower(coalesce(wo.status, '')) <> 'cancelled'
      AND (
          nullif(trim(coalesce(wo.next_service_note, '')), '') IS NOT NULL
          OR wo.next_service_km IS NOT NULL
          OR wo.next_service_date IS NOT NULL
          OR wo.next_service_estimated_price IS NOT NULL
      )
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
    ORDER BY public.normalize_plate_number(wo.nopol), wo.updated_at DESC NULLS LAST;
$$;

REVOKE ALL ON FUNCTION public.get_rider_next_service_recommendations() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_rider_next_service_recommendations() TO authenticated;
