package com.motologic.serviceflow.data.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorMessageMapperTest {

    @Test
    fun `map network exception returns friendly connectivity message`() {
        val error = UnknownHostException("Unable to resolve host supabase.co")
        val message = ErrorMessageMapper.map(error, fallback = "Gagal")

        assertTrue(ErrorMessageMapper.isNetworkError(error))
        assertTrue(message.contains("Periksa koneksi internet"))
    }

    @Test
    fun `map socket timeout returns friendly connectivity message`() {
        val error = SocketTimeoutException("Read timed out")
        val message = ErrorMessageMapper.map(error, fallback = "Gagal")

        assertTrue(ErrorMessageMapper.isNetworkError(error))
        assertTrue(message.contains("Tidak dapat terhubung ke server"))
    }

    @Test
    fun `map invalid login credentials returns friendly auth message`() {
        val error = RuntimeException("AuthRestException: Invalid login credentials")
        val message = ErrorMessageMapper.map(error, fallback = "Login gagal")

        assertEquals("Email atau password yang Anda masukkan salah.", message)
    }

    @Test
    fun `map expired jwt detects auth expiration`() {
        val error = IllegalStateException("PostgrestRestException: JWT token is expired (status code: 401)")
        val message = ErrorMessageMapper.map(error, fallback = "Gagal")

        assertTrue(ErrorMessageMapper.isAuthExpiredError(error))
        assertEquals("Sesi Anda telah berakhir. Silakan login kembali.", message)
    }

    @Test
    fun `map insufficient stock error flags stock issue`() {
        val error = RuntimeException("Stok barang tidak mencukupi untuk item OLI-MPX2")
        val message = ErrorMessageMapper.map(error, fallback = "Checkout gagal")

        assertTrue(ErrorMessageMapper.isStockError(error))
        assertTrue(message.contains("Stok barang tidak mencukupi"))
    }

    @Test
    fun `map rls permission error returns access denied message`() {
        val error = RuntimeException("new row violates row-level security policy (42501)")
        val message = ErrorMessageMapper.map(error, fallback = "Gagal")

        assertTrue(message.contains("Akses ditolak"))
    }

    @Test
    fun `map unknown error returns provided fallback`() {
        val error = RuntimeException("Unexpected internal state")
        val message = ErrorMessageMapper.map(error, fallback = "Terjadi kesalahan khusus.")

        assertFalse(ErrorMessageMapper.isNetworkError(error))
        assertFalse(ErrorMessageMapper.isStockError(error))
        assertEquals("Terjadi kesalahan khusus.", message)
    }
}
