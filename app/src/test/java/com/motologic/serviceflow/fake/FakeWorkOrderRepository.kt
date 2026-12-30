package com.motologic.serviceflow.fake

import com.motologic.serviceflow.data.model.WorkOrderBookingItemDto
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.repository.WorkOrderRepository

class FakeWorkOrderRepository : WorkOrderRepository {

    val storedWorkOrders = mutableListOf<WorkOrderDto>()
    var mechanics: List<WorkshopMechanicDto> = emptyList()

    var loadError: Throwable? = null
    var createError: Throwable? = null
    var updateError: Throwable? = null
    var claimError: Throwable? = null

    var createCallCount: Int = 0
        private set
    var frontOfficeUpdateCount: Int = 0
        private set
    var mechanicUpdateCount: Int = 0
        private set
    var claimCallCount: Int = 0
        private set

    override suspend fun getWorkOrders(
        workshopId: String,
        limit: Long,
    ): List<WorkOrderDto> {
        loadError?.let { throw it }
        return storedWorkOrders
            .filter { it.workshopId == workshopId }
            .take(limit.toInt())
            .toList()
    }

    override suspend fun getWorkshopMechanics(): List<WorkshopMechanicDto> = mechanics.toList()

    override suspend fun createWorkOrder(
        workshopId: String,
        nopol: String,
        customerName: String?,
        whatsapp: String?,
        complaint: String,
        mechanicId: String?,
        vehicleBrand: String?,
        vehicleModel: String?,
        vehicleType: String?,
        odometerKm: Int?,
        scheduledDate: String?,
        scheduledTime: String?,
    ) {
        createCallCount++
        createError?.let { throw it }
        storedWorkOrders.add(
            0,
            WorkOrderDto(
                id = "wo-${storedWorkOrders.size + 1}",
                workshopId = workshopId,
                nopol = nopol,
                customerName = customerName,
                whatsapp = whatsapp,
                complaint = complaint,
                status = WorkOrderStatus.QUEUED.dbValue,
                mechanicId = mechanicId,
                vehicleBrand = vehicleBrand,
                vehicleModel = vehicleModel,
                vehicleType = vehicleType,
                odometerKm = odometerKm,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
            ),
        )
    }

    override suspend fun claimWorkOrder(
        workOrderId: String,
        workshopId: String,
        mechanicId: String,
        statusDbValue: String,
    ) {
        claimCallCount++
        claimError?.let { throw it }
        val idx = storedWorkOrders.indexOfFirst { it.id == workOrderId && it.workshopId == workshopId }
        if (idx >= 0) {
            storedWorkOrders[idx] = storedWorkOrders[idx].copy(
                mechanicId = mechanicId,
                status = statusDbValue,
            )
        }
    }

    override suspend fun updateWorkOrderFrontOffice(
        workOrderId: String,
        workshopId: String,
        statusDbValue: String,
        mechanicId: String?,
        notes: String?,
        odometerKm: Int?,
        nextServiceNote: String?,
        nextServiceKm: Int?,
        nextServiceDate: String?,
        nextServiceEstimatedPrice: Long?,
        scheduledDate: String?,
        scheduledTime: String?,
        bookingItems: List<WorkOrderBookingItemDto>?,
        estimatedTotal: Long?,
        servicedComponents: List<String>?,
    ) {
        frontOfficeUpdateCount++
        updateError?.let { throw it }
        val idx = storedWorkOrders.indexOfFirst { it.id == workOrderId && it.workshopId == workshopId }
        if (idx >= 0) {
            val existing = storedWorkOrders[idx]
            storedWorkOrders[idx] = existing.copy(
                status = statusDbValue,
                mechanicId = mechanicId,
                notes = notes,
                odometerKm = odometerKm,
                nextServiceNote = nextServiceNote,
                nextServiceKm = nextServiceKm,
                nextServiceDate = nextServiceDate,
                nextServiceEstimatedPrice = nextServiceEstimatedPrice,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
                bookingItems = bookingItems ?: existing.bookingItems,
                estimatedTotal = estimatedTotal ?: existing.estimatedTotal,
                servicedComponents = servicedComponents ?: existing.servicedComponents,
            )
        }
    }

    override suspend fun updateWorkOrderMechanic(
        workOrderId: String,
        workshopId: String,
        statusDbValue: String,
        notes: String?,
        claimMechanicId: String?,
        odometerKm: Int?,
        nextServiceNote: String?,
        nextServiceKm: Int?,
        nextServiceDate: String?,
        nextServiceEstimatedPrice: Long?,
        bookingItems: List<WorkOrderBookingItemDto>?,
        estimatedTotal: Long?,
        servicedComponents: List<String>?,
    ) {
        mechanicUpdateCount++
        updateError?.let { throw it }
        val idx = storedWorkOrders.indexOfFirst { it.id == workOrderId && it.workshopId == workshopId }
        if (idx >= 0) {
            val existing = storedWorkOrders[idx]
            storedWorkOrders[idx] = existing.copy(
                status = statusDbValue,
                notes = notes,
                mechanicId = claimMechanicId ?: existing.mechanicId,
                odometerKm = odometerKm,
                nextServiceNote = nextServiceNote,
                nextServiceKm = nextServiceKm,
                nextServiceDate = nextServiceDate,
                nextServiceEstimatedPrice = nextServiceEstimatedPrice,
                bookingItems = bookingItems ?: existing.bookingItems,
                estimatedTotal = estimatedTotal ?: existing.estimatedTotal,
                servicedComponents = servicedComponents ?: existing.servicedComponents,
            )
        }
    }
}
