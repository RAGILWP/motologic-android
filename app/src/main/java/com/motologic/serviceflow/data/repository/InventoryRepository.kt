package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.InventoryItemIdDto
import com.motologic.serviceflow.data.model.StockMovementDto
import com.motologic.serviceflow.data.model.StockMovementInsertDto
import com.motologic.serviceflow.data.model.StockQuantityUpdateDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

interface InventoryRepository {
    suspend fun createItem(
        workshopId: String,
        itemCode: String,
        name: String,
        sellPrice: Double,
        initialStock: Int,
        isService: Boolean,
        compatibleVehicleTypes: List<String> = listOf("Universal"),
        compatibleModels: String? = null,
        description: String? = null,
    ): String

    suspend fun updateItemDetails(
        workshopId: String,
        itemId: String,
        itemCode: String,
        name: String,
        sellPrice: Double,
        isService: Boolean,
        compatibleVehicleTypes: List<String> = listOf("Universal"),
        compatibleModels: String? = null,
        description: String? = null,
    )

    suspend fun softDeleteItem(
        itemId: String,
        workshopId: String,
    )

    suspend fun adjustStockWithMovement(
        workshopId: String,
        itemId: String,
        currentStock: Int,
        nextStock: Int,
        qtyChange: Int,
        reason: String,
    )

    suspend fun getStockMovements(
        workshopId: String,
        limit: Long = 100L,
    ): List<StockMovementDto>
}

class SupabaseInventoryRepository : InventoryRepository {

    override suspend fun createItem(
        workshopId: String,
        itemCode: String,
        name: String,
        sellPrice: Double,
        initialStock: Int,
        isService: Boolean,
        compatibleVehicleTypes: List<String>,
        compatibleModels: String?,
        description: String?,
    ): String {
        val client = SupabaseClientProvider.client
        val normalizedStock = if (isService) 0 else initialStock.coerceAtLeast(0)
        val normalizedCode = itemCode.trim().uppercase()
        val normalizedName = name.trim()
        val safePrice = sellPrice.coerceAtLeast(0.0)
        val normalizedTypes = compatibleVehicleTypes
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("Universal") }
        val normalizedModels = compatibleModels?.trim()?.takeIf { it.isNotBlank() }
        val normalizedDescription = description?.trim()?.take(1_000)?.takeIf { it.isNotBlank() }

        // Gunakan buildJsonObject eksplisit agar kotlinx.serialization (encodeDefaults = false)
        // tidak pernah menghapus kolom yang bernilai sama dengan default (mis. is_active, stock_quantity = 0).
        val fullPayload = buildJsonObject {
            put("workshop_id", workshopId)
            put("item_code", normalizedCode)
            put("name", normalizedName)
            put("sell_price", safePrice)
            put("stock_quantity", normalizedStock)
            put("is_service", isService)
            put("is_active", true)
            putJsonArray("compatible_vehicle_types") {
                normalizedTypes.forEach { add(it) }
            }
            put("compatible_models", normalizedModels?.let { JsonPrimitive(it) } ?: JsonNull)
            put("description", normalizedDescription?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val compatOnlyPayload = buildJsonObject {
            put("workshop_id", workshopId)
            put("item_code", normalizedCode)
            put("name", normalizedName)
            put("sell_price", safePrice)
            put("stock_quantity", normalizedStock)
            put("is_service", isService)
            put("is_active", true)
            putJsonArray("compatible_vehicle_types") {
                normalizedTypes.forEach { add(it) }
            }
            put("compatible_models", normalizedModels?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val legacyPayload = buildJsonObject {
            put("workshop_id", workshopId)
            put("item_code", normalizedCode)
            put("name", normalizedName)
            put("sell_price", safePrice)
            put("stock_quantity", normalizedStock)
            put("is_service", isService)
            put("is_active", true)
        }

        val inserted = insertWithFallback(
            payloads = listOf(fullPayload, compatOnlyPayload, legacyPayload),
        )

        // Konsisten dengan Web: catat stok awal barang fisik ke stock_movements jika > 0
        if (!isService && normalizedStock > 0) {
            client.from("stock_movements")
                .insert(
                    StockMovementInsertDto(
                        inventoryItemId = inserted.id,
                        qtyChange = normalizedStock,
                        reason = "initial_stock",
                    )
                )
        }

        return inserted.id
    }

    override suspend fun updateItemDetails(
        workshopId: String,
        itemId: String,
        itemCode: String,
        name: String,
        sellPrice: Double,
        isService: Boolean,
        compatibleVehicleTypes: List<String>,
        compatibleModels: String?,
        description: String?,
    ) {
        val trimmedCode = itemCode.trim().uppercase()
        val trimmedName = name.trim()
        val safePrice = sellPrice.coerceAtLeast(0.0)
        val normalizedTypes = compatibleVehicleTypes
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("Universal") }
        val normalizedModels = compatibleModels?.trim()?.takeIf { it.isNotBlank() }
        val normalizedDescription = description?.trim()?.take(1_000)?.takeIf { it.isNotBlank() }

        fun buildBasePayload(includeCompat: Boolean, includeDescription: Boolean): JsonObject = buildJsonObject {
            put("item_code", trimmedCode)
            put("name", trimmedName)
            put("sell_price", safePrice)
            put("is_service", isService)
            if (isService) {
                // Item Jasa tidak memakai stok gudang, sehingga stock_quantity diset aman ke 0
                put("stock_quantity", 0)
            }
            if (includeCompat) {
                putJsonArray("compatible_vehicle_types") {
                    normalizedTypes.forEach { add(it) }
                }
                put("compatible_models", normalizedModels?.let { JsonPrimitive(it) } ?: JsonNull)
            }
            if (includeDescription) {
                put("description", normalizedDescription?.let { JsonPrimitive(it) } ?: JsonNull)
            }
        }

        updateWithFallback(
            itemId = itemId,
            workshopId = workshopId,
            payloads = listOf(
                buildBasePayload(includeCompat = true, includeDescription = true),
                buildBasePayload(includeCompat = true, includeDescription = false),
                buildBasePayload(includeCompat = false, includeDescription = false),
            ),
        )
    }

    override suspend fun softDeleteItem(
        itemId: String,
        workshopId: String,
    ) {
        val client = SupabaseClientProvider.client
        // Payload JsonObject eksplisit WAJIB dipakai agar {"is_active":false} selalu dikirim
        // (bukan {} akibat encodeDefaults = false pada DTO yang memiliki default value false).
        val softDeletePayload = buildJsonObject {
            put("is_active", false)
        }

        client.from("inventory_items")
            .update(softDeletePayload) {
                filter {
                    eq("id", itemId)
                    eq("workshop_id", workshopId)
                }
            }

        // Verifikasi pasca-update: pastikan item tidak lagi aktif (mendeteksi kegagalan senyap 0-row akibat RLS)
        val stillActive = runCatching {
            client.from("inventory_items")
                .select(columns = Columns.list("id")) {
                    filter {
                        eq("id", itemId)
                        eq("workshop_id", workshopId)
                        eq("is_active", true)
                    }
                    limit(1)
                }
                .decodeList<InventoryItemIdDto>()
                .isNotEmpty()
        }.getOrDefault(false)

        if (stillActive) {
            throw IllegalStateException(
                "Penghapusan ditolak oleh izin database. Pastikan role Owner/Admin diizinkan memperbarui inventory_items."
            )
        }
    }

    private suspend fun insertWithFallback(
        payloads: List<JsonObject>,
    ): InventoryItemIdDto {
        val client = SupabaseClientProvider.client
        var lastError: Exception? = null
        for (payload in payloads) {
            try {
                return client.from("inventory_items")
                    .insert(payload) {
                        select(columns = Columns.list("id"))
                    }
                    .decodeSingle<InventoryItemIdDto>()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!isMissingOptionalColumnError(e)) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gagal menambahkan item ke inventory.")
    }

    private suspend fun updateWithFallback(
        itemId: String,
        workshopId: String,
        payloads: List<JsonObject>,
    ) {
        val client = SupabaseClientProvider.client
        var lastError: Exception? = null
        for (payload in payloads) {
            try {
                client.from("inventory_items")
                    .update(payload) {
                        filter {
                            eq("id", itemId)
                            eq("workshop_id", workshopId)
                        }
                    }
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!isMissingOptionalColumnError(e)) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gagal memperbarui detail item inventory.")
    }

    private fun isMissingOptionalColumnError(error: Exception): Boolean {
        val message = error.message.orEmpty().lowercase()
        return message.contains("pgrst204") ||
            message.contains("42703") ||
            message.contains("schema cache") ||
            message.contains("column") ||
            message.contains("compatible_vehicle_types") ||
            message.contains("compatible_models") ||
            message.contains("description")
    }

    override suspend fun adjustStockWithMovement(
        workshopId: String,
        itemId: String,
        currentStock: Int,
        nextStock: Int,
        qtyChange: Int,
        reason: String,
    ) {
        val client = SupabaseClientProvider.client

        // 1. Update stok barang fisik pada bengkel aktif
        client.from("inventory_items")
            .update(StockQuantityUpdateDto(stockQuantity = nextStock)) {
                filter {
                    eq("id", itemId)
                    eq("workshop_id", workshopId)
                    eq("is_service", false)
                }
            }

        // 2. Catat baris baru di public.stock_movements (dengan compensating rollback bila gagal)
        try {
            client.from("stock_movements")
                .insert(
                    StockMovementInsertDto(
                        inventoryItemId = itemId,
                        qtyChange = qtyChange,
                        reason = reason,
                    )
                )
        } catch (movementError: Exception) {
            runCatching {
                client.from("inventory_items")
                    .update(StockQuantityUpdateDto(stockQuantity = currentStock)) {
                        filter {
                            eq("id", itemId)
                            eq("workshop_id", workshopId)
                            eq("is_service", false)
                        }
                    }
            }
            throw movementError
        }
    }

    override suspend fun getStockMovements(
        workshopId: String,
        limit: Long,
    ): List<StockMovementDto> {
        val selectColumns = Columns.raw(
            "id, inventory_item_id, transaction_id, qty_change, reason, created_at, " +
                "inventory_items!inner(id, name, item_code, workshop_id)"
        )

        return SupabaseClientProvider.client.from("stock_movements")
            .select(columns = selectColumns) {
                filter {
                    eq("inventory_items.workshop_id", workshopId)
                }
                order(column = "created_at", order = Order.DESCENDING)
                limit(limit)
            }
            .decodeList<StockMovementDto>()
            .toList()
    }
}
