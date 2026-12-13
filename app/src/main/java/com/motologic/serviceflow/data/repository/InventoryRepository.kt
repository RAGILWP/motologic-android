package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.StockMovementDto
import com.motologic.serviceflow.data.model.StockMovementInsertDto
import com.motologic.serviceflow.data.model.StockQuantityUpdateDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order

interface InventoryRepository {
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
