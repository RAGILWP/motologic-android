package com.motologic.serviceflow.data.util

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object ErrorMessageMapper {

    fun isNetworkError(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (
                current is UnknownHostException ||
                current is ConnectException ||
                current is SocketTimeoutException ||
                current is IOException
            ) {
                return true
            }
            val msg = current.message?.lowercase().orEmpty()
            if (
                msg.contains("unable to resolve host") ||
                msg.contains("unresolvedaddress") ||
                msg.contains("failed to connect") ||
                msg.contains("timeout") ||
                msg.contains("timed out") ||
                msg.contains("network is unreachable") ||
                msg.contains("connection refused") ||
                msg.contains("no address associated")
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    fun isStockError(error: Throwable): Boolean {
        val msg = collectMessages(error)
        return msg.contains("stok") ||
            msg.contains("stock") ||
            msg.contains("insufficient") ||
            msg.contains("tidak mencukupi") ||
            msg.contains("tidak cukup") ||
            msg.contains("habis")
    }

    fun isAuthExpiredError(error: Throwable): Boolean {
        val msg = collectMessages(error)
        return msg.contains("jwt") ||
            msg.contains("token is expired") ||
            msg.contains("session_not_found") ||
            msg.contains("invalid_grant") ||
            msg.contains("unauthorized") ||
            msg.contains("status code: 401")
    }

    fun map(error: Throwable, fallback: String): String {
        val msg = collectMessages(error)

        return when {
            isNetworkError(error) ->
                "Tidak dapat terhubung ke server. Periksa koneksi internet Anda lalu coba lagi."

            msg.contains("invalid login credentials") || msg.contains("invalid_credentials") ->
                "Email atau password yang Anda masukkan salah."

            msg.contains("email not confirmed") ->
                "Email akun Anda belum terkonfirmasi. Hubungi Owner bengkel."

            msg.contains("user already registered") || msg.contains("already been registered") ->
                "Email ini sudah terdaftar. Silakan gunakan halaman Masuk."

            msg.contains("password should be at least") || msg.contains("weak_password") ->
                "Password terlalu lemah. Gunakan minimal 6 karakter."

            msg.contains("sudah terdaftar di sebuah bengkel") ->
                "Akun ini sudah terdaftar di sebuah bengkel. Silakan langsung masuk."

            msg.contains("rate limit") || msg.contains("too many requests") ->
                "Terlalu banyak percobaan. Tunggu beberapa saat lalu coba lagi."

            isAuthExpiredError(error) ->
                "Sesi Anda telah berakhir. Silakan login kembali."

            isStockError(error) ->
                "Stok barang tidak mencukupi atau baru saja berubah. Daftar stok telah disegarkan, silakan periksa kembali keranjang Anda."

            msg.contains("idempotency") || msg.contains("23505") || msg.contains("duplicate key") ->
                "Transaksi ini sudah tercatat sebelumnya. Silakan periksa tab Riwayat."

            msg.contains("row-level security") ||
                msg.contains("permission denied") ||
                msg.contains("42501") ||
                msg.contains("status code: 403") ||
                msg.contains("forbidden") ||
                msg.contains("not authorized") ||
                msg.contains("akses ditolak") ->
                "Akses ditolak. Akun Anda tidak memiliki izin untuk melakukan tindakan ini."

            msg.contains("not active") || msg.contains("tidak aktif") ->
                "Salah satu item di keranjang sudah tidak aktif. Daftar stok telah diperbarui."

            else -> fallback
        }
    }

    private fun collectMessages(error: Throwable): String {
        val builder = StringBuilder()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 5) {
            current.message?.let { builder.append(it.lowercase()).append(' ') }
            current = current.cause
            depth++
        }
        return builder.toString()
    }
}
