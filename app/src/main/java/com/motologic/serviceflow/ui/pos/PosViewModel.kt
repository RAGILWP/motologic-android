package com.motologic.serviceflow.ui.pos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.motologic.serviceflow.data.model.CartItem
import com.motologic.serviceflow.data.model.CatalogFilter
import com.motologic.serviceflow.data.model.CheckoutReceipt
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.PaymentMethod
import com.motologic.serviceflow.data.model.ReceiptLineItem
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.repository.PosCheckoutItemPayload
import com.motologic.serviceflow.data.repository.PosRepository
import com.motologic.serviceflow.data.repository.SupabasePosRepository
import com.motologic.serviceflow.data.util.ErrorMessageMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PosUiState(
    val catalogItems: List<InventoryItemDto> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: CatalogFilter = CatalogFilter.ALL,
    val cart: List<CartItem> = emptyList(),
    val nopol: String = "",
    val isTanpaPlat: Boolean = false,
    val whatsapp: String = "",
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val linkedWorkOrderId: String? = null,
    val linkedWorkOrderNopol: String? = null,
    val workOrderLoadInfo: String? = null,
    val isCheckingOut: Boolean = false,
    val errorMessage: String? = null,
    val completedReceipt: CheckoutReceipt? = null,
) {
    val totalItemsCount: Int
        get() = cart.sumOf { it.quantity }

    val totalAmount: Double
        get() = cart.sumOf { it.subtotal }

    val cartQtyMap: Map<String, Int>
        get() = cart.associate { it.item.id to it.quantity }

    val filteredCatalog: List<InventoryItemDto>
        get() {
            val q = searchQuery.trim().lowercase()
            return catalogItems.filter { item ->
                val matchesFilter = when (selectedFilter) {
                    CatalogFilter.ALL -> true
                    CatalogFilter.SPAREPART -> !item.isService
                    CatalogFilter.SERVICE -> item.isService
                }
                val matchesQuery = q.isBlank() ||
                    item.name.lowercase().contains(q) ||
                    item.itemCode.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
        }
}

class PosViewModel(
    private val repository: PosRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PosUiState())
    val uiState: StateFlow<PosUiState> = _uiState.asStateFlow()

    private var checkoutJob: Job? = null
    private var activeWorkshopId: String? = null

    // Idempotency key di-reuse jika terjadi retry pada keranjang/parameter yang sama,
    // dan di-reset tiap kali keranjang, identitas, atau metode pembayaran berubah, atau checkout berhasil.
    private var pendingIdempotencyKey: String? = null

    private fun resetIdempotencyKey() {
        pendingIdempotencyKey = null
    }

    /**
     * Sinkronkan snapshot item di keranjang dengan daftar stok inventory terbaru dari server.
     * Mencegah validasi stok stale atau harga lama di keranjang.
     */
    fun syncWithInventory(latestItems: List<InventoryItemDto>, workshopId: String) {
        if (activeWorkshopId != null && activeWorkshopId != workshopId) {
            resetAll()
        }
        activeWorkshopId = workshopId

        val current = _uiState.value
        if (current.cart.isEmpty() || current.isCheckingOut) {
            if (current.catalogItems != latestItems) {
                _uiState.update { it.copy(catalogItems = latestItems) }
            }
            return
        }

        val latestById = latestItems.associateBy { it.id }
        var cartAdjusted = false
        val syncedCart = mutableListOf<CartItem>()

        for (cartItem in current.cart) {
            val latest = latestById[cartItem.item.id]
            if (latest == null || (!latest.isService && latest.stockQuantity <= 0)) {
                cartAdjusted = true
                continue
            }

            val clampedQty = if (!latest.isService && cartItem.quantity > latest.stockQuantity) {
                cartAdjusted = true
                latest.stockQuantity
            } else {
                cartItem.quantity
            }

            syncedCart.add(cartItem.copy(item = latest, quantity = clampedQty))
        }

        if (cartAdjusted) {
            resetIdempotencyKey()
        }

        _uiState.update { state ->
            state.copy(
                catalogItems = latestItems,
                cart = syncedCart,
                errorMessage = if (cartAdjusted && state.errorMessage.isNullOrBlank()) {
                    "Sebagian item di keranjang disesuaikan karena stok/status barang baru saja berubah."
                } else {
                    state.errorMessage
                },
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateFilter(filter: CatalogFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun addToCart(item: InventoryItemDto) {
        val current = _uiState.value
        if (current.isCheckingOut) return
        val existing = current.cart.firstOrNull { it.item.id == item.id }

        if (existing != null) {
            if (!item.isService && existing.quantity >= item.stockQuantity) {
                _uiState.update {
                    it.copy(
                        errorMessage = "Stok \"${item.name}\" tidak mencukupi (maksimal ${item.stockQuantity})."
                    )
                }
                return
            }
            resetIdempotencyKey()
            _uiState.update { state ->
                state.copy(
                    errorMessage = null,
                    cart = state.cart.map { cartItem ->
                        if (cartItem.item.id == item.id) {
                            cartItem.copy(item = item, quantity = cartItem.quantity + 1)
                        } else {
                            cartItem
                        }
                    },
                )
            }
        } else {
            if (!item.isService && item.stockQuantity <= 0) {
                _uiState.update {
                    it.copy(errorMessage = "Stok \"${item.name}\" sedang habis.")
                }
                return
            }
            resetIdempotencyKey()
            _uiState.update { state ->
                state.copy(
                    errorMessage = null,
                    cart = state.cart + CartItem(item = item, quantity = 1),
                )
            }
        }
    }

    fun incrementQty(itemId: String) {
        val current = _uiState.value
        if (current.isCheckingOut) return
        val existing = current.cart.firstOrNull { it.item.id == itemId } ?: return

        if (!existing.item.isService && existing.quantity >= existing.item.stockQuantity) {
            _uiState.update {
                it.copy(
                    errorMessage = "Maksimal stok \"${existing.item.name}\" tercapai (${existing.item.stockQuantity})."
                )
            }
            return
        }

        resetIdempotencyKey()
        _uiState.update { state ->
            state.copy(
                errorMessage = null,
                cart = state.cart.map { cartItem ->
                    if (cartItem.item.id == itemId) {
                        cartItem.copy(quantity = cartItem.quantity + 1)
                    } else {
                        cartItem
                    }
                },
            )
        }
    }

    fun decrementQty(itemId: String) {
        val current = _uiState.value
        if (current.isCheckingOut) return
        val existing = current.cart.firstOrNull { it.item.id == itemId } ?: return
        if (existing.quantity <= 1) return

        resetIdempotencyKey()
        _uiState.update { state ->
            state.copy(
                errorMessage = null,
                cart = state.cart.map { cartItem ->
                    if (cartItem.item.id == itemId) {
                        cartItem.copy(quantity = cartItem.quantity - 1)
                    } else {
                        cartItem
                    }
                },
            )
        }
    }

    fun removeFromCart(itemId: String) {
        if (_uiState.value.isCheckingOut) return
        resetIdempotencyKey()
        _uiState.update { state ->
            state.copy(
                errorMessage = null,
                cart = state.cart.filterNot { it.item.id == itemId },
            )
        }
    }

    fun updateNopol(value: String) {
        resetIdempotencyKey()
        _uiState.update { it.copy(nopol = value.uppercase(), errorMessage = null) }
    }

    fun toggleTanpaPlat(checked: Boolean) {
        resetIdempotencyKey()
        _uiState.update {
            it.copy(
                isTanpaPlat = checked,
                nopol = if (checked) "" else it.nopol,
                errorMessage = null,
            )
        }
    }

    fun updateWhatsapp(value: String) {
        resetIdempotencyKey()
        _uiState.update { it.copy(whatsapp = value, errorMessage = null) }
    }

    fun updatePaymentMethod(method: PaymentMethod) {
        if (_uiState.value.paymentMethod != method) {
            // Reset idempotency key karena p_payment_method dikirim ke RPC complete_transaction
            resetIdempotencyKey()
        }
        _uiState.update { it.copy(paymentMethod = method, errorMessage = null) }
    }

    /**
     * Mengisi otomatis form POS Kasir dari Work Order yang sudah selesai (status = done)
     * agar kasir tidak perlu mengetik ulang nopol/WA dan transaksi otomatis tertaut ke WO.
     */
    fun prefillFromWorkOrder(workOrder: WorkOrderDto) {
        if (_uiState.value.isCheckingOut || workOrder.isPaid) return
        resetIdempotencyKey()

        val prefilledNopol = workOrder.displayNopol
        _uiState.update { state ->
            state.copy(
                nopol = prefilledNopol,
                isTanpaPlat = false,
                whatsapp = workOrder.displayWhatsapp.orEmpty(),
                linkedWorkOrderId = workOrder.id,
                linkedWorkOrderNopol = prefilledNopol,
                errorMessage = null,
            )
        }
    }

    /**
     * Mengisi otomatis form POS Kasir + keranjang belanja dari item checklist Work Order
     * yang tercentang (`checked == true`), mencocokkan ID item terlebih dahulu lalu fallback nama.
     */
    fun loadCartFromWorkOrder(
        workOrder: WorkOrderDto,
        inventory: List<InventoryItemDto>,
    ) {
        if (_uiState.value.isCheckingOut || workOrder.isPaid) return
        resetIdempotencyKey()

        val prefilledNopol = workOrder.displayNopol
        val checkedBookingItems = workOrder.displayBookingItems.filter { it.checked }
        val activeCatalog = if (inventory.isNotEmpty()) inventory else _uiState.value.catalogItems
        val invById = activeCatalog.associateBy { it.id }

        val qtyByInventoryId = linkedMapOf<String, Pair<InventoryItemDto, Int>>()
        val unmatchedNames = mutableListOf<String>()

        for (woItem in checkedBookingItems) {
            val matchedInv = woItem.id?.trim()?.takeIf { it.isNotBlank() }?.let { invById[it] }
                ?: activeCatalog.firstOrNull { it.name.trim().equals(woItem.name.trim(), ignoreCase = true) }

            if (matchedInv == null) {
                unmatchedNames.add(woItem.name)
                continue
            }

            if (!matchedInv.isService && matchedInv.stockQuantity <= 0) {
                unmatchedNames.add("${woItem.name} (stok habis)")
                continue
            }

            val existing = qtyByInventoryId[matchedInv.id]
            val combinedRequested = (existing?.second ?: 0) + woItem.safeQty
            val safeQty = if (matchedInv.isService) {
                combinedRequested.coerceAtMost(99)
            } else {
                combinedRequested.coerceAtMost(matchedInv.stockQuantity)
            }
            if (safeQty > 0) {
                qtyByInventoryId[matchedInv.id] = matchedInv to safeQty
            }
        }

        val loadedCart = qtyByInventoryId.values.map { (inv, qty) ->
            CartItem(item = inv, quantity = qty)
        }
        val matchedCount = loadedCart.size
        val infoText = when {
            loadedCart.isNotEmpty() && unmatchedNames.isEmpty() ->
                "Keranjang diisi otomatis dari WO $prefilledNopol ($matchedCount item)."
            loadedCart.isNotEmpty() && unmatchedNames.isNotEmpty() ->
                "Keranjang diisi otomatis dari WO $prefilledNopol ($matchedCount item). Belum di stok aktif: ${unmatchedNames.joinToString(", ")} — silakan pilih manual."
            unmatchedNames.isNotEmpty() ->
                "WO $prefilledNopol tertaut ke kasir. Item belum terdaftar di stok aktif: ${unmatchedNames.joinToString(", ")} — silakan pilih manual."
            else ->
                "WO $prefilledNopol tertaut ke kasir. Tambahkan barang/jasa untuk checkout."
        }

        _uiState.update { state ->
            state.copy(
                catalogItems = activeCatalog,
                cart = loadedCart,
                nopol = prefilledNopol,
                isTanpaPlat = false,
                whatsapp = workOrder.displayWhatsapp.orEmpty(),
                linkedWorkOrderId = workOrder.id,
                linkedWorkOrderNopol = prefilledNopol,
                workOrderLoadInfo = infoText,
                errorMessage = null,
            )
        }
    }

    fun clearLinkedWorkOrder() {
        if (_uiState.value.isCheckingOut) return
        _uiState.update { state ->
            state.copy(
                linkedWorkOrderId = null,
                linkedWorkOrderNopol = null,
                workOrderLoadInfo = null,
            )
        }
    }

    fun clearWorkOrderLoadInfo() {
        _uiState.update { it.copy(workOrderLoadInfo = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissReceipt() {
        _uiState.update { it.copy(completedReceipt = null) }
    }

    fun resetAll() {
        checkoutJob?.cancel()
        checkoutJob = null
        pendingIdempotencyKey = null
        activeWorkshopId = null
        _uiState.value = PosUiState()
    }

    fun checkout(
        role: WorkshopRole,
        workshopId: String,
        onRefreshInventory: () -> Unit,
        onSuccessRefreshAll: () -> Unit,
        onWorkOrderLinked: () -> Unit = {},
    ) {
        val current = _uiState.value
        if (checkoutJob?.isActive == true || current.isCheckingOut) return

        if (!role.canUsePos) {
            _uiState.update {
                it.copy(errorMessage = "Akses kasir terbatas untuk Kasir, Admin, atau Owner.")
            }
            return
        }

        if (current.cart.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Keranjang masih kosong. Tambahkan minimal 1 item atau jasa.")
            }
            return
        }

        val trimmedNopol = current.nopol.trim().uppercase()
        val finalNopol = if (current.isTanpaPlat || trimmedNopol.isBlank()) {
            "TANPA PLAT"
        } else {
            trimmedNopol
        }

        val trimmedWhatsapp = current.whatsapp.trim().takeIf { it.isNotBlank() }
        if (trimmedWhatsapp != null && !Regex("^[0-9+\\-\\s]{8,20}$").matches(trimmedWhatsapp)) {
            _uiState.update {
                it.copy(errorMessage = "Format nomor WhatsApp tidak valid (gunakan 8–20 digit angka).")
            }
            return
        }

        activeWorkshopId = workshopId
        // Set flag secara sinkron sebelum meluncurkan coroutine untuk mencegah double-submit
        _uiState.update { it.copy(isCheckingOut = true, errorMessage = null) }

        checkoutJob = viewModelScope.launch {
            try {
                val idempotencyKey = pendingIdempotencyKey ?: UUID.randomUUID().toString().also {
                    pendingIdempotencyKey = it
                }

                val payloadItems = current.cart.map { cartItem ->
                    PosCheckoutItemPayload(
                        inventoryId = cartItem.item.id,
                        quantity = cartItem.quantity,
                    )
                }

                val transactionId = repository.completeTransaction(
                    nopol = finalNopol,
                    whatsapp = trimmedWhatsapp,
                    items = payloadItems,
                    idempotencyKey = idempotencyKey,
                    paymentMethodDbValue = current.paymentMethod.dbValue,
                )

                // Validasi kesesuaian workshopId sebelum memperbarui UI
                if (activeWorkshopId != workshopId) return@launch

                // Ambil total_amount, payment_method, & rincian transaction_items resmi dari database
                val dbReceipt = runCatching {
                    repository.getTransactionReceipt(
                        transactionId = transactionId,
                        workshopId = workshopId,
                    )
                }.getOrNull()

                if (activeWorkshopId != workshopId) return@launch

                val receiptItems = if (dbReceipt != null && dbReceipt.items.isNotEmpty()) {
                    dbReceipt.items.map { item ->
                        ReceiptLineItem(
                            name = item.snapshotName,
                            quantity = item.quantity,
                            unitPrice = item.snapshotPrice,
                        )
                    }
                } else {
                    current.cart.map { cartItem ->
                        ReceiptLineItem(
                            name = cartItem.item.name,
                            quantity = cartItem.quantity,
                            unitPrice = cartItem.item.sellPrice,
                        )
                    }
                }

                // Jika checkout berasal dari Work Order, tautkan transaction_id ke public.work_orders
                val linkedWoId = current.linkedWorkOrderId
                var linkWarning: String? = null
                var workOrderLinked = false

                if (!linkedWoId.isNullOrBlank()) {
                    val linkResult = runCatching {
                        repository.linkTransactionToWorkOrder(
                            workOrderId = linkedWoId,
                            workshopId = workshopId,
                            transactionId = transactionId,
                        )
                    }

                    if (linkResult.isSuccess) {
                        workOrderLinked = true
                    } else {
                        val linkErr = linkResult.exceptionOrNull()
                        val mappedErr = linkErr?.let {
                            ErrorMessageMapper.map(it, "gangguan sinkronisasi")
                        } ?: "gangguan sinkronisasi"
                        linkWarning =
                            "Transaksi tetap berhasil tersimpan, namun penautan status bayar pada Work Order belum terbarui ($mappedErr)."
                    }
                }

                if (activeWorkshopId != workshopId) return@launch

                val receipt = CheckoutReceipt(
                    transactionId = transactionId,
                    nopol = finalNopol,
                    whatsapp = trimmedWhatsapp,
                    paymentMethodLabel = PaymentMethod.formatDisplay(dbReceipt?.paymentMethod)
                        ?: current.paymentMethod.label,
                    totalAmount = dbReceipt?.totalAmount ?: current.totalAmount,
                    items = receiptItems,
                    linkWarning = linkWarning,
                )

                // Sukses: kosongkan keranjang, reset form, linked WO & idempotency key, tampilkan struk, refresh stok & riwayat
                pendingIdempotencyKey = null
                _uiState.update { state ->
                    state.copy(
                        cart = emptyList(),
                        nopol = "",
                        isTanpaPlat = false,
                        whatsapp = "",
                        linkedWorkOrderId = null,
                        linkedWorkOrderNopol = null,
                        workOrderLoadInfo = null,
                        isCheckingOut = false,
                        errorMessage = null,
                        completedReceipt = receipt,
                    )
                }

                onSuccessRefreshAll()
                if (workOrderLinked || !linkedWoId.isNullOrBlank()) {
                    onWorkOrderLinked()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                // Jika gagal karena stok habis/stale atau item tidak aktif, refresh stok otomatis
                if (ErrorMessageMapper.isStockError(e)) {
                    onRefreshInventory()
                }

                // Gagal: tampilkan pesan ramah pengguna TANPA menghapus keranjang
                _uiState.update { state ->
                    state.copy(
                        isCheckingOut = false,
                        errorMessage = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal menyelesaikan transaksi. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PosViewModel(SupabasePosRepository())
            }
        }
    }
}
