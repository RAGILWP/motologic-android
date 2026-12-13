package com.motologic.serviceflow.ui.workorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderFilter
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.repository.SupabaseWorkOrderRepository
import com.motologic.serviceflow.data.repository.WorkOrderRepository
import com.motologic.serviceflow.data.util.ErrorMessageMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkOrderUiState(
    val workOrders: List<WorkOrderDto> = emptyList(),
    val mechanics: List<WorkshopMechanicDto> = emptyList(),
    val selectedFilter: WorkOrderFilter = WorkOrderFilter.ALL,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val loadedWorkshopId: String? = null,
    // Create Work Order Sheet (owner, admin, cashier)
    val isCreateSheetOpen: Boolean = false,
    val createNopol: String = "",
    val createCustomerName: String = "",
    val createWhatsapp: String = "",
    val createComplaint: String = "",
    val createMechanicId: String? = null,
    val isSubmittingCreate: Boolean = false,
    val createError: String? = null,
    // Detail & Update Work Order Sheet
    val selectedWorkOrder: WorkOrderDto? = null,
    val editStatus: WorkOrderStatus = WorkOrderStatus.QUEUED,
    val editMechanicId: String? = null,
    val editNotes: String = "",
    val isSubmittingUpdate: Boolean = false,
    val updateError: String? = null,
    // Quick Claim state untuk mekanik
    val claimingWorkOrderId: String? = null,
) {
    val mechanicNameMap: Map<String, String>
        get() = mechanics.associate { it.resolvedId to it.displayName }

    val queuedCount: Int
        get() = workOrders.count { it.parsedStatus == WorkOrderStatus.QUEUED }

    val inProgressCount: Int
        get() = workOrders.count { it.parsedStatus == WorkOrderStatus.IN_PROGRESS }

    val doneCount: Int
        get() = workOrders.count { it.parsedStatus == WorkOrderStatus.DONE }

    val activeCount: Int
        get() = queuedCount + inProgressCount

    val filteredOrders: List<WorkOrderDto>
        get() {
            val q = searchQuery.trim().lowercase()
            val nameMap = mechanicNameMap
            return workOrders.filter { wo ->
                val filterStatus = selectedFilter.status
                val matchesFilter = filterStatus == null || wo.parsedStatus == filterStatus
                val mechanicName = wo.mechanicId?.let { nameMap[it] }.orEmpty()
                val matchesQuery = q.isBlank() ||
                    wo.displayNopol.lowercase().contains(q) ||
                    wo.complaint.lowercase().contains(q) ||
                    (wo.displayCustomerName?.lowercase()?.contains(q) == true) ||
                    mechanicName.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
        }
}

class WorkOrderViewModel(
    private val repository: WorkOrderRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkOrderUiState())
    val uiState: StateFlow<WorkOrderUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var createJob: Job? = null
    private var updateJob: Job? = null
    private var activeWorkshopId: String? = null

    fun loadWorkOrders(workshopId: String, forceRefresh: Boolean = false) {
        val current = _uiState.value
        val isSameWorkshop = current.loadedWorkshopId == workshopId

        if (isSameWorkshop && !forceRefresh && current.errorMessage == null && loadJob?.isActive != true) {
            return
        }
        if (loadJob?.isActive == true && activeWorkshopId == workshopId && !forceRefresh) {
            return
        }

        loadJob?.cancel()
        activeWorkshopId = workshopId

        val isPullRefresh = forceRefresh && isSameWorkshop

        _uiState.update {
            it.copy(
                workOrders = if (isSameWorkshop) it.workOrders else emptyList(),
                selectedWorkOrder = if (isSameWorkshop) it.selectedWorkOrder else null,
                isLoading = !isPullRefresh,
                isRefreshing = isPullRefresh,
                errorMessage = null,
            )
        }

        loadJob = viewModelScope.launch {
            try {
                val orders = repository.getWorkOrders(
                    workshopId = workshopId,
                    limit = WORK_ORDER_LIMIT,
                )

                // Muat daftar mekanik bengkel via RPC get_workshop_mechanics() (fallback aman ke list sebelumnya)
                val mechanics = runCatching {
                    repository.getWorkshopMechanics()
                }.getOrElse { _uiState.value.mechanics }

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        workOrders = orders,
                        mechanics = mechanics,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        loadedWorkshopId = workshopId,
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
                            fallback = "Gagal memuat daftar antrean servis. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    fun updateFilter(filter: WorkOrderFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
    }

    // --- CREATE WORK ORDER (owner, admin, cashier) ---

    fun openCreateSheet(role: WorkshopRole) {
        if (!role.canManageWorkOrders) return
        _uiState.update {
            it.copy(
                isCreateSheetOpen = true,
                createNopol = "",
                createCustomerName = "",
                createWhatsapp = "",
                createComplaint = "",
                createMechanicId = null,
                createError = null,
                successMessage = null,
            )
        }
    }

    fun closeCreateSheet() {
        if (_uiState.value.isSubmittingCreate) return
        _uiState.update { it.copy(isCreateSheetOpen = false, createError = null) }
    }

    fun updateCreateNopol(value: String) {
        _uiState.update { it.copy(createNopol = value.uppercase().take(30), createError = null) }
    }

    fun updateCreateCustomerName(value: String) {
        _uiState.update { it.copy(createCustomerName = value.take(100), createError = null) }
    }

    fun updateCreateWhatsapp(value: String) {
        _uiState.update { it.copy(createWhatsapp = value.take(30), createError = null) }
    }

    fun updateCreateComplaint(value: String) {
        _uiState.update { it.copy(createComplaint = value.take(500), createError = null) }
    }

    fun updateCreateMechanicId(mechanicId: String?) {
        _uiState.update { it.copy(createMechanicId = mechanicId, createError = null) }
    }

    fun submitCreateWorkOrder(role: WorkshopRole, workshopId: String) {
        val current = _uiState.value
        if (createJob?.isActive == true || current.isSubmittingCreate) return

        if (!role.canManageWorkOrders) {
            _uiState.update {
                it.copy(createError = "Akses ditolak. Hanya Owner, Admin, atau Kasir yang dapat membuat Work Order.")
            }
            return
        }

        val trimmedNopol = current.createNopol.trim().uppercase()
        val trimmedComplaint = current.createComplaint.trim()
        val trimmedCustomer = current.createCustomerName.trim().takeIf { it.isNotBlank() }
        val trimmedWhatsapp = current.createWhatsapp.trim().takeIf { it.isNotBlank() }

        if (trimmedNopol.isBlank()) {
            _uiState.update { it.copy(createError = "Nomor Polisi wajib diisi.") }
            return
        }
        if (trimmedComplaint.isBlank()) {
            _uiState.update { it.copy(createError = "Keluhan / pekerjaan servis wajib diisi.") }
            return
        }
        if (trimmedWhatsapp != null && !Regex("^[0-9+\\-\\s]{8,20}$").matches(trimmedWhatsapp)) {
            _uiState.update { it.copy(createError = "Format nomor WhatsApp tidak valid (gunakan 8–20 digit angka).") }
            return
        }

        activeWorkshopId = workshopId
        _uiState.update { it.copy(isSubmittingCreate = true, createError = null) }

        createJob = viewModelScope.launch {
            try {
                repository.createWorkOrder(
                    workshopId = workshopId,
                    nopol = trimmedNopol,
                    customerName = trimmedCustomer,
                    whatsapp = trimmedWhatsapp,
                    complaint = trimmedComplaint,
                    mechanicId = current.createMechanicId,
                )

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        isCreateSheetOpen = false,
                        isSubmittingCreate = false,
                        createNopol = "",
                        createCustomerName = "",
                        createWhatsapp = "",
                        createComplaint = "",
                        createMechanicId = null,
                        createError = null,
                        successMessage = "Work Order untuk $trimmedNopol berhasil ditambahkan ke antrean.",
                    )
                }

                loadWorkOrders(workshopId = workshopId, forceRefresh = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        isSubmittingCreate = false,
                        createError = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal membuat Work Order baru. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    // --- DETAIL, CLAIM & UPDATE WORK ORDER ---

    fun openWorkOrderDetail(wo: WorkOrderDto) {
        _uiState.update {
            it.copy(
                selectedWorkOrder = wo,
                editStatus = wo.parsedStatus,
                editMechanicId = wo.mechanicId,
                editNotes = wo.notes.orEmpty(),
                updateError = null,
                successMessage = null,
            )
        }
    }

    fun closeWorkOrderDetail() {
        if (_uiState.value.isSubmittingUpdate) return
        _uiState.update { it.copy(selectedWorkOrder = null, updateError = null) }
    }

    fun updateEditStatus(status: WorkOrderStatus) {
        _uiState.update { it.copy(editStatus = status, updateError = null) }
    }

    fun updateEditMechanicId(mechanicId: String?) {
        _uiState.update { it.copy(editMechanicId = mechanicId, updateError = null) }
    }

    fun updateEditNotes(notes: String) {
        _uiState.update { it.copy(editNotes = notes.take(500), updateError = null) }
    }

    /**
     * Quick-claim untuk Mekanik pada WO yang belum bertuan (mechanic_id == null).
     * Menugaskan diri sendiri dan mengubah status ke 'in_progress' jika masih 'queued'.
     */
    fun claimWorkOrder(
        wo: WorkOrderDto,
        role: WorkshopRole,
        currentUserId: String,
        workshopId: String,
    ) {
        if (role != WorkshopRole.MECHANIC || wo.mechanicId != null) return
        if (updateJob?.isActive == true || _uiState.value.claimingWorkOrderId != null) return

        val nextStatus = if (wo.parsedStatus == WorkOrderStatus.QUEUED) {
            WorkOrderStatus.IN_PROGRESS
        } else {
            wo.parsedStatus
        }

        activeWorkshopId = workshopId
        _uiState.update { it.copy(claimingWorkOrderId = wo.id, errorMessage = null, successMessage = null) }

        updateJob = viewModelScope.launch {
            try {
                repository.claimWorkOrder(
                    workOrderId = wo.id,
                    workshopId = workshopId,
                    mechanicId = currentUserId,
                    statusDbValue = nextStatus.dbValue,
                )

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        claimingWorkOrderId = null,
                        successMessage = "Anda berhasil mengambil ${wo.displayNopol} (${nextStatus.label}).",
                    )
                }

                loadWorkOrders(workshopId = workshopId, forceRefresh = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        claimingWorkOrderId = null,
                        errorMessage = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal mengambil Work Order. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    fun submitUpdateWorkOrder(
        role: WorkshopRole,
        currentUserId: String,
        workshopId: String,
    ) {
        val current = _uiState.value
        val target = current.selectedWorkOrder ?: return
        if (updateJob?.isActive == true || current.isSubmittingUpdate) return

        val isFrontOffice = role.canManageWorkOrders
        if (!isFrontOffice) {
            // Guard khusus mekanik sesuai RLS & trigger DB
            if (current.editStatus == WorkOrderStatus.CANCELLED) {
                _uiState.update {
                    it.copy(updateError = "Mekanik tidak diperbolehkan membatalkan Work Order.")
                }
                return
            }
            if (target.mechanicId != null && target.mechanicId != currentUserId) {
                _uiState.update {
                    it.copy(updateError = "Work Order ini sudah ditugaskan ke mekanik lain.")
                }
                return
            }
        }

        val cleanedNotes = current.editNotes.trim().takeIf { it.isNotBlank() }

        activeWorkshopId = workshopId
        _uiState.update { it.copy(isSubmittingUpdate = true, updateError = null) }

        updateJob = viewModelScope.launch {
            try {
                if (isFrontOffice) {
                    repository.updateWorkOrderFrontOffice(
                        workOrderId = target.id,
                        workshopId = workshopId,
                        statusDbValue = current.editStatus.dbValue,
                        mechanicId = current.editMechanicId,
                        notes = cleanedNotes,
                    )
                } else {
                    repository.updateWorkOrderMechanic(
                        workOrderId = target.id,
                        workshopId = workshopId,
                        statusDbValue = current.editStatus.dbValue,
                        notes = cleanedNotes,
                        claimMechanicId = if (target.mechanicId == null) currentUserId else null,
                    )
                }

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        selectedWorkOrder = null,
                        isSubmittingUpdate = false,
                        updateError = null,
                        successMessage = "Status ${target.displayNopol} diperbarui ke ${current.editStatus.label}.",
                    )
                }

                loadWorkOrders(workshopId = workshopId, forceRefresh = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        isSubmittingUpdate = false,
                        updateError = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal memperbarui Work Order. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    fun resetAll() {
        loadJob?.cancel()
        loadJob = null
        createJob?.cancel()
        createJob = null
        updateJob?.cancel()
        updateJob = null
        activeWorkshopId = null
        _uiState.value = WorkOrderUiState()
    }

    companion object {
        const val WORK_ORDER_LIMIT = 100L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorkOrderViewModel(SupabaseWorkOrderRepository())
            }
        }
    }
}
