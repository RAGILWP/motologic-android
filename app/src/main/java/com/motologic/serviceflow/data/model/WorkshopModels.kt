package com.motologic.serviceflow.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class WorkshopRole(val dbValue: String, val displayLabel: String) {
    OWNER("owner", "Owner Bengkel"),
    ADMIN("admin", "Admin Bengkel"),
    CASHIER("cashier", "Kasir"),
    MECHANIC("mechanic", "Mekanik");

    val canUsePos: Boolean
        get() = this == OWNER || this == ADMIN || this == CASHIER

    val canViewRevenue: Boolean
        get() = this == OWNER || this == ADMIN

    val canManageStock: Boolean
        get() = this == OWNER || this == ADMIN

    val canManageWorkOrders: Boolean
        get() = this == OWNER || this == ADMIN || this == CASHIER

    companion object {
        fun fromDbValue(raw: String?): WorkshopRole? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.dbValue == normalized }
        }
    }
}

enum class CatalogFilter(val label: String) {
    ALL("Semua"),
    SPAREPART("Sparepart"),
    SERVICE("Jasa"),
}

enum class PaymentMethod(val dbValue: String, val label: String) {
    CASH("cash", "Tunai"),
    QRIS("qris", "QRIS"),
    TRANSFER("transfer", "Transfer");

    companion object {
        fun fromDbValue(raw: String?): PaymentMethod? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.dbValue == normalized }
        }

        fun formatDisplay(raw: String?): String? {
            val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            return fromDbValue(trimmed)?.label ?: trimmed.uppercase()
        }
    }
}

enum class StockMovementDirection(val label: String) {
    IN("Stok Masuk (+)"),
    OUT("Penyesuaian (−)"),
}

enum class StockMovementReasonOption(val dbKey: String, val label: String) {
    RESTOCK("restock", "Restock"),
    ADJUSTMENT("adjustment", "Penyesuaian"),
    RETURN("return", "Retur"),
}

enum class MovementBadgeType {
    IN_GREEN,
    OUT_RED,
    ADJUST_AMBER,
}

enum class WorkOrderStatus(val dbValue: String, val label: String) {
    QUEUED("queued", "Antre"),
    IN_PROGRESS("in_progress", "Dikerjakan"),
    DONE("done", "Selesai"),
    CANCELLED("cancelled", "Dibatalkan");

    companion object {
        fun fromDbValue(raw: String?): WorkOrderStatus {
            val normalized = raw?.trim()?.lowercase()
            return entries.firstOrNull { it.dbValue == normalized } ?: QUEUED
        }
    }
}

enum class WorkOrderFilter(val label: String, val status: WorkOrderStatus?) {
    ALL("Semua", null),
    QUEUED("Antre", WorkOrderStatus.QUEUED),
    IN_PROGRESS("Dikerjakan", WorkOrderStatus.IN_PROGRESS),
    DONE("Selesai", WorkOrderStatus.DONE),
}

data class CartItem(
    val item: InventoryItemDto,
    val quantity: Int,
) {
    val subtotal: Double
        get() = item.sellPrice * quantity
}

data class ReceiptLineItem(
    val name: String,
    val quantity: Int,
    val unitPrice: Double,
) {
    val subtotal: Double
        get() = unitPrice * quantity
}

data class CheckoutReceipt(
    val transactionId: String,
    val nopol: String,
    val whatsapp: String?,
    val paymentMethodLabel: String,
    val totalAmount: Double,
    val items: List<ReceiptLineItem>,
    val linkWarning: String? = null,
)

@Serializable
data class WorkshopMemberDto(
    @SerialName("workshop_id")
    val workshopId: String,
    @SerialName("role")
    val role: String,
)

@Serializable
data class WorkshopDto(
    @SerialName("id")
    val id: String,
    @SerialName("name")
    val name: String? = null,
)

@Serializable
data class WorkshopMechanicDto(
    @SerialName("profile_id")
    val profileId: String? = null,
    @SerialName("id")
    val id: String? = null,
    @SerialName("full_name")
    val fullName: String? = null,
    @SerialName("name")
    val name: String? = null,
    @SerialName("role")
    val role: String? = null,
) {
    val resolvedId: String
        get() = profileId?.trim()?.takeIf { it.isNotBlank() } ?: id?.trim().orEmpty()

    val displayName: String
        get() = fullName?.trim()?.takeIf { it.isNotBlank() }
            ?: name?.trim()?.takeIf { it.isNotBlank() }
            ?: "Mekanik (${resolvedId.take(6)})"
}

@Serializable
data class WorkOrderDto(
    @SerialName("id")
    val id: String,
    @SerialName("workshop_id")
    val workshopId: String = "",
    @SerialName("nopol")
    val nopol: String = "-",
    @SerialName("customer_name")
    val customerName: String? = null,
    @SerialName("whatsapp")
    val whatsapp: String? = null,
    @SerialName("complaint")
    val complaint: String = "",
    @SerialName("status")
    val status: String = "queued",
    @SerialName("mechanic_id")
    val mechanicId: String? = null,
    @SerialName("notes")
    val notes: String? = null,
    @SerialName("transaction_id")
    val transactionId: String? = null,
    @SerialName("created_by")
    val createdBy: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null,
) {
    val parsedStatus: WorkOrderStatus
        get() = WorkOrderStatus.fromDbValue(status)

    val shortCode: String
        get() = "WO-${id.take(6).uppercase()}"

    val displayNopol: String
        get() = nopol.trim().takeIf { it.isNotBlank() && it != "-" } ?: "TANPA PLAT"

    val displayCustomerName: String?
        get() = customerName?.trim()?.takeIf { it.isNotBlank() && it != "-" }

    val displayWhatsapp: String?
        get() = whatsapp?.trim()?.takeIf { it.isNotBlank() && it != "-" }

    val displayNotes: String?
        get() = notes?.trim()?.takeIf { it.isNotBlank() }

    val isPaid: Boolean
        get() = !transactionId.isNullOrBlank()
}

@Serializable
data class InventoryItemDto(
    @SerialName("id")
    val id: String,
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("stock_quantity")
    val stockQuantity: Int = 0,
    @SerialName("sell_price")
    val sellPrice: Double = 0.0,
    @SerialName("is_service")
    val isService: Boolean = false,
    @SerialName("is_active")
    val isActive: Boolean = true,
)

@Serializable
data class StockQuantityUpdateDto(
    @SerialName("stock_quantity")
    val stockQuantity: Int,
)

@Serializable
data class StockMovementInsertDto(
    @SerialName("inventory_item_id")
    val inventoryItemId: String,
    @SerialName("qty_change")
    val qtyChange: Int,
    @SerialName("reason")
    val reason: String,
)

@Serializable
data class StockMovementItemRefDto(
    @SerialName("id")
    val id: String = "",
    @SerialName("name")
    val name: String = "Barang",
    @SerialName("item_code")
    val itemCode: String = "-",
    @SerialName("workshop_id")
    val workshopId: String = "",
)

@Serializable
data class StockMovementDto(
    @SerialName("id")
    val id: String,
    @SerialName("inventory_item_id")
    val inventoryItemId: String,
    @SerialName("transaction_id")
    val transactionId: String? = null,
    @SerialName("qty_change")
    val qtyChange: Int = 0,
    @SerialName("reason")
    val reason: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("inventory_items")
    val inventoryItem: StockMovementItemRefDto? = null,
) {
    val itemName: String
        get() = inventoryItem?.name?.takeIf { it.isNotBlank() } ?: "Barang Tidak Dikenal"

    val itemCode: String
        get() = inventoryItem?.itemCode?.takeIf { it.isNotBlank() } ?: "-"

    val formattedDelta: String
        get() = if (qtyChange > 0) "+$qtyChange" else qtyChange.toString()

    val parsedNote: String?
        get() {
            val raw = reason?.trim().orEmpty()
            val match = Regex("^(?:restock|adjustment|initial_stock|return|sale)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)
                .find(raw)
            return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

    val reasonLabel: String
        get() {
            val lowered = reason?.trim()?.lowercase().orEmpty()
            return when {
                lowered.startsWith("adjustment") || lowered.contains("penyesuaian") || lowered.contains("opname") -> "Penyesuaian"
                lowered.startsWith("return") || lowered.contains("retur") -> "Retur"
                lowered.startsWith("sale") || lowered.contains("terjual") || (transactionId != null && qtyChange < 0) -> "Terjual"
                lowered.startsWith("initial_stock") -> "Stok Awal"
                lowered.startsWith("restock") || qtyChange > 0 -> "Restock / Masuk"
                else -> "Keluar"
            }
        }

    val badgeType: MovementBadgeType
        get() {
            val lowered = reason?.trim()?.lowercase().orEmpty()
            return when {
                lowered.startsWith("adjustment") ||
                    lowered.contains("penyesuaian") ||
                    lowered.contains("opname") ||
                    lowered.startsWith("return") ||
                    lowered.contains("retur") -> MovementBadgeType.ADJUST_AMBER

                lowered.startsWith("sale") ||
                    lowered.contains("terjual") ||
                    (transactionId != null && qtyChange < 0) ||
                    qtyChange < 0 -> MovementBadgeType.OUT_RED

                else -> MovementBadgeType.IN_GREEN
            }
        }
}

@Serializable
data class TransactionItemDto(
    @SerialName("id")
    val id: String = "",
    @SerialName("snapshot_name")
    val snapshotName: String = "Item",
    @SerialName("snapshot_price")
    val snapshotPrice: Double = 0.0,
    @SerialName("quantity")
    val quantity: Int = 0,
) {
    val subtotal: Double
        get() = snapshotPrice * quantity
}

@Serializable
data class TransactionReceiptDto(
    @SerialName("total_amount")
    val totalAmount: Double = 0.0,
    @SerialName("payment_method")
    val paymentMethod: String? = null,
    @SerialName("transaction_items")
    val items: List<TransactionItemDto> = emptyList(),
)

@Serializable
data class TransactionHistoryDto(
    @SerialName("id")
    val id: String,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("nopol")
    val nopol: String? = null,
    @SerialName("whatsapp")
    val whatsapp: String? = null,
    @SerialName("total_amount")
    val totalAmount: Double = 0.0,
    @SerialName("status")
    val status: String? = null,
    @SerialName("payment_method")
    val paymentMethod: String? = null,
    @SerialName("transaction_items")
    val items: List<TransactionItemDto> = emptyList(),
) {
    val shortCode: String
        get() = "#${id.take(8).uppercase()}"

    val displayNopol: String
        get() = nopol?.trim()?.takeIf { it.isNotBlank() && it != "-" } ?: "TANPA PLAT"

    val displayWhatsapp: String?
        get() = whatsapp?.trim()?.takeIf { it.isNotBlank() && it != "-" }

    val displayPaymentMethod: String?
        get() = PaymentMethod.formatDisplay(paymentMethod)
}
