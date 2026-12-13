package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
    )

    suspend fun updateWorkOrderMechanic(
        workOrderId: String,
        workshopId: String,
        statusDbValue: String,
        notes: String?,
        claimMechanicId: String?,
    )
}

class SupabaseWorkOrderRepository : WorkOrderRepository {

    override suspend fun getWorkOrders(
        workshopId: String,
        limit: Long,
    ): List<WorkOrderDto> {
        val selectColumns = Columns.list(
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

        return SupabaseClientProvider.client.from("work_orders")
            .select(columns = selectColumns) {
                filter {
                    eq("workshop_id", workshopId)
                }
                order(column = "created_at", order = Order.DESCENDING)
                limit(limit)
            }
            .decodeList<WorkOrderDto>()
            .toList()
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
    ) {
        val payload = buildJsonObject {
            put("workshop_id", workshopId)
            put("nopol", nopol)
            put("customer_name", customerName?.let { JsonPrimitive(it) } ?: JsonNull)
            put("whatsapp", whatsapp?.let { JsonPrimitive(it) } ?: JsonNull)
            put("complaint", complaint)
            put("status", WorkOrderStatus.QUEUED.dbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        SupabaseClientProvider.client.from("work_orders").insert(payload)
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
    ) {
        val payload = buildJsonObject {
            put("status", statusDbValue)
            put("mechanic_id", mechanicId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
        }

        SupabaseClientProvider.client.from("work_orders")
            .update(payload) {
                filter {
                    eq("id", workOrderId)
                    eq("workshop_id", workshopId)
                }
            }
    }

    override suspend fun updateWorkOrderMechanic(
        workOrderId: String,
        workshopId: String,
        statusDbValue: String,
        notes: String?,
        claimMechanicId: String?,
    ) {
        val payload = buildJsonObject {
            put("status", statusDbValue)
            put("notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
            if (claimMechanicId != null) {
                put("mechanic_id", claimMechanicId)
            }
        }

        SupabaseClientProvider.client.from("work_orders")
            .update(payload) {
                filter {
                    eq("id", workOrderId)
                    eq("workshop_id", workshopId)
                }
            }
    }
}
