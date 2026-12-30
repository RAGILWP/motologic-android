package com.motologic.serviceflow.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.motologic.serviceflow.data.model.TransactionHistoryDto
import com.motologic.serviceflow.data.repository.HistoryRepository
import com.motologic.serviceflow.data.repository.SupabaseHistoryRepository
import com.motologic.serviceflow.data.util.ErrorMessageMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val transactions: List<TransactionHistoryDto> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val selectedTransaction: TransactionHistoryDto? = null,
    val loadedWorkshopId: String? = null,
    val seenTransactionIds: Set<String> = emptySet(),
    val unreadBadgeCount: Int = 0,
    val hasBaselineLoaded: Boolean = false,
) {
    val filteredTransactions: List<TransactionHistoryDto>
        get() {
            val q = searchQuery.trim().lowercase()
            if (q.isBlank()) return transactions
            return transactions.filter { tx ->
                tx.shortCode.lowercase().contains(q) ||
                    tx.id.lowercase().contains(q) ||
                    tx.displayNopol.lowercase().contains(q) ||
                    (tx.displayWhatsapp?.lowercase()?.contains(q) == true) ||
                    (tx.displayPaymentMethod?.lowercase()?.contains(q) == true)
            }
        }

    val totalRecordedAmount: Double
        get() = filteredTransactions.sumOf { it.totalAmount }
}

class HistoryViewModel(
    private val repository: HistoryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    private var historyJob: Job? = null
    private var activeWorkshopId: String? = null

    fun loadHistory(
        workshopId: String,
        forceRefresh: Boolean = false,
        markAsViewed: Boolean = false,
    ) {
        val current = _uiState.value
        val isSameWorkshop = current.loadedWorkshopId == workshopId

        if (isSameWorkshop && !forceRefresh && current.errorMessage == null && historyJob?.isActive != true) {
            if (markAsViewed && current.unreadBadgeCount > 0) {
                markHistoryViewed()
            }
            return
        }
        if (historyJob?.isActive == true && activeWorkshopId == workshopId && !forceRefresh) {
            return
        }

        // Batalkan request sebelumnya agar tidak terjadi race condition lintas bengkel
        historyJob?.cancel()
        activeWorkshopId = workshopId

        val isPullRefresh = forceRefresh && isSameWorkshop

        // Set state loading secara sinkron sebelum meluncurkan coroutine
        _uiState.update {
            it.copy(
                transactions = if (isSameWorkshop) it.transactions else emptyList(),
                selectedTransaction = if (isSameWorkshop) it.selectedTransaction else null,
                isLoading = !isPullRefresh,
                isRefreshing = isPullRefresh,
                errorMessage = null,
            )
        }

        historyJob = viewModelScope.launch {
            try {
                val rows = repository.getCompletedTransactions(
                    workshopId = workshopId,
                    limit = HISTORY_LIMIT,
                )

                // Validasi kesesuaian workshopId sebelum emit hasil fetch
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update { state ->
                    val currentIds = rows.map { it.id }.toSet()
                    val (nextSeen, nextUnread) = when {
                        markAsViewed || !state.hasBaselineLoaded -> currentIds to 0
                        else -> {
                            val newlyArrived = currentIds.count { it !in state.seenTransactionIds }
                            state.seenTransactionIds to maxOf(state.unreadBadgeCount, newlyArrived)
                        }
                    }
                    state.copy(
                        transactions = rows,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        loadedWorkshopId = workshopId,
                        seenTransactionIds = nextSeen,
                        unreadBadgeCount = nextUnread,
                        hasBaselineLoaded = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal memuat riwayat transaksi. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    fun markHistoryViewed() {
        _uiState.update { state ->
            state.copy(
                seenTransactionIds = state.transactions.map { it.id }.toSet(),
                unreadBadgeCount = 0,
                hasBaselineLoaded = true,
            )
        }
    }

    fun notifyNewCompletedTransaction() {
        _uiState.update { state ->
            state.copy(
                unreadBadgeCount = state.unreadBadgeCount + 1,
                hasBaselineLoaded = true,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectTransaction(tx: TransactionHistoryDto?) {
        _uiState.update { it.copy(selectedTransaction = tx) }
    }

    fun resetAll() {
        historyJob?.cancel()
        historyJob = null
        activeWorkshopId = null
        _uiState.value = HistoryUiState()
    }

    companion object {
        const val HISTORY_LIMIT = 100L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HistoryViewModel(SupabaseHistoryRepository())
            }
        }
    }
}
