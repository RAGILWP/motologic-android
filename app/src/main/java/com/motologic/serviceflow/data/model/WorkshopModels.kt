package com.motologic.serviceflow.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val idNumberLocale: Locale = Locale.forLanguageTag("id-ID")
private val idDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", idNumberLocale)

val WORK_ORDER_VEHICLE_TYPES: List<String> = listOf(
    "Skutik",
    "Maxi",
    "Bebek",
    "Sport",
    "Trail",
)

val INVENTORY_VEHICLE_TYPE_OPTIONS: List<String> = listOf(
    "Universal",
    "Skutik",
    "Maxi",
    "Bebek",
    "Sport",
    "Trail",
)

val WORK_ORDER_NEXT_SERVICE_PRESETS: List<String> = listOf(
    "Ganti Oli Mesin",
    "Servis CVT / Rantai",
    "Cek Kampas Rem",
    "Tune Up",
    "Ganti Busi",
)

val WORK_ORDER_SCHEDULE_TIME_SLOTS: List<String> = listOf(
    "09:00",
    "10:00",
    "13:00",
    "15:00",
)

val NON_MATIC_SERVICED_COMPONENT_OPTIONS: List<String> = listOf(
    "Oli Mesin",
    "Rantai & Gir",
    "Busi",
    "Kampas Rem",
    "Filter Udara",
    "Aki",
    "Ban",
)

val MATIC_SERVICED_COMPONENT_OPTIONS: List<String> = listOf(
    "Oli Mesin",
    "CVT",
    "Oli Gardan",
    "Busi",
    "Kampas Rem",
    "Filter Udara",
    "Aki",
    "Ban",
)

fun isNonMaticVehicleType(vehicleType: String?): Boolean {
    val normalized = vehicleType?.trim()?.lowercase().orEmpty()
    return normalized == "trail" ||
        normalized == "sport" ||
        normalized == "bebek" ||
        normalized == "underbone"
}

fun servicedComponentOptionsForVehicleType(vehicleType: String?): List<String> =
    if (isNonMaticVehicleType(vehicleType)) {
        NON_MATIC_SERVICED_COMPONENT_OPTIONS
    } else {
        MATIC_SERVICED_COMPONENT_OPTIONS
    }

/**
 * Fungsi murni untuk menyimpulkan komponen motor yang diservis dari daftar item checklist
 * yang tercentang, disesuaikan dengan tipe bodi motor (Trail/Sport/Bebek tidak pernah
 * menghasilkan CVT atau Oli Gardan).
 */
fun inferServicedComponentsFromItems(
    items: List<WorkOrderBookingItemDto>,
    vehicleType: String?,
): List<String> {
    val allowed = servicedComponentOptionsForVehicleType(vehicleType)
    val allowedSet = allowed.toSet()
    val detected = linkedSetOf<String>()

    items.filter { it.checked && it.name.isNotBlank() }.forEach { item ->
        val lowered = item.name.lowercase()
        val isGearOil = lowered.contains("oli gardan") ||
            lowered.contains("gear oil") ||
            lowered.contains("gardan")
        if (isGearOil && "Oli Gardan" in allowedSet) {
            detected.add("Oli Gardan")
        }
        val isEngineOil = (lowered.contains("oli") || lowered.contains("oil")) && !isGearOil
        if (isEngineOil && "Oli Mesin" in allowedSet) {
            detected.add("Oli Mesin")
        }
        if ((lowered.contains("rantai") || lowered.contains("gir") || lowered.contains("chain")) &&
            "Rantai & Gir" in allowedSet
        ) {
            detected.add("Rantai & Gir")
        }
        if ((lowered.contains("cvt") || lowered.contains("belt") || lowered.contains("roller")) &&
            "CVT" in allowedSet
        ) {
            detected.add("CVT")
        }
        if ((lowered.contains("busi") || lowered.contains("spark")) && "Busi" in allowedSet) {
            detected.add("Busi")
        }
        if ((lowered.contains("kampas") || lowered.contains("rem") || lowered.contains("brake")) &&
            "Kampas Rem" in allowedSet
        ) {
            detected.add("Kampas Rem")
        }
        if ((lowered.contains("filter") || lowered.contains("saringan")) && "Filter Udara" in allowedSet) {
            detected.add("Filter Udara")
        }
        if ((lowered.contains("aki") || lowered.contains("accu") || lowered.contains("battery")) &&
            "Aki" in allowedSet
        ) {
            detected.add("Aki")
        }
        if ((Regex("\\bban\\b").containsMatchIn(lowered) || lowered.contains("tire")) &&
            "Ban" in allowedSet
        ) {
            detected.add("Ban")
        }
    }

    return allowed.filter { it in detected }
}

fun formatIndonesianDate(isoDate: String?): String? {
    val trimmed = isoDate?.trim()?.takeIf { it.isNotBlank() && it != "-" } ?: return null
    val datePart = trimmed.take(10)
    return runCatching {
        LocalDate.parse(datePart).format(idDateFormatter)
    }.getOrElse {
        trimmed
    }
}

fun formatIndonesianKm(km: Int?): String? {
    val valid = km?.takeIf { it >= 0 } ?: return null
    val formatted = NumberFormat.getIntegerInstance(idNumberLocale).format(valid)
    return "$formatted km"
}

fun formatIndonesianRupiah(amount: Long?): String? {
    val valid = amount?.takeIf { it >= 0L } ?: return null
    val formatted = NumberFormat.getIntegerInstance(idNumberLocale).format(valid)
    return "Rp $formatted"
}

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

enum class InventoryFilter(val label: String) {
    ALL("Semua"),
    SPAREPART("Sparepart"),
    SERVICE("Jasa"),
    LOW_STOCK("Stok Menipis"),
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
data class WorkOrderBookingItemDto(
    @SerialName("id")
    val id: String? = null,
    @SerialName("name")
    val name: String = "",
    @SerialName("qty")
    val qty: Int = 1,
    @SerialName("price")
    val price: Long = 0L,
    @SerialName("checked")
    val checked: Boolean = true,
    @SerialName("is_service")
    val isService: Boolean = false,
) {
    val safeQty: Int
        get() = qty.coerceAtLeast(1)

    val safePrice: Long
        get() = price.coerceAtLeast(0L)

    val subtotal: Long
        get() = safePrice * safeQty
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
    @SerialName("vehicle_brand")
    val vehicleBrand: String? = null,
    @SerialName("vehicle_model")
    val vehicleModel: String? = null,
    @SerialName("vehicle_type")
    val vehicleType: String? = null,
    @SerialName("odometer_km")
    val odometerKm: Int? = null,
    @SerialName("scheduled_date")
    val scheduledDate: String? = null,
    @SerialName("scheduled_time")
    val scheduledTime: String? = null,
    @SerialName("booking_items")
    val bookingItems: List<WorkOrderBookingItemDto>? = null,
    @SerialName("estimated_total")
    val estimatedTotal: Long? = null,
    @SerialName("serviced_components")
    val servicedComponents: List<String>? = null,
    @SerialName("next_service_note")
    val nextServiceNote: String? = null,
    @SerialName("next_service_km")
    val nextServiceKm: Int? = null,
    @SerialName("next_service_date")
    val nextServiceDate: String? = null,
    @SerialName("next_service_estimated_price")
    val nextServiceEstimatedPrice: Long? = null,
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

    val displayVehicleName: String?
        get() {
            val parts = listOfNotNull(
                vehicleBrand?.trim()?.takeIf { it.isNotBlank() && it != "-" },
                vehicleModel?.trim()?.takeIf { it.isNotBlank() && it != "-" },
            )
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
        }

    val displayVehicleType: String?
        get() = vehicleType?.trim()?.takeIf { it.isNotBlank() && it != "-" }

    val displayOdometer: String?
        get() = formatIndonesianKm(odometerKm)

    val displayVehicleSummary: String?
        get() {
            val parts = listOfNotNull(
                displayVehicleName,
                displayVehicleType,
                displayOdometer,
            )
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        }

    val displayScheduledSlot: String?
        get() {
            val datePart = formatIndonesianDate(scheduledDate)
            val rawTime = scheduledTime?.trim()?.takeIf { it.isNotBlank() && it != "-" }
            val timePart = rawTime?.let { t ->
                if (t.endsWith("WIB", ignoreCase = true)) t else "$t WIB"
            }
            val parts = listOfNotNull(datePart, timePart)
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        }

    val displayBookingItems: List<WorkOrderBookingItemDto>
        get() = bookingItems.orEmpty().filter { it.name.isNotBlank() }

    val displayServicedComponents: List<String>
        get() = servicedComponents.orEmpty()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    /**
     * Keluhan murni pelanggan tanpa bagian daftar keranjang/item pesanan jika rincian item sudah tampil di blok checklist.
     */
    val displayCleanComplaint: String
        get() {
            val raw = complaint.trim()
            if (raw.isBlank()) return "-"
            if (displayBookingItems.isEmpty()) return raw
            // Potong blok multi-baris "Item Pilihan Konsumen:" atau "Keranjang:" jika ada
            val linesBeforeItemSection = raw.lines()
                .takeWhile { line ->
                    val t = line.trim()
                    !t.startsWith("Item Pilihan Konsumen", ignoreCase = true) &&
                        !t.startsWith("Keranjang:", ignoreCase = true)
                }
                .joinToString("\n")
                .trim()
            val cleanedParts = linesBeforeItemSection.split("•")
                .map { it.trim() }
                .filter {
                    it.isNotBlank() &&
                        !it.startsWith("Keranjang:", ignoreCase = true) &&
                        !it.startsWith("Item Pilihan Konsumen", ignoreCase = true)
                }
            return cleanedParts.joinToString(" • ").ifBlank { "Sesuai pesanan barang & jasa di checklist" }
        }

    val isPendingBadgeStatus: Boolean
        get() = status.trim().lowercase() in setOf("queued", "pending", "menunggu", "waiting")

    val computedBookingTotal: Long?
        get() = displayBookingItems.takeIf { it.isNotEmpty() }
            ?.filter { it.checked }
            ?.sumOf { it.subtotal }
            ?: estimatedTotal?.takeIf { it >= 0L }

    val displayEstimatedTotal: String?
        get() = computedBookingTotal?.takeIf { it > 0L }?.let { formatIndonesianRupiah(it) }

    val displayNextServiceNote: String?
        get() = nextServiceNote?.trim()?.takeIf { it.isNotBlank() && it != "-" }

    val displayNextServiceKm: String?
        get() = nextServiceKm?.takeIf { it > 0 }?.let { formatIndonesianKm(it) }

    val displayNextServiceDate: String?
        get() = formatIndonesianDate(nextServiceDate)

    val displayNextServiceEstimatedPrice: String?
        get() = nextServiceEstimatedPrice?.takeIf { it > 0L }?.let { formatIndonesianRupiah(it) }

    val displayNextServiceSummary: String?
        get() {
            val parts = listOfNotNull(
                displayNextServiceNote,
                displayNextServiceKm,
                displayNextServiceDate,
                displayNextServiceEstimatedPrice?.let { "Est. $it" },
            )
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        }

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
    @SerialName("compatible_vehicle_types")
    val compatibleVehicleTypes: List<String> = listOf("Universal"),
    @SerialName("compatible_models")
    val compatibleModels: String? = null,
    @SerialName("description")
    val description: String? = null,
) {
    val normalizedCompatibleTypes: List<String>
        get() {
            val cleaned = compatibleVehicleTypes
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            return cleaned.ifEmpty { listOf("Universal") }
        }

    val displayCompatibleTypes: String
        get() = normalizedCompatibleTypes.joinToString(" • ")

    val displayCompatibleModels: String?
        get() = compatibleModels?.trim()?.takeIf { it.isNotBlank() && it != "-" }

    val displayDescription: String?
        get() = description?.trim()?.takeIf { it.isNotBlank() && it != "-" }
}

@Serializable
data class StockQuantityUpdateDto(
    @SerialName("stock_quantity")
    val stockQuantity: Int,
)

@Serializable
data class InventoryItemInsertDto(
    @SerialName("workshop_id")
    val workshopId: String,
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("sell_price")
    val sellPrice: Double,
    @SerialName("stock_quantity")
    val stockQuantity: Int,
    @SerialName("is_service")
    val isService: Boolean,
    @SerialName("is_active")
    val isActive: Boolean = true,
    @SerialName("compatible_vehicle_types")
    val compatibleVehicleTypes: List<String> = listOf("Universal"),
    @SerialName("compatible_models")
    val compatibleModels: String? = null,
)

@Serializable
data class InventoryItemLegacyInsertDto(
    @SerialName("workshop_id")
    val workshopId: String,
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("sell_price")
    val sellPrice: Double,
    @SerialName("stock_quantity")
    val stockQuantity: Int,
    @SerialName("is_service")
    val isService: Boolean,
    @SerialName("is_active")
    val isActive: Boolean = true,
)

@Serializable
data class InventoryItemIdDto(
    @SerialName("id")
    val id: String,
)

@Serializable
data class InventoryItemUpdateDto(
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("sell_price")
    val sellPrice: Double,
    @SerialName("is_service")
    val isService: Boolean,
    @SerialName("compatible_vehicle_types")
    val compatibleVehicleTypes: List<String> = listOf("Universal"),
    @SerialName("compatible_models")
    val compatibleModels: String? = null,
)

@Serializable
data class InventoryItemLegacyUpdateDto(
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("sell_price")
    val sellPrice: Double,
    @SerialName("is_service")
    val isService: Boolean,
)

@Serializable
data class InventoryItemConvertToServiceDto(
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("sell_price")
    val sellPrice: Double,
    @SerialName("is_service")
    val isService: Boolean = true,
    @SerialName("stock_quantity")
    val stockQuantity: Int = 0,
    @SerialName("compatible_vehicle_types")
    val compatibleVehicleTypes: List<String> = listOf("Universal"),
    @SerialName("compatible_models")
    val compatibleModels: String? = null,
)

@Serializable
data class InventoryItemLegacyConvertToServiceDto(
    @SerialName("item_code")
    val itemCode: String,
    @SerialName("name")
    val name: String,
    @SerialName("sell_price")
    val sellPrice: Double,
    @SerialName("is_service")
    val isService: Boolean = true,
    @SerialName("stock_quantity")
    val stockQuantity: Int = 0,
)

@Serializable
data class InventoryItemSoftDeleteDto(
    @SerialName("is_active")
    val isActive: Boolean = false,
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
