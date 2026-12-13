package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.TransactionReceiptDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class PosCheckoutItemPayload(
    val inventoryId: String,
    val quantity: Int,
)

interface PosRepository {
    suspend fun completeTransaction(
        nopol: String,
        whatsapp: String?,
        items: List<PosCheckoutItemPayload>,
        idempotencyKey: String,
        paymentMethodDbValue: String,
    ): String

    suspend fun getTransactionReceipt(
        transactionId: String,
        workshopId: String,
    ): TransactionReceiptDto?

    suspend fun linkTransactionToWorkOrder(
        workOrderId: String,
        workshopId: String,
        transactionId: String,
    )
}

class SupabasePosRepository : PosRepository {

    override suspend fun completeTransaction(
        nopol: String,
        whatsapp: String?,
        items: List<PosCheckoutItemPayload>,
        idempotencyKey: String,
        paymentMethodDbValue: String,
    ): String {
        val rpcParams = buildJsonObject {
            put("nopol", nopol)
            put("whatsapp", whatsapp?.let { JsonPrimitive(it) } ?: JsonNull)
            put(
                "items",
                buildJsonArray {
                    items.forEach { payload ->
                        add(
                            buildJsonObject {
                                put("inventory_id", payload.inventoryId)
                                put("quantity", payload.quantity)
                            }
                        )
                    }
                },
            )
            put("p_idempotency_key", idempotencyKey)
            put("p_payment_method", paymentMethodDbValue)
        }

        val result = SupabaseClientProvider.client.postgrest.rpc(
            function = "complete_transaction",
            parameters = rpcParams,
        )

        val transactionId = runCatching { result.decodeAs<String>() }
            .getOrElse { result.data.trim().trim('"') }

        if (transactionId.isBlank()) {
            throw IllegalStateException("Server tidak mengembalikan ID transaksi.")
        }

        return transactionId
    }

    override suspend fun getTransactionReceipt(
        transactionId: String,
        workshopId: String,
    ): TransactionReceiptDto? {
        val receiptCols = Columns.raw(
            "total_amount, payment_method, " +
                "transaction_items(id, snapshot_name, snapshot_price, quantity)"
        )

        return SupabaseClientProvider.client.from("transactions")
            .select(columns = receiptCols) {
                filter {
                    eq("id", transactionId)
                    eq("workshop_id", workshopId)
                }
                limit(1)
            }
            .decodeList<TransactionReceiptDto>()
            .firstOrNull()
    }

    override suspend fun linkTransactionToWorkOrder(
        workOrderId: String,
        workshopId: String,
        transactionId: String,
    ) {
        val linkPayload = buildJsonObject {
            put("transaction_id", transactionId)
        }

        SupabaseClientProvider.client.from("work_orders")
            .update(linkPayload) {
                filter {
                    eq("id", workOrderId)
                    eq("workshop_id", workshopId)
                    exact("transaction_id", null)
                }
            }
    }
}
