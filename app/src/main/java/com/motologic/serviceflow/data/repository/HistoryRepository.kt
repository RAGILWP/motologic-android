package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.TransactionHistoryDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order

interface HistoryRepository {
    suspend fun getCompletedTransactions(
        workshopId: String,
        limit: Long = 100L,
    ): List<TransactionHistoryDto>
}

class SupabaseHistoryRepository : HistoryRepository {

    override suspend fun getCompletedTransactions(
        workshopId: String,
        limit: Long,
    ): List<TransactionHistoryDto> {
        val selectColumns = Columns.raw(
            "id, created_at, nopol, whatsapp, total_amount, status, payment_method, " +
                "transaction_items(id, snapshot_name, snapshot_price, quantity)"
        )

        return SupabaseClientProvider.client.from("transactions")
            .select(columns = selectColumns) {
                filter {
                    eq("workshop_id", workshopId)
                    eq("status", "completed")
                }
                order(column = "created_at", order = Order.DESCENDING)
                limit(limit)
            }
            .decodeList<TransactionHistoryDto>()
            .toList()
    }
}
