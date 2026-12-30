-- ============================================================================
-- MOTOLOGIC WORKSHOP — RPC REGISTRASI BENGKEL BARU + OWNER PERTAMA
-- Referensi dokumentasi skrip SQL yang dijalankan di Supabase SQL Editor.
-- ============================================================================

-- 1. Pastikan kolom address & phone tersedia di public.workshops (non-destruktif)
ALTER TABLE public.workshops
  ADD COLUMN IF NOT EXISTS address text,
  ADD COLUMN IF NOT EXISTS phone text;

-- 2. RPC Atomik untuk registrasi bengkel baru + Owner pertama
CREATE OR REPLACE FUNCTION public.register_new_workshop(
  p_workshop_name text,
  p_address text,
  p_phone text,
  p_owner_name text
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_user_id uuid := auth.uid();
  v_workshop_id uuid;
BEGIN
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'Autentikasi diperlukan untuk mendaftarkan bengkel.';
  END IF;

  IF length(trim(coalesce(p_workshop_name, ''))) < 2 THEN
    RAISE EXCEPTION 'Nama bengkel minimal 2 karakter.';
  END IF;

  IF length(trim(coalesce(p_owner_name, ''))) < 2 THEN
    RAISE EXCEPTION 'Nama pemilik minimal 2 karakter.';
  END IF;

  IF EXISTS (
    SELECT 1 FROM public.workshop_members WHERE profile_id = v_user_id
  ) THEN
    RAISE EXCEPTION 'Akun ini sudah terdaftar di sebuah bengkel.';
  END IF;

  -- Upsert profil pemilik
  INSERT INTO public.profiles (id, full_name)
  VALUES (v_user_id, trim(p_owner_name))
  ON CONFLICT (id) DO UPDATE SET full_name = EXCLUDED.full_name;

  -- Buat bengkel baru
  INSERT INTO public.workshops (name, address, phone)
  VALUES (
    trim(p_workshop_name),
    nullif(trim(coalesce(p_address, '')), ''),
    nullif(trim(coalesce(p_phone, '')), '')
  )
  RETURNING id INTO v_workshop_id;

  -- Tautkan user sebagai owner
  INSERT INTO public.workshop_members (workshop_id, profile_id, role)
  VALUES (v_workshop_id, v_user_id, 'owner');

  RETURN v_workshop_id;
END;
$$;

REVOKE ALL ON FUNCTION public.register_new_workshop(text, text, text, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.register_new_workshop(text, text, text, text) TO authenticated;
