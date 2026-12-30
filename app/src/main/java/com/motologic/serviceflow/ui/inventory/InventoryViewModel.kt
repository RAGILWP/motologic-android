package com.motologic.serviceflow.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.motologic.serviceflow.data.model.INVENTORY_VEHICLE_TYPE_OPTIONS
import com.motologic.serviceflow.data.model.InventoryFilter
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.StockMovementDirection
import com.motologic.serviceflow.data.model.StockMovementDto
import com.motologic.serviceflow.data.model.StockMovementReasonOption
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.repository.InventoryRepository
import com.motologic.serviceflow.data.repository.SupabaseInventoryRepository
import com.motologic.serviceflow.data.util.ErrorMessageMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InventoryUiState(
    // Pencarian & Filter daftar stok
    val searchQuery: String = "",
    val selectedFilter: InventoryFilter = InventoryFilter.ALL,
    // Form Create & Edit Detail Barang/Jasa (Owner & Admin)
    val isItemFormOpen: Boolean = false,
    val editingItem: InventoryItemDto? = null,
    val formItemCode: String = "",
    val formName: String = "",
    val formSellPriceInput: String = "",
    val formInitialStockInput: String = "0",
    val formIsService: Boolean = false,
    val formCompatibleVehicleTypes: List<String> = listOf("Universal"),
    val formCompatibleModels: String = "",
    val formDescription: String = "",
    val isSubmittingItemForm: Boolean = false,
    val itemFormError: String? = null,
    // Dialog Konfirmasi Soft Delete (Owner & Admin)
    val deleteTarget: InventoryItemDto? = null,
    val isDeletingItem: Boolean = false,
    val deleteError: String? = null,
    val recentlyDeletedIds: Set<String> = emptySet(),
    // Modal Restock / Penyesuaian Stok (Owner & Admin)
    val adjustTarget: InventoryItemDto? = null,
    val direction: StockMovementDirection = StockMovementDirection.IN,
    val amountInput: String = "1",
    val selectedReason: StockMovementReasonOption = StockMovementReasonOption.RESTOCK,
    val note: String = "",
    val isSubmittingAdjust: Boolean = false,
    val adjustError: String? = null,
    // Feedback global Tab Stok
    val successMessage: String? = null,
    // Modal Riwayat Mutasi Stok (Owner & Admin)
    val isMovementsSheetOpen: Boolean = false,
    val movements: List<StockMovementDto> = emptyList(),
    val isMovementsLoading: Boolean = false,
    val movementsError: String? = null,
    val loadedMovementsWorkshopId: String? = null,
) {
    val isEditMode: Boolean
        get() = editingItem != null

    val parsedAmount: Int
        get() = amountInput.toIntOrNull() ?: 0

    val previewDelta: Int
        get() = when (direction) {
            StockMovementDirection.IN -> parsedAmount
            StockMovementDirection.OUT -> -parsedAmount
        }

    val previewNextStock: Int
        get() = (adjustTarget?.stockQuantity ?: 0) + previewDelta

    fun filterItems(allItems: List<InventoryItemDto>): List<InventoryItemDto> {
        val q = searchQuery.trim().lowercase()
        return allItems.filter { item ->
            if (item.id in recentlyDeletedIds) return@filter false
            val matchesFilter = when (selectedFilter) {
                InventoryFilter.ALL -> true
                InventoryFilter.SPAREPART -> !item.isService
                InventoryFilter.SERVICE -> item.isService
                InventoryFilter.LOW_STOCK -> !item.isService && item.stockQuantity <= LOW_STOCK_THRESHOLD
            }
            val matchesQuery = q.isBlank() ||
                item.name.lowercase().contains(q) ||
                item.itemCode.lowercase().contains(q) ||
                item.normalizedCompatibleTypes.any { it.lowercase().contains(q) } ||
                (item.displayCompatibleModels?.lowercase()?.contains(q) == true) ||
                (item.displayDescription?.lowercase()?.contains(q) == true)
            matchesFilter && matchesQuery
        }
    }

    fun lowStockCount(allItems: List<InventoryItemDto>): Int =
        allItems.count { it.id !in recentlyDeletedIds && !it.isService && it.stockQuantity <= LOW_STOCK_THRESHOLD }

    companion object {
        const val LOW_STOCK_THRESHOLD = 5
        const val MAX_DESCRIPTION_LENGTH = 1_000
    }
}

class InventoryViewModel(
    private val repository: InventoryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InventoryUiState())
    val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()

    private var itemFormJob: Job? = null
    private var deleteJob: Job? = null
    private var adjustJob: Job? = null
    private var movementsJob: Job? = null
    private var activeWorkshopId: String? = null

    // --- SEARCH & FILTER ---

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query.take(80)) }
    }

    fun updateFilter(filter: InventoryFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
    }

    // --- CREATE & EDIT DETAIL BARANG/JASA ---

    fun openCreateItemSheet(role: WorkshopRole) {
        if (!role.canManageStock) return
        _uiState.update {
            it.copy(
                isItemFormOpen = true,
                editingItem = null,
                formItemCode = "",
                formName = "",
                formSellPriceInput = "",
                formInitialStockInput = "0",
                formIsService = false,
                formCompatibleVehicleTypes = listOf("Universal"),
                formCompatibleModels = "",
                formDescription = "",
                itemFormError = null,
                successMessage = null,
            )
        }
    }

    fun openEditItemSheet(role: WorkshopRole, item: InventoryItemDto) {
        if (!role.canManageStock) return
        val formattedPrice = if (item.sellPrice % 1.0 == 0.0) {
            item.sellPrice.toLong().toString()
        } else {
            item.sellPrice.toString()
        }
        _uiState.update {
            it.copy(
                isItemFormOpen = true,
                editingItem = item,
                formItemCode = item.itemCode,
                formName = item.name,
                formSellPriceInput = formattedPrice,
                formInitialStockInput = item.stockQuantity.toString(),
                formIsService = item.isService,
                formCompatibleVehicleTypes = item.normalizedCompatibleTypes,
                formCompatibleModels = item.displayCompatibleModels.orEmpty(),
                formDescription = item.displayDescription.orEmpty().take(InventoryUiState.MAX_DESCRIPTION_LENGTH),
                itemFormError = null,
                successMessage = null,
            )
        }
    }

    fun closeItemFormSheet() {
        if (_uiState.value.isSubmittingItemForm) return
        _uiState.update {
            it.copy(
                isItemFormOpen = false,
                editingItem = null,
                itemFormError = null,
            )
        }
    }

    fun updateFormItemCode(value: String) {
        _uiState.update { it.copy(formItemCode = value.uppercase().take(32), itemFormError = null) }
    }

    fun updateFormName(value: String) {
        _uiState.update { it.copy(formName = value.take(100), itemFormError = null) }
    }

    fun updateFormSellPrice(value: String) {
        val cleaned = value.filter { it.isDigit() || it == '.' || it == '-' }.take(12)
        _uiState.update { it.copy(formSellPriceInput = cleaned, itemFormError = null) }
    }

    fun updateFormInitialStock(value: String) {
        val cleaned = value.filter { it.isDigit() || it == '-' }.take(7)
        _uiState.update { it.copy(formInitialStockInput = cleaned, itemFormError = null) }
    }

    fun updateFormIsService(isService: Boolean) {
        _uiState.update {
            it.copy(
                formIsService = isService,
                formInitialStockInput = if (isService) "0" else it.formInitialStockInput,
                itemFormError = null,
            )
        }
    }

    fun toggleFormCompatibleVehicleType(vehicleType: String) {
        val target = vehicleType.trim()
        if (target.isBlank()) return

        _uiState.update { state ->
            val nextTypes = if (target.equals("Universal", ignoreCase = true)) {
                listOf("Universal")
            } else {
                val specificOnly = state.formCompatibleVehicleTypes
                    .filterNot { it.equals("Universal", ignoreCase = true) }
                    .toMutableList()
                val existingIdx = specificOnly.indexOfFirst { it.equals(target, ignoreCase = true) }
                if (existingIdx >= 0) {
                    specificOnly.removeAt(existingIdx)
                } else {
                    specificOnly.add(target)
                }
                if (specificOnly.isEmpty()) {
                    listOf("Universal")
                } else {
                    val ordered = INVENTORY_VEHICLE_TYPE_OPTIONS.filter { opt ->
                        specificOnly.any { it.equals(opt, ignoreCase = true) }
                    }
                    val extras = specificOnly.filter { sel ->
                        INVENTORY_VEHICLE_TYPE_OPTIONS.none { it.equals(sel, ignoreCase = true) }
                    }
                    ordered + extras
                }
            }
            state.copy(
                formCompatibleVehicleTypes = nextTypes,
                itemFormError = null,
            )
        }
    }

    fun updateFormCompatibleModels(value: String) {
        _uiState.update { it.copy(formCompatibleModels = value.take(160), itemFormError = null) }
    }

    fun updateFormDescription(value: String) {
        _uiState.update {
            it.copy(
                formDescription = value.take(InventoryUiState.MAX_DESCRIPTION_LENGTH),
                itemFormError = null,
            )
        }
    }

    fun createItem(
        role: WorkshopRole,
        workshopId: String,
        onSuccessRefreshInventory: () -> Unit,
    ) {
        submitItemForm(
            role = role,
            workshopId = workshopId,
            onSuccessRefreshInventory = onSuccessRefreshInventory,
        )
    }

    fun updateItemDetails(
        role: WorkshopRole,
        workshopId: String,
        onSuccessRefreshInventory: () -> Unit,
    ) {
        submitItemForm(
            role = role,
            workshopId = workshopId,
            onSuccessRefreshInventory = onSuccessRefreshInventory,
        )
    }

    fun submitItemForm(
        role: WorkshopRole,
        workshopId: String,
        onSuccessRefreshInventory: () -> Unit,
    ) {
        val current = _uiState.value
        if (itemFormJob?.isActive == true || current.isSubmittingItemForm) return

        if (!role.canManageStock) {
            _uiState.update {
                it.copy(itemFormError = "Akses ditolak. Hanya Owner atau Admin yang dapat mengelola barang.")
            }
            return
        }

        val trimmedCode = current.formItemCode.trim().uppercase()
        val trimmedName = current.formName.trim()
        val parsedPrice = current.formSellPriceInput.trim().toDoubleOrNull()

        if (trimmedCode.isBlank()) {
            _uiState.update { it.copy(itemFormError = "Kode barang / SKU wajib diisi.") }
            return
        }
        if (trimmedName.isBlank()) {
            _uiState.update { it.copy(itemFormError = "Nama barang atau jasa wajib diisi.") }
            return
        }
        if (parsedPrice == null || parsedPrice < 0.0) {
            _uiState.update { it.copy(itemFormError = "Harga jual wajib berupa angka valid (≥ 0).") }
            return
        }

        val editing = current.editingItem
        val parsedInitialStock = if (editing == null && !current.formIsService) {
            val stockVal = current.formInitialStockInput.trim().ifBlank { "0" }.toIntOrNull()
            if (stockVal == null || stockVal < 0) {
                _uiState.update { it.copy(itemFormError = "Stok awal wajib berupa angka ≥ 0.") }
                return
            }
            stockVal
        } else {
            0
        }

        val normalizedCompatibleTypes = current.formCompatibleVehicleTypes
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("Universal") }
        val trimmedCompatibleModels = current.formCompatibleModels.trim().takeIf { it.isNotBlank() }
        val trimmedDescription = current.formDescription
            .trim()
            .take(InventoryUiState.MAX_DESCRIPTION_LENGTH)
            .takeIf { it.isNotBlank() }

        activeWorkshopId = workshopId
        _uiState.update { it.copy(isSubmittingItemForm = true, itemFormError = null) }

        itemFormJob = viewModelScope.launch {
            try {
                if (editing == null) {
                    repository.createItem(
                        workshopId = workshopId,
                        itemCode = trimmedCode,
                        name = trimmedName,
                        sellPrice = parsedPrice,
                        initialStock = parsedInitialStock,
                        isService = current.formIsService,
                        compatibleVehicleTypes = normalizedCompatibleTypes,
                        compatibleModels = trimmedCompatibleModels,
                        description = trimmedDescription,
                    )
                } else {
                    repository.updateItemDetails(
                        workshopId = workshopId,
                        itemId = editing.id,
                        itemCode = trimmedCode,
                        name = trimmedName,
                        sellPrice = parsedPrice,
                        isService = current.formIsService,
                        compatibleVehicleTypes = normalizedCompatibleTypes,
                        compatibleModels = trimmedCompatibleModels,
                        description = trimmedDescription,
                    )
                }

                if (activeWorkshopId != workshopId) return@launch

                val feedback = if (editing == null) {
                    "Item \"$trimmedName\" ($trimmedCode) berhasil ditambahkan."
                } else {
                    "Detail \"$trimmedName\" berhasil diperbarui."
                }

                _uiState.update { state ->
                    state.copy(
                        isItemFormOpen = false,
                        editingItem = null,
                        isSubmittingItemForm = false,
                        itemFormError = null,
                        loadedMovementsWorkshopId = null,
                        successMessage = feedback,
                    )
                }
                onSuccessRefreshInventory()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch
                _uiState.update { state ->
                    state.copy(
                        isSubmittingItemForm = false,
                        itemFormError = ErrorMessageMapper.map(
                            error = e,
                            fallback = if (editing == null) {
                                "Gagal menambahkan barang baru. Silakan coba lagi."
                            } else {
                                "Gagal menyimpan perubahan detail barang."
                            },
                        ),
                    )
                }
            }
        }
    }

    // --- SOFT DELETE BARANG/JASA ---

    fun openDeleteConfirm(role: WorkshopRole, item: InventoryItemDto) {
        if (!role.canManageStock) return
        _uiState.update {
            it.copy(
                deleteTarget = item,
                deleteError = null,
                successMessage = null,
            )
        }
    }

    fun closeDeleteConfirm() {
        if (_uiState.value.isDeletingItem) return
        _uiState.update { it.copy(deleteTarget = null, deleteError = null) }
    }

    fun deleteItem(
        role: WorkshopRole,
        workshopId: String,
        onItemDeleted: (String) -> Unit = {},
        onSuccessRefreshInventory: () -> Unit,
    ) {
        val current = _uiState.value
        if (deleteJob?.isActive == true || current.isDeletingItem) return

        if (!role.canManageStock) {
            _uiState.update {
                it.copy(deleteError = "Akses ditolak. Hanya Owner atau Admin yang dapat menghapus item.")
            }
            return
        }

        val target = current.deleteTarget ?: return
        activeWorkshopId = workshopId
        _uiState.update { it.copy(isDeletingItem = true, deleteError = null) }

        deleteJob = viewModelScope.launch {
            try {
                repository.softDeleteItem(
                    itemId = target.id,
                    workshopId = workshopId,
                )

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update { state ->
                    state.copy(
                        deleteTarget = null,
                        isDeletingItem = false,
                        deleteError = null,
                        isItemFormOpen = false,
                        editingItem = null,
                        recentlyDeletedIds = state.recentlyDeletedIds + target.id,
                        successMessage = "Barang berhasil dihapus (\"${target.name}\").",
                    )
                }
                onItemDeleted(target.id)
                onSuccessRefreshInventory()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch
                _uiState.update { state ->
                    state.copy(
                        isDeletingItem = false,
                        deleteError = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal menghapus barang dari daftar aktif. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    // --- RESTOCK & PENYESUAIAN STOK ---

    fun openAdjustModal(role: WorkshopRole, item: InventoryItemDto) {
        if (!role.canManageStock || item.isService) return
        _uiState.update {
            it.copy(
                adjustTarget = item,
                direction = StockMovementDirection.IN,
                amountInput = "1",
                selectedReason = StockMovementReasonOption.RESTOCK,
                note = "",
                adjustError = null,
                successMessage = null,
            )
        }
    }

    fun closeAdjustModal() {
        if (_uiState.value.isSubmittingAdjust) return
        _uiState.update { it.copy(adjustTarget = null, adjustError = null) }
    }

    fun updateDirection(direction: StockMovementDirection) {
        val defaultReason = when (direction) {
            StockMovementDirection.IN -> StockMovementReasonOption.RESTOCK
            StockMovementDirection.OUT -> StockMovementReasonOption.ADJUSTMENT
        }
        _uiState.update {
            it.copy(
                direction = direction,
                selectedReason = defaultReason,
                adjustError = null,
            )
        }
    }

    fun updateAmountInput(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(amountInput = digitsOnly, adjustError = null) }
    }

    fun updateReason(reason: StockMovementReasonOption) {
        _uiState.update { it.copy(selectedReason = reason, adjustError = null) }
    }

    fun updateNote(value: String) {
        _uiState.update { it.copy(note = value.take(180), adjustError = null) }
    }

    fun submitStockAdjustment(
        role: WorkshopRole,
        workshopId: String,
        onSuccessRefreshInventory: () -> Unit,
    ) {
        val current = _uiState.value
        if (adjustJob?.isActive == true || current.isSubmittingAdjust) return
        if (!role.canManageStock) {
            _uiState.update { it.copy(adjustError = "Akses ditolak. Hanya Owner atau Admin yang dapat mengatur stok.") }
            return
        }

        val target = current.adjustTarget ?: return
        if (target.isService) {
            _uiState.update { it.copy(adjustError = "Item bertipe Jasa tidak menggunakan stok gudang.") }
            return
        }

        val amount = current.parsedAmount
        if (amount <= 0) {
            _uiState.update { it.copy(adjustError = "Jumlah perubahan stok harus lebih dari 0.") }
            return
        }

        val currentStock = target.stockQuantity
        val qtyChange = if (current.direction == StockMovementDirection.IN) amount else -amount
        val nextStock = currentStock + qtyChange

        if (nextStock < 0) {
            _uiState.update {
                it.copy(
                    adjustError = "Stok akhir tidak boleh minus (stok saat ini: $currentStock)."
                )
            }
            return
        }

        val cleanedNote = current.note.trim()
        val finalReason = if (cleanedNote.isNotBlank()) {
            "${current.selectedReason.dbKey}: $cleanedNote".take(255)
        } else {
            current.selectedReason.dbKey
        }

        activeWorkshopId = workshopId
        _uiState.update { it.copy(isSubmittingAdjust = true, adjustError = null) }

        adjustJob = viewModelScope.launch {
            try {
                repository.adjustStockWithMovement(
                    workshopId = workshopId,
                    itemId = target.id,
                    currentStock = currentStock,
                    nextStock = nextStock,
                    qtyChange = qtyChange,
                    reason = finalReason,
                )

                if (activeWorkshopId != workshopId) return@launch

                val deltaText = if (qtyChange > 0) "+$qtyChange" else qtyChange.toString()
                _uiState.update { state ->
                    state.copy(
                        adjustTarget = null,
                        isSubmittingAdjust = false,
                        adjustError = null,
                        note = "",
                        loadedMovementsWorkshopId = null,
                        successMessage = "Stok \"${target.name}\" diperbarui ($currentStock → $nextStock, $deltaText).",
                    )
                }

                onSuccessRefreshInventory()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update { state ->
                    state.copy(
                        isSubmittingAdjust = false,
                        adjustError = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal menyimpan perubahan stok. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    // --- RIWAYAT MUTASI STOK ---

    fun openMovementsSheet(role: WorkshopRole, workshopId: String) {
        if (!role.canManageStock) return
        _uiState.update { it.copy(isMovementsSheetOpen = true) }
        loadMovements(workshopId = workshopId, forceRefresh = true)
    }

    fun closeMovementsSheet() {
        _uiState.update { it.copy(isMovementsSheetOpen = false) }
    }

    fun loadMovements(workshopId: String, forceRefresh: Boolean = false) {
        val current = _uiState.value
        val isSameWorkshop = current.loadedMovementsWorkshopId == workshopId

        if (isSameWorkshop && !forceRefresh && current.movementsError == null && movementsJob?.isActive != true) {
            return
        }
        if (movementsJob?.isActive == true && activeWorkshopId == workshopId && !forceRefresh) {
            return
        }

        movementsJob?.cancel()
        activeWorkshopId = workshopId

        _uiState.update {
            it.copy(
                movements = if (isSameWorkshop) it.movements else emptyList(),
                isMovementsLoading = true,
                movementsError = null,
            )
        }

        movementsJob = viewModelScope.launch {
            try {
                val rows = repository.getStockMovements(
                    workshopId = workshopId,
                    limit = MOVEMENTS_LIMIT,
                )

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        movements = rows,
                        isMovementsLoading = false,
                        movementsError = null,
                        loadedMovementsWorkshopId = workshopId,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        isMovementsLoading = false,
                        movementsError = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal memuat riwayat mutasi stok. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    fun resetAll() {
        itemFormJob?.cancel()
        itemFormJob = null
        deleteJob?.cancel()
        deleteJob = null
        adjustJob?.cancel()
        adjustJob = null
        movementsJob?.cancel()
        movementsJob = null
        activeWorkshopId = null
        _uiState.value = InventoryUiState()
    }

    companion object {
        const val MOVEMENTS_LIMIT = 100L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                InventoryViewModel(SupabaseInventoryRepository())
            }
        }
    }
}
