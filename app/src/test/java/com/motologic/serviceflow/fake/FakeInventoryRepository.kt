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

data class RecordedCreatedItem(
    val id: String,
    val workshopId: String,
    val itemCode: String,
    val name: String,
    val sellPrice: Double,
    val initialStock: Int,
    val isService: Boolean,
    val compatibleVehicleTypes: List<String> = listOf("Universal"),
    val compatibleModels: String? = null,
    val description: String? = null,
)

data class RecordedUpdatedItem(
    val workshopId: String,
    val itemId: String,
    val itemCode: String,
    val name: String,
    val sellPrice: Double,
    val isService: Boolean,
    val compatibleVehicleTypes: List<String> = listOf("Universal"),
    val compatibleModels: String? = null,
    val description: String? = null,
)

data class RecordedSoftDelete(
    val itemId: String,
    val workshopId: String,
)

class FakeInventoryRepository : InventoryRepository {

    val createdItems = mutableListOf<RecordedCreatedItem>()
    val updatedItems = mutableListOf<RecordedUpdatedItem>()
    val softDeletedItems = mutableListOf<RecordedSoftDelete>()
    val recordedAdjustments = mutableListOf<RecordedStockAdjustment>()
    var movementsByWorkshop: MutableMap<String, List<StockMovementDto>> = mutableMapOf()

    var createError: Throwable? = null
    var updateError: Throwable? = null
    var deleteError: Throwable? = null
    var adjustError: Throwable? = null
    var movementsError: Throwable? = null

    private var idSeq = 1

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
        createError?.let { throw it }
        val newId = "new-item-${idSeq++}"
        createdItems.add(
            RecordedCreatedItem(
                id = newId,
                workshopId = workshopId,
                itemCode = itemCode.trim().uppercase(),
                name = name.trim(),
                sellPrice = sellPrice,
                initialStock = if (isService) 0 else initialStock,
                isService = isService,
                compatibleVehicleTypes = compatibleVehicleTypes.ifEmpty { listOf("Universal") },
                compatibleModels = compatibleModels?.trim()?.takeIf { it.isNotBlank() },
                description = description?.trim()?.takeIf { it.isNotBlank() },
            )
        )
        return newId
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
        updateError?.let { throw it }
        updatedItems.add(
            RecordedUpdatedItem(
                workshopId = workshopId,
                itemId = itemId,
                itemCode = itemCode.trim().uppercase(),
                name = name.trim(),
                sellPrice = sellPrice,
                isService = isService,
                compatibleVehicleTypes = compatibleVehicleTypes.ifEmpty { listOf("Universal") },
                compatibleModels = compatibleModels?.trim()?.takeIf { it.isNotBlank() },
                description = description?.trim()?.takeIf { it.isNotBlank() },
            )
        )
    }

    override suspend fun softDeleteItem(
        itemId: String,
        workshopId: String,
    ) {
        deleteError?.let { throw it }
        softDeletedItems.add(
            RecordedSoftDelete(
                itemId = itemId,
                workshopId = workshopId,
            )
        )
    }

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
