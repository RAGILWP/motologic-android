package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.WorkOrderBookingItemDto
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

interface WorkOrderRepository {
    suspend fun getWorkOrders(
        workshopId: String,
        limit: Long = 100L,
    ): List<WorkOrderDto>

    suspend fun getWorkshopMechanics(): List<WorkshopMechanicDto>

    suspend fun createWorkOrder(
        workshopId: String,
        nopol: String,
        customerName: String?,
        whatsapp: String?,
        complaint: String,
        mechanicId: String?,
        vehicleBrand: String? = null,
        vehicleModel: String? = null,
        vehicleType: String? = null,
        odometerKm: Int? = null,
        scheduledDate: String? = null,
        scheduledTime: String? = null,
    )

    suspend fun claimWorkOrder(
        workOrderId: String,
        workshopId: String,
        mechanicId: String,
        statusDbValue: String,
    )

    suspend fun updateWorkOrderFrontOffice(
        workOrderId: String,
        workshopId: String,
        statusDbValue: String,
        mechanicId: String?,
        notes: String?,
        odometerKm: Int? = null,
        nextServiceNote: String? = null,
        nextServiceKm: Int? = null,
        nextServiceDate: String? = null,
        nextServiceEstimatedPrice: Long? = null,
        scheduledDate: String? = null,
        scheduledTime: String? = null,
        bookingItems: List<WorkOrderBookingItemDto>? = null,
        estimatedTotal: Long? = null,
        servicedComponents: List<String>? = null,
    )

    suspend fun updateWorkOrderMechanic(
        workOrderId: String,
        workshopId: String,
        statusDbValue: String,
        notes: String?,
        claimMechanicId: String?,
        odometerKm: Int? = null,
        nextServiceNote: String? = null,
        nextServiceKm: Int? = null,
        nextServiceDate: String? = null,
        nextServiceEstimatedPrice: Long? = null,
        bookingItems: List<WorkOrderBookingItemDto>? = null,
        estimatedTotal: Long? = null,
        servicedComponents: List<String>? = null,
    )
}

class SupabaseWorkOrderRepository : WorkOrderRepository {

    override suspend fun getWorkOrders(
        workshopId: String,
        limit: Long,
    ): List<WorkOrderDto> {
        val tahap4Columns = Columns.list(
            "id",
            "workshop_id",
            "nopol",
            "customer_name",
            "whatsapp",
            "complaint",
            "status",
            "mechanic_id",
            "notes",
            "transaction_id",
            "vehicle_brand",
            "vehicle_model",
            "vehicle_type",
            "odometer_km",
            "scheduled_date",
            "scheduled_time",
            "booking_items",
            "estimated_total",
            "serviced_components",
            "next_service_note",
            "next_service_km",
            "next_service_date",
            "next_service_estimated_price",
            "created_by",
            "created_at",
            "updated_at",
        )

        val tahap3Columns = Columns.list(
            "id",
            "workshop_id",
            "nopol",
            "customer_name",
            "whatsapp",
            "complaint",
            "status",
            "mechanic_id",
            "notes",
            "transaction_id",
            "vehicle_brand",
            "vehicle_model",
            "vehicle_type",
            "odometer_km",
            "scheduled_date",
            "scheduled_time",
            "booking_items",
            "estimated_total",
            "next_service_note",
            "next_service_km",
            "next_service_date",
            "next_service_estimated_price",
            "created_by",
            "created_at",
            "updated_at",
        )

        val tahap1Columns = Columns.list(
            "id",
            "workshop_id",
            "nopol",
            "customer_name",
            "whatsapp",
            "complaint",
            "status",
            "mechanic_id",
            "notes",
            "transaction_id",
            "vehicle_brand",
            "vehicle_model",
            "vehicle_type",
            "odometer_km",
            "next_service_note",
            "next_service_km",
            "next_service_date",
            "created_by",
            "created_at",
            "updated_at",
        )

        val vehicleOnlyColumns = Columns.list(
            "id",
            "workshop_id",
            "nopol",
            "customer_name",
            "whatsapp",
            "complaint",
            "status",
            "mechanic_id",
            "notes",
            "transaction_id",
            "vehicle_brand",
            "vehicle_model",
            "vehicle_type",
            "odometer_km",
            "created_by",
            "created_at",
            "updated_at",
        )

        val legacyColumns = Columns.list(
            "id",
            "workshop_id",
            "nopol",
            "customer_name",
            "whatsapp",
            "complaint",
            "status",
            "mechanic_id",
            "notes",
            "transaction_id",
            "created_by",
            "created_at",
            "updated_at",
        )

        suspend fun queryWith(columns: Columns): List<WorkOrderDto> =
            SupabaseClientProvider.client.from("work_orders")
                .select(columns = columns) {
                    filter {
                        eq("workshop_id", workshopId)
                    }
                    order(column = "created_at", order = Order.DESCENDING)
                    limit(limit)
                }
                .decodeList<WorkOrderDto>()
                .toList()

        val candidates = listOf(tahap4Columns, tahap3Columns, tahap1Columns, vehicleOnlyColumns, legacyColumns)
        var lastError: Exception? = null
        for (cols in candidates) {
            try {
                return queryWith(cols)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!isMissingOptionalColumnError(e)) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gagal memuat daftar Work Order.")
    }

    override suspend fun getWorkshopMechanics(): List<WorkshopMechanicDto> {
        return SupabaseClientProvider.client.postgrest
            .rpc("get_workshop_mechanics")
            .decodeList<WorkshopMechanicDto>()
            .filter { it.resolvedId.isNotBlank() }
            .toList()
    }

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
        val fullPayload = buildJsonObject {
            put("workshop_id", workshopId)
            put("nopol", nopol)
            put("customer_name", customerName?.let { JsonPrimitive(it) } ?: JsonNull)
            put("whatsapp", whatsapp?.let { JsonPrimitive(it) } ?: JsonNull)
            put("complaint", complaint)
            put("status", WorkOrderStatus.QUEUED.dbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("vehicle_brand", vehicleBrand?.let { JsonPrimitive(it) } ?: JsonNull)
            put("vehicle_model", vehicleModel?.let { JsonPrimitive(it) } ?: JsonNull)
            put("vehicle_type", vehicleType?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("scheduled_date", scheduledDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("scheduled_time", scheduledTime?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val vehiclePayload = buildJsonObject {
            put("workshop_id", workshopId)
            put("nopol", nopol)
            put("customer_name", customerName?.let { JsonPrimitive(it) } ?: JsonNull)
            put("whatsapp", whatsapp?.let { JsonPrimitive(it) } ?: JsonNull)
            put("complaint", complaint)
            put("status", WorkOrderStatus.QUEUED.dbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("vehicle_brand", vehicleBrand?.let { JsonPrimitive(it) } ?: JsonNull)
            put("vehicle_model", vehicleModel?.let { JsonPrimitive(it) } ?: JsonNull)
            put("vehicle_type", vehicleType?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val legacyPayload = buildJsonObject {
            put("workshop_id", workshopId)
            put("nopol", nopol)
            put("customer_name", customerName?.let { JsonPrimitive(it) } ?: JsonNull)
            put("whatsapp", whatsapp?.let { JsonPrimitive(it) } ?: JsonNull)
            put("complaint", complaint)
            put("status", WorkOrderStatus.QUEUED.dbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val payloads = listOf(fullPayload, vehiclePayload, legacyPayload)
        var lastError: Exception? = null
        for (payload in payloads) {
            try {
                SupabaseClientProvider.client.from("work_orders").insert(payload)
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!isMissingOptionalColumnError(e)) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gagal membuat Work Order baru.")
    }

    override suspend fun claimWorkOrder(
        workOrderId: String,
        workshopId: String,
        mechanicId: String,
        statusDbValue: String,
    ) {
        val payload = buildJsonObject {
            put("mechanic_id", mechanicId)
            put("status", statusDbValue)
        }

        SupabaseClientProvider.client.from("work_orders")
            .update(payload) {
                filter {
                    eq("id", workOrderId)
                    eq("workshop_id", workshopId)
                }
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
        val tahap4Payload = buildJsonObject {
            put("status", statusDbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_note", nextServiceNote?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_km", nextServiceKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_date", nextServiceDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_estimated_price", nextServiceEstimatedPrice?.let { JsonPrimitive(it) } ?: JsonNull)
            put("scheduled_date", scheduledDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("scheduled_time", scheduledTime?.let { JsonPrimitive(it) } ?: JsonNull)
            if (bookingItems != null) {
                putJsonArray("booking_items") {
                    bookingItems.forEach { item ->
                        addJsonObject {
                            put("id", item.id?.let { JsonPrimitive(it) } ?: JsonNull)
                            put("name", item.name)
                            put("qty", item.safeQty)
                            put("price", item.safePrice)
                            put("checked", item.checked)
                            put("is_service", item.isService)
                        }
                    }
                }
            }
            if (estimatedTotal != null) {
                put("estimated_total", estimatedTotal.coerceAtLeast(0L))
            }
            if (servicedComponents != null) {
                putJsonArray("serviced_components") {
                    servicedComponents.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { add(it) }
                }
            }
        }

        val tahap3Payload = buildJsonObject {
            put("status", statusDbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_note", nextServiceNote?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_km", nextServiceKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_date", nextServiceDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_estimated_price", nextServiceEstimatedPrice?.let { JsonPrimitive(it) } ?: JsonNull)
            put("scheduled_date", scheduledDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("scheduled_time", scheduledTime?.let { JsonPrimitive(it) } ?: JsonNull)
            if (bookingItems != null) {
                putJsonArray("booking_items") {
                    bookingItems.forEach { item ->
                        addJsonObject {
                            put("id", item.id?.let { JsonPrimitive(it) } ?: JsonNull)
                            put("name", item.name)
                            put("qty", item.safeQty)
                            put("price", item.safePrice)
                            put("checked", item.checked)
                            put("is_service", item.isService)
                        }
                    }
                }
            }
            if (estimatedTotal != null) {
                put("estimated_total", estimatedTotal.coerceAtLeast(0L))
            }
        }

        val tahap1Payload = buildJsonObject {
            put("status", statusDbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_note", nextServiceNote?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_km", nextServiceKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_date", nextServiceDate?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val midPayload = buildJsonObject {
            put("status", statusDbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        val legacyPayload = buildJsonObject {
            put("status", statusDbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        updateWithFallback(
            workOrderId = workOrderId,
            workshopId = workshopId,
            payloads = listOf(tahap4Payload, tahap3Payload, tahap1Payload, midPayload, legacyPayload),
        )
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
        val tahap4Payload = buildJsonObject {
            put("status", statusDbValue)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_note", nextServiceNote?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_km", nextServiceKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_date", nextServiceDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_estimated_price", nextServiceEstimatedPrice?.let { JsonPrimitive(it) } ?: JsonNull)
            if (bookingItems != null) {
                putJsonArray("booking_items") {
                    bookingItems.forEach { item ->
                        addJsonObject {
                            put("id", item.id?.let { JsonPrimitive(it) } ?: JsonNull)
                            put("name", item.name)
                            put("qty", item.safeQty)
                            put("price", item.safePrice)
                            put("checked", item.checked)
                            put("is_service", item.isService)
                        }
                    }
                }
            }
            if (estimatedTotal != null) {
                put("estimated_total", estimatedTotal.coerceAtLeast(0L))
            }
            if (servicedComponents != null) {
                putJsonArray("serviced_components") {
                    servicedComponents.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { add(it) }
                }
            }
            if (claimMechanicId != null) {
                put("mechanic_id", claimMechanicId)
            }
        }

        val tahap3Payload = buildJsonObject {
            put("status", statusDbValue)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_note", nextServiceNote?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_km", nextServiceKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_date", nextServiceDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_estimated_price", nextServiceEstimatedPrice?.let { JsonPrimitive(it) } ?: JsonNull)
            if (bookingItems != null) {
                putJsonArray("booking_items") {
                    bookingItems.forEach { item ->
                        addJsonObject {
                            put("id", item.id?.let { JsonPrimitive(it) } ?: JsonNull)
                            put("name", item.name)
                            put("qty", item.safeQty)
                            put("price", item.safePrice)
                            put("checked", item.checked)
                            put("is_service", item.isService)
                        }
                    }
                }
            }
            if (estimatedTotal != null) {
                put("estimated_total", estimatedTotal.coerceAtLeast(0L))
            }
            if (claimMechanicId != null) {
                put("mechanic_id", claimMechanicId)
            }
        }

        val tahap1Payload = buildJsonObject {
            put("status", statusDbValue)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_note", nextServiceNote?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_km", nextServiceKm?.let { JsonPrimitive(it) } ?: JsonNull)
            put("next_service_date", nextServiceDate?.let { JsonPrimitive(it) } ?: JsonNull)
            if (claimMechanicId != null) {
                put("mechanic_id", claimMechanicId)
            }
        }

        val midPayload = buildJsonObject {
            put("status", statusDbValue)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            put("odometer_km", odometerKm?.let { JsonPrimitive(it) } ?: JsonNull)
            if (claimMechanicId != null) {
                put("mechanic_id", claimMechanicId)
            }
        }

        val legacyPayload = buildJsonObject {
            put("status", statusDbValue)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            if (claimMechanicId != null) {
                put("mechanic_id", claimMechanicId)
            }
        }

        updateWithFallback(
            workOrderId = workOrderId,
            workshopId = workshopId,
            payloads = listOf(tahap4Payload, tahap3Payload, tahap1Payload, midPayload, legacyPayload),
        )
    }

    private suspend fun updateWithFallback(
        workOrderId: String,
        workshopId: String,
        payloads: List<JsonObject>,
    ) {
        var lastError: Exception? = null
        for (payload in payloads) {
            try {
                SupabaseClientProvider.client.from("work_orders")
                    .update(payload) {
                        filter {
                            eq("id", workOrderId)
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
        throw lastError ?: IllegalStateException("Gagal memperbarui Work Order.")
    }

    private fun isMissingOptionalColumnError(error: Exception): Boolean {
        val message = error.message.orEmpty().lowercase()
        return message.contains("pgrst204") ||
            message.contains("42703") ||
            message.contains("schema cache") ||
            message.contains("column") ||
            message.contains("vehicle_brand") ||
            message.contains("vehicle_model") ||
            message.contains("vehicle_type") ||
            message.contains("odometer_km") ||
            message.contains("scheduled_date") ||
            message.contains("scheduled_time") ||
            message.contains("booking_items") ||
            message.contains("estimated_total") ||
            message.contains("serviced_components") ||
            message.contains("next_service_note") ||
            message.contains("next_service_km") ||
            message.contains("next_service_date") ||
            message.contains("next_service_estimated_price")
    }
}
