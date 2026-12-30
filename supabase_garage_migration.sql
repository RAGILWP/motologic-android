-- ============================================================================
-- MOTOLOGIC GARAGE (MODE PEMILIK MOTOR ALA RIDECHECK) — NON-DESTRUCTIVE MIGRATION
-- Jalankan di Supabase SQL Editor (aman dijalankan ulang / idempotent).
-- TIDAK menghapus data atau mengubah struktur fitur Bengkel/Workshop yang ada.
-- ============================================================================

-- 1. Tambah kolom year, current_odometer, & created_by pada public.vehicles
ALTER TABLE public.vehicles
    ADD COLUMN IF NOT EXISTS year integer,
    ADD COLUMN IF NOT EXISTS current_odometer integer NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS created_by uuid DEFAULT auth.uid() REFERENCES public.profiles(id) ON DELETE SET NULL;

-- 2. Tambah kolom profile_id pada public.vehicle_ownerships & izinkan customer_id nullable
ALTER TABLE public.vehicle_ownerships
    ADD COLUMN IF NOT EXISTS profile_id uuid REFERENCES public.profiles(id) ON DELETE CASCADE;

ALTER TABLE public.vehicle_ownerships
    ALTER COLUMN customer_id DROP NOT NULL;

CREATE INDEX IF NOT EXISTS idx_vehicle_ownerships_profile_id
    ON public.vehicle_ownerships(profile_id)
    WHERE profile_id IS NOT NULL;

-- 3. Izinkan workshop_id nullable pada public.service_records untuk catatan mandiri Pemilik Motor
ALTER TABLE public.service_records
    ALTER COLUMN workshop_id DROP NOT NULL;

CREATE INDEX IF NOT EXISTS idx_service_records_vehicle_date
    ON public.service_records(vehicle_id, official_date DESC);

-- 4. Pastikan trigger auto-create public.profiles saat user baru register via Supabase Auth
CREATE OR REPLACE FUNCTION public.handle_new_auth_user_profile()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO public.profiles (id, full_name)
    VALUES (
        NEW.id,
        COALESCE(
            NULLIF(TRIM(NEW.raw_user_meta_data ->> 'full_name'), ''),
            split_part(COALESCE(NEW.email, 'Pengguna'), '@', 1)
        )
    )
    ON CONFLICT (id) DO NOTHING;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created_profile ON auth.users;
CREATE TRIGGER on_auth_user_created_profile
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_auth_user_profile();

-- 5. Kebijakan RLS untuk Mode Pemilik Motor (mengisolasi data per auth.uid())
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicle_ownerships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vehicle_components ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.service_records ENABLE ROW LEVEL SECURITY;

-- Profiles: user dapat baca & upsert profil miliknya sendiri
DROP POLICY IF EXISTS "garage_profiles_select_own" ON public.profiles;
CREATE POLICY "garage_profiles_select_own"
    ON public.profiles FOR SELECT
    TO authenticated
    USING (id = auth.uid());

DROP POLICY IF EXISTS "garage_profiles_insert_own" ON public.profiles;
CREATE POLICY "garage_profiles_insert_own"
    ON public.profiles FOR INSERT
    TO authenticated
    WITH CHECK (id = auth.uid());

DROP POLICY IF EXISTS "garage_profiles_update_own" ON public.profiles;
CREATE POLICY "garage_profiles_update_own"
    ON public.profiles FOR UPDATE
    TO authenticated
    USING (id = auth.uid())
    WITH CHECK (id = auth.uid());

-- Vehicle Ownerships: pemilik motor hanya mengakses kepemilikan miliknya sendiri
DROP POLICY IF EXISTS "garage_ownerships_select_own" ON public.vehicle_ownerships;
CREATE POLICY "garage_ownerships_select_own"
    ON public.vehicle_ownerships FOR SELECT
    TO authenticated
    USING (profile_id = auth.uid());

DROP POLICY IF EXISTS "garage_ownerships_insert_own" ON public.vehicle_ownerships;
CREATE POLICY "garage_ownerships_insert_own"
    ON public.vehicle_ownerships FOR INSERT
    TO authenticated
    WITH CHECK (profile_id = auth.uid());

DROP POLICY IF EXISTS "garage_ownerships_update_own" ON public.vehicle_ownerships;
CREATE POLICY "garage_ownerships_update_own"
    ON public.vehicle_ownerships FOR UPDATE
    TO authenticated
    USING (profile_id = auth.uid())
    WITH CHECK (profile_id = auth.uid());

-- Vehicles: pemilik motor bisa menambah motor baru & membaca/mengubah motor miliknya sendiri
-- created_by DEFAULT auth.uid() memastikan INSERT ... RETURNING lolos RLS secara aman sebelum baris vehicle_ownerships dibuat
DROP POLICY IF EXISTS "garage_vehicles_insert_auth" ON public.vehicles;
CREATE POLICY "garage_vehicles_insert_auth"
    ON public.vehicles FOR INSERT
    TO authenticated
    WITH CHECK (created_by = auth.uid());

DROP POLICY IF EXISTS "garage_vehicles_select_owner" ON public.vehicles;
CREATE POLICY "garage_vehicles_select_owner"
    ON public.vehicles FOR SELECT
    TO authenticated
    USING (
        created_by = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicles.id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );

DROP POLICY IF EXISTS "garage_vehicles_update_owner" ON public.vehicles;
CREATE POLICY "garage_vehicles_update_owner"
    ON public.vehicles FOR UPDATE
    TO authenticated
    USING (
        created_by = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicles.id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    )
    WITH CHECK (
        created_by = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicles.id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );

-- Vehicle Components: pemilik motor hanya bisa membaca, membuat, dan mereset komponen motornya sendiri
DROP POLICY IF EXISTS "garage_components_select_owner" ON public.vehicle_components;
CREATE POLICY "garage_components_select_owner"
    ON public.vehicle_components FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicle_components.vehicle_id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );

DROP POLICY IF EXISTS "garage_components_insert_owner" ON public.vehicle_components;
CREATE POLICY "garage_components_insert_owner"
    ON public.vehicle_components FOR INSERT
    TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicle_components.vehicle_id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );

DROP POLICY IF EXISTS "garage_components_update_owner" ON public.vehicle_components;
CREATE POLICY "garage_components_update_owner"
    ON public.vehicle_components FOR UPDATE
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicle_components.vehicle_id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = vehicle_components.vehicle_id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );

-- Service Records: pemilik motor dapat membaca semua riwayat motornya & mencatat servis mandiri (workshop_id IS NULL)
DROP POLICY IF EXISTS "garage_service_records_select_owner" ON public.service_records;
CREATE POLICY "garage_service_records_select_owner"
    ON public.service_records FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = service_records.vehicle_id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );

DROP POLICY IF EXISTS "garage_service_records_insert_owner" ON public.service_records;
CREATE POLICY "garage_service_records_insert_owner"
    ON public.service_records FOR INSERT
    TO authenticated
    WITH CHECK (
        workshop_id IS NULL
        AND EXISTS (
            SELECT 1 FROM public.vehicle_ownerships vo
            WHERE vo.vehicle_id = service_records.vehicle_id
              AND vo.profile_id = auth.uid()
              AND vo.is_active = true
        )
    );


-- ============================================================================
-- 6. EKOSISTEM INTI PENGGUNA: BOOKING ANTREAN & AUTO-SYNC NOTA BENGKEL
-- ============================================================================

-- Workshops: pengguna terautentikasi dapat melihat daftar bengkel mitra untuk Booking
ALTER TABLE public.workshops ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "garage_workshops_select_directory" ON public.workshops;
CREATE POLICY "garage_workshops_select_directory"
    ON public.workshops FOR SELECT
    TO authenticated
    USING (true);

-- Work Orders: pemilik motor dapat melihat kepadatan antrean aktif, mengirim booking baru,
-- serta membatalkan booking yang dibuatnya sendiri (created_by = auth.uid())
DROP POLICY IF EXISTS "garage_work_orders_select_active_or_own" ON public.work_orders;
CREATE POLICY "garage_work_orders_select_active_or_own"
    ON public.work_orders FOR SELECT
    TO authenticated
    USING (
        created_by = auth.uid()
        OR status IN ('queued', 'in_progress', 'waiting', 'booked')
    );

DROP POLICY IF EXISTS "garage_work_orders_insert_booking" ON public.work_orders;
CREATE POLICY "garage_work_orders_insert_booking"
    ON public.work_orders FOR INSERT
    TO authenticated
    WITH CHECK (
        created_by = auth.uid()
        AND status IN ('queued', 'waiting', 'booked')
    );

DROP POLICY IF EXISTS "garage_work_orders_cancel_own" ON public.work_orders;
CREATE POLICY "garage_work_orders_cancel_own"
    ON public.work_orders FOR UPDATE
    TO authenticated
    USING (created_by = auth.uid())
    WITH CHECK (
        created_by = auth.uid()
        AND status = 'cancelled'
    );

-- Transactions & Transaction Items: pemilik motor dapat membaca nota selesai (completed)
-- yang cocok dengan vehicle_id atau plat nomor motor miliknya untuk Auto-Sync Riwayat & Reset Part
DROP POLICY IF EXISTS "garage_transactions_select_owned_vehicle" ON public.transactions;
CREATE POLICY "garage_transactions_select_owned_vehicle"
    ON public.transactions FOR SELECT
    TO authenticated
    USING (
        status = 'completed'
        AND EXISTS (
            SELECT 1
            FROM public.vehicle_ownerships vo
            JOIN public.vehicles v ON v.id = vo.vehicle_id
            WHERE vo.profile_id = auth.uid()
              AND vo.is_active = true
              AND (
                  transactions.vehicle_id = v.id
                  OR (
                      v.plate_number IS NOT NULL
                      AND regexp_replace(upper(COALESCE(transactions.nopol, '')), '[^A-Z0-9]', '', 'g')
                          = regexp_replace(upper(v.plate_number), '[^A-Z0-9]', '', 'g')
                  )
              )
        )
    );

DROP POLICY IF EXISTS "garage_transaction_items_select_owned_vehicle" ON public.transaction_items;
CREATE POLICY "garage_transaction_items_select_owned_vehicle"
    ON public.transaction_items FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.transactions t
            JOIN public.vehicle_ownerships vo ON vo.profile_id = auth.uid() AND vo.is_active = true
            JOIN public.vehicles v ON v.id = vo.vehicle_id
            WHERE t.id = transaction_items.transaction_id
              AND t.status = 'completed'
              AND (
                  t.vehicle_id = v.id
                  OR (
                      v.plate_number IS NOT NULL
                      AND regexp_replace(upper(COALESCE(t.nopol, '')), '[^A-Z0-9]', '', 'g')
                          = regexp_replace(upper(v.plate_number), '[^A-Z0-9]', '', 'g')
                  )
              )
        )
    );
