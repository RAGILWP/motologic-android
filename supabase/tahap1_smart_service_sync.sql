-- ============================================================================
-- MOTOLOGIC — TAHAP 1: SMART SERVICE SYNC (WORKSHOP ↔ GARAGE)
-- 1. Kolom detail motor & rekomendasi servis berikutnya pada public.work_orders
--    dan public.garage_service_records (non-destruktif & idempoten).
-- 2. Trigger sinkronisasi otomatis odometer aktual dari bengkel ke garage_vehicles
--    (monotonik naik: hanya update bila KM baru lebih besar dari KM sebelumnya).
-- 3. RPC aman (SECURITY DEFINER) agar aplikasi pengendara dapat membaca
--    rekomendasi servis berikutnya untuk kendaraannya tanpa membuka RLS tabel bengkel.
-- ============================================================================

-- 1. Pastikan kolom detail kendaraan & rekomendasi servis berikutnya ada di public.work_orders
ALTER TABLE public.work_orders
    ADD COLUMN IF NOT EXISTS vehicle_brand text,
    ADD COLUMN IF NOT EXISTS vehicle_model text,
    ADD COLUMN IF NOT EXISTS vehicle_type text,
    ADD COLUMN IF NOT EXISTS odometer_km integer,
    ADD COLUMN IF NOT EXISTS next_service_note text,
    ADD COLUMN IF NOT EXISTS next_service_km integer,
    ADD COLUMN IF NOT EXISTS next_service_date date;

-- Tambah kolom rekomendasi servis berikutnya pada public.garage_service_records (opsional)
ALTER TABLE public.garage_service_records
    ADD COLUMN IF NOT EXISTS next_service_note text,
    ADD COLUMN IF NOT EXISTS next_service_km integer,
    ADD COLUMN IF NOT EXISTS next_service_date date;

-- Constraint aman (non-negatif) bila belum ada
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_work_orders_odometer_non_negative'
    ) THEN
        ALTER TABLE public.work_orders
            ADD CONSTRAINT chk_work_orders_odometer_non_negative
            CHECK (odometer_km IS NULL OR odometer_km >= 0);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_work_orders_next_service_km_positive'
    ) THEN
        ALTER TABLE public.work_orders
            ADD CONSTRAINT chk_work_orders_next_service_km_positive
            CHECK (next_service_km IS NULL OR next_service_km > 0);
    END IF;
END $$;

-- 2. Trigger otomatis: sinkronkan odometer_km dari work_orders ke garage_vehicles
--    Hanya memperbarui bila:
--    - status WO bukan 'cancelled'
--    - odometer_km bernilai valid (>= 0)
--    - plat nomor cocok (ternormalisasi) dan KM baru > KM tercatat di garage_vehicles
CREATE OR REPLACE FUNCTION public.sync_work_order_odometer_to_garage()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_norm_plate text;
BEGIN
    IF NEW.odometer_km IS NULL OR NEW.odometer_km < 0 THEN
        RETURN NEW;
    END IF;

    IF lower(coalesce(NEW.status, '')) = 'cancelled' THEN
        RETURN NEW;
    END IF;

    v_norm_plate := public.normalize_plate_number(NEW.nopol);
    IF v_norm_plate = '' THEN
        RETURN NEW;
    END IF;

    UPDATE public.garage_vehicles gv
    SET odometer_km = NEW.odometer_km
    WHERE public.normalize_plate_number(gv.plate_number) = v_norm_plate
      AND gv.odometer_km < NEW.odometer_km;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_work_order_odometer_to_garage ON public.work_orders;
CREATE TRIGGER trg_sync_work_order_odometer_to_garage
    AFTER INSERT OR UPDATE OF odometer_km, status
    ON public.work_orders
    FOR EACH ROW
    EXECUTE FUNCTION public.sync_work_order_odometer_to_garage();

-- 3. RPC SECURITY DEFINER untuk membaca rekomendasi servis berikutnya milik pengendara
--    Multi-tenant & aman: hanya mengembalikan rekomendasi dari work_orders
--    yang dibuat oleh user atau cocok dengan plat nomor motor di garage_vehicles miliknya.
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
