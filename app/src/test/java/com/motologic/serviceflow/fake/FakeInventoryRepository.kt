package com.motologic.serviceflow.fake

import com.motologic.serviceflow.data.model.StockMovementDto
import com.motologic.serviceflow.data.repository.InventoryRepository

data class RecordedStockAdjustment(
    val workshopId: String,
    val itemId: String,
    val currentStock: Int,
    val nextStock: Int,
    val qtyChange: Int,
    val reason: String,
)

class FakeInventoryRepository : InventoryRepository {

    val recordedAdjustments = mutableListOf<RecordedStockAdjustment>()
    var movementsByWorkshop: MutableMap<String, List<StockMovementDto>> = mutableMapOf()
    var adjustError: Throwable? = null
    var movementsError: Throwable? = null

    override suspend fun adjustStockWithMovement(
        workshopId: String,
        itemId: String,
        currentStock: Int,
        nextStock: Int,
        qtyChange: Int,
        reason: String,
    ) {
        adjustError?.let { throw it }
        recordedAdjustments.add(
            RecordedStockAdjustment(
                workshopId = workshopId,
                itemId = itemId,
                currentStock = currentStock,
                nextStock = nextStock,
                qtyChange = qtyChange,
                reason = reason,
            )
        )
    }

    override suspend fun getStockMovements(
        workshopId: String,
        limit: Long,
    ): List<StockMovementDto> {
        movementsError?.let { throw it }
        return (movementsByWorkshop[workshopId] ?: emptyList())
            .take(limit.toInt())
            .toList()
    }
}
