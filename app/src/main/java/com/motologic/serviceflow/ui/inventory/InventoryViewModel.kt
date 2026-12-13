package com.motologic.serviceflow.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
    val adjustTarget: InventoryItemDto? = null,
    val direction: StockMovementDirection = StockMovementDirection.IN,
    val amountInput: String = "1",
    val selectedReason: StockMovementReasonOption = StockMovementReasonOption.RESTOCK,
    val note: String = "",
    val isSubmittingAdjust: Boolean = false,
    val adjustError: String? = null,
    val successMessage: String? = null,
    val isMovementsSheetOpen: Boolean = false,
    val movements: List<StockMovementDto> = emptyList(),
    val isMovementsLoading: Boolean = false,
    val movementsError: String? = null,
    val loadedMovementsWorkshopId: String? = null,
) {
    val parsedAmount: Int
        get() = amountInput.toIntOrNull() ?: 0

    val previewDelta: Int
        get() = when (direction) {
            StockMovementDirection.IN -> parsedAmount
            StockMovementDirection.OUT -> -parsedAmount
        }

    val previewNextStock: Int
        get() = (adjustTarget?.stockQuantity ?: 0) + previewDelta
}

class InventoryViewModel(
    private val repository: InventoryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InventoryUiState())
    val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()

    private var adjustJob: Job? = null
    private var movementsJob: Job? = null
    private var activeWorkshopId: String? = null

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

    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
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
