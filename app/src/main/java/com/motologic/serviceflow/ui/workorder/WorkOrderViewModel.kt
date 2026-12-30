package com.motologic.serviceflow.ui.workorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkOrderBookingItemDto
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderFilter
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.model.inferServicedComponentsFromItems
import com.motologic.serviceflow.data.model.servicedComponentOptionsForVehicleType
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
import java.time.LocalDate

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
    val createVehicleBrand: String = "",
    val createVehicleModel: String = "",
    val createVehicleType: String? = null,
    val createOdometerInput: String = "",
    val createScheduledDate: String = "",
    val createScheduledTime: String = "",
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
    val editOdometerInput: String = "",
    val editScheduledDate: String = "",
    val editScheduledTime: String = "",
    val editNextServiceNote: String = "",
    val editNextServiceKmInput: String = "",
    val editNextServiceDate: String = "",
    val editNextServiceEstimatedPriceInput: String = "",
    val editBookingItems: List<WorkOrderBookingItemDto> = emptyList(),
    val editServicedComponents: List<String> = emptyList(),
    val isStockPickerOpen: Boolean = false,
    val stockPickerQuery: String = "",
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

    val pendingBadgeCount: Int
        get() = workOrders.count { it.isPendingBadgeStatus }

    val editEstimatedTotal: Long
        get() = editBookingItems.filter { it.checked }.sumOf { it.subtotal }

    val editCheckedItemsCount: Int
        get() = editBookingItems.count { it.checked }

    val editServicedComponentOptions: List<String>
        get() = servicedComponentOptionsForVehicleType(selectedWorkOrder?.vehicleType)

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
                    (wo.displayVehicleName?.lowercase()?.contains(q) == true) ||
                    (wo.displayVehicleType?.lowercase()?.contains(q) == true) ||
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
                createVehicleBrand = "",
                createVehicleModel = "",
                createVehicleType = null,
                createOdometerInput = "",
                createScheduledDate = "",
                createScheduledTime = "",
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

    fun updateCreateVehicleBrand(value: String) {
        _uiState.update { it.copy(createVehicleBrand = value.take(40), createError = null) }
    }

    fun updateCreateVehicleModel(value: String) {
        _uiState.update { it.copy(createVehicleModel = value.take(50), createError = null) }
    }

    fun updateCreateVehicleType(value: String?) {
        _uiState.update { state ->
            val next = if (state.createVehicleType == value) null else value
            state.copy(createVehicleType = next, createError = null)
        }
    }

    fun updateCreateOdometer(value: String) {
        _uiState.update {
            it.copy(createOdometerInput = value.filter { ch -> ch.isDigit() }.take(7), createError = null)
        }
    }

    fun updateCreateScheduledDate(isoDate: String) {
        _uiState.update { it.copy(createScheduledDate = isoDate.trim().take(10), createError = null) }
    }

    fun clearCreateScheduledDate() {
        _uiState.update { it.copy(createScheduledDate = "", createError = null) }
    }

    fun updateCreateScheduledTime(value: String) {
        val cleaned = value.filter { it.isDigit() || it == ':' }.take(5)
        _uiState.update { it.copy(createScheduledTime = cleaned, createError = null) }
    }

    fun selectCreateScheduledTimeSlot(slot: String) {
        _uiState.update { state ->
            val next = if (state.createScheduledTime == slot) "" else slot
            state.copy(createScheduledTime = next, createError = null)
        }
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
        val trimmedBrand = current.createVehicleBrand.trim().takeIf { it.isNotBlank() }
        val trimmedModel = current.createVehicleModel.trim().takeIf { it.isNotBlank() }
        val trimmedType = current.createVehicleType?.trim()?.takeIf { it.isNotBlank() }
        val rawOdometer = current.createOdometerInput.trim()
        val parsedOdometer = if (rawOdometer.isBlank()) {
            null
        } else {
            rawOdometer.toIntOrNull()?.takeIf { it >= 0 }
        }
        val cleanedScheduledDate = current.createScheduledDate.trim().takeIf { it.isNotBlank() }
        val cleanedScheduledTime = current.createScheduledTime.trim().takeIf { it.isNotBlank() }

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
        if (rawOdometer.isNotBlank() && parsedOdometer == null) {
            _uiState.update { it.copy(createError = "Odometer harus berupa angka ≥ 0.") }
            return
        }
        if (cleanedScheduledDate != null && runCatching { LocalDate.parse(cleanedScheduledDate) }.isFailure) {
            _uiState.update { it.copy(createError = "Format tanggal jadwal servis tidak valid (YYYY-MM-DD).") }
            return
        }
        if (cleanedScheduledTime != null && !SCHEDULE_TIME_REGEX.matches(cleanedScheduledTime)) {
            _uiState.update { it.copy(createError = "Format jam servis tidak valid (contoh: 09:00 atau 14:30).") }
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
                    vehicleBrand = trimmedBrand,
                    vehicleModel = trimmedModel,
                    vehicleType = trimmedType,
                    odometerKm = parsedOdometer,
                    scheduledDate = cleanedScheduledDate,
                    scheduledTime = cleanedScheduledTime,
                )

                if (activeWorkshopId != workshopId) return@launch

                _uiState.update {
                    it.copy(
                        isCreateSheetOpen = false,
                        isSubmittingCreate = false,
                        createNopol = "",
                        createVehicleBrand = "",
                        createVehicleModel = "",
                        createVehicleType = null,
                        createOdometerInput = "",
                        createScheduledDate = "",
                        createScheduledTime = "",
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
        val initialItems = wo.displayBookingItems
        val initialServiced = wo.displayServicedComponents.ifEmpty {
            inferServicedComponentsFromItems(initialItems, wo.vehicleType)
        }
        _uiState.update {
            it.copy(
                selectedWorkOrder = wo,
                editStatus = wo.parsedStatus,
                editMechanicId = wo.mechanicId,
                editNotes = wo.notes.orEmpty(),
                editOdometerInput = wo.odometerKm?.takeIf { km -> km >= 0 }?.toString().orEmpty(),
                editScheduledDate = wo.scheduledDate?.trim()?.take(10).orEmpty(),
                editScheduledTime = wo.scheduledTime?.trim().orEmpty(),
                editNextServiceNote = wo.nextServiceNote.orEmpty(),
                editNextServiceKmInput = wo.nextServiceKm?.takeIf { km -> km > 0 }?.toString().orEmpty(),
                editNextServiceDate = wo.nextServiceDate?.trim()?.take(10).orEmpty(),
                editNextServiceEstimatedPriceInput = wo.nextServiceEstimatedPrice?.takeIf { p -> p >= 0L }?.toString().orEmpty(),
                editBookingItems = initialItems,
                editServicedComponents = initialServiced,
                isStockPickerOpen = false,
                stockPickerQuery = "",
                updateError = null,
                successMessage = null,
            )
        }
    }

    fun closeWorkOrderDetail() {
        if (_uiState.value.isSubmittingUpdate) return
        _uiState.update {
            it.copy(
                selectedWorkOrder = null,
                isStockPickerOpen = false,
                stockPickerQuery = "",
                updateError = null,
            )
        }
    }

    // --- CHECKLIST PESANAN BARANG & JASA + KOMPONEN DISERVIS ---

    fun toggleEditBookingItemChecked(index: Int) {
        _uiState.update { state ->
            if (index !in state.editBookingItems.indices) return@update state
            val updatedItems = state.editBookingItems.mapIndexed { idx, item ->
                if (idx == index) item.copy(checked = !item.checked) else item
            }
            val inferred = inferServicedComponentsFromItems(
                items = updatedItems,
                vehicleType = state.selectedWorkOrder?.vehicleType,
            )
            state.copy(
                editBookingItems = updatedItems,
                editServicedComponents = inferred,
                updateError = null,
            )
        }
    }

    fun incrementEditBookingItemQty(index: Int) {
        _uiState.update { state ->
            if (index !in state.editBookingItems.indices) return@update state
            val updatedItems = state.editBookingItems.mapIndexed { idx, item ->
                if (idx == index) item.copy(qty = (item.safeQty + 1).coerceAtMost(99)) else item
            }
            state.copy(editBookingItems = updatedItems, updateError = null)
        }
    }

    fun decrementEditBookingItemQty(index: Int) {
        _uiState.update { state ->
            if (index !in state.editBookingItems.indices) return@update state
            val updatedItems = state.editBookingItems.mapIndexed { idx, item ->
                if (idx == index) item.copy(qty = (item.safeQty - 1).coerceAtLeast(1)) else item
            }
            state.copy(editBookingItems = updatedItems, updateError = null)
        }
    }

    fun removeEditBookingItem(index: Int) {
        _uiState.update { state ->
            if (index !in state.editBookingItems.indices) return@update state
            val updatedItems = state.editBookingItems.filterIndexed { idx, _ -> idx != index }
            val inferred = inferServicedComponentsFromItems(
                items = updatedItems,
                vehicleType = state.selectedWorkOrder?.vehicleType,
            )
            state.copy(
                editBookingItems = updatedItems,
                editServicedComponents = inferred,
                updateError = null,
            )
        }
    }

    fun openStockPicker() {
        _uiState.update { it.copy(isStockPickerOpen = true, stockPickerQuery = "") }
    }

    fun closeStockPicker() {
        _uiState.update { it.copy(isStockPickerOpen = false, stockPickerQuery = "") }
    }

    fun updateStockPickerQuery(query: String) {
        _uiState.update { it.copy(stockPickerQuery = query.take(80)) }
    }

    fun addInventoryItemToChecklist(item: InventoryItemDto) {
        _uiState.update { state ->
            val currentList = state.editBookingItems.toMutableList()
            val existingIdx = currentList.indexOfFirst {
                (!it.id.isNullOrBlank() && it.id == item.id) ||
                    it.name.equals(item.name, ignoreCase = true)
            }
            if (existingIdx >= 0) {
                val existing = currentList[existingIdx]
                currentList[existingIdx] = existing.copy(
                    id = item.id,
                    qty = (existing.safeQty + 1).coerceAtMost(99),
                    price = item.sellPrice.toLong().coerceAtLeast(0L),
                    checked = true,
                    isService = item.isService,
                )
            } else {
                currentList.add(
                    WorkOrderBookingItemDto(
                        id = item.id,
                        name = item.name,
                        qty = 1,
                        price = item.sellPrice.toLong().coerceAtLeast(0L),
                        checked = true,
                        isService = item.isService,
                    )
                )
            }
            val vehicleType = state.selectedWorkOrder?.vehicleType
            val inferred = inferServicedComponentsFromItems(currentList, vehicleType)
            val allowed = servicedComponentOptionsForVehicleType(vehicleType)
            val merged = (state.editServicedComponents + inferred).distinct()
            val orderedServiced = allowed.filter { it in merged }
            state.copy(
                editBookingItems = currentList.toList(),
                editServicedComponents = orderedServiced,
                isStockPickerOpen = false,
                stockPickerQuery = "",
                updateError = null,
            )
        }
    }

    fun toggleEditServicedComponent(componentName: String) {
        val target = componentName.trim()
        if (target.isBlank()) return
        _uiState.update { state ->
            val allowed = servicedComponentOptionsForVehicleType(state.selectedWorkOrder?.vehicleType)
            if (allowed.none { it.equals(target, ignoreCase = true) }) return@update state
            val updated = state.editServicedComponents.toMutableList()
            val existingIdx = updated.indexOfFirst { it.equals(target, ignoreCase = true) }
            if (existingIdx >= 0) {
                updated.removeAt(existingIdx)
            } else {
                updated.add(target)
            }
            val ordered = allowed.filter { opt -> updated.any { it.equals(opt, ignoreCase = true) } }
            state.copy(editServicedComponents = ordered, updateError = null)
        }
    }

    fun buildWorkOrderSnapshotForPos(baseWo: WorkOrderDto): WorkOrderDto {
        val current = _uiState.value
        return if (current.selectedWorkOrder?.id == baseWo.id) {
            baseWo.copy(
                bookingItems = current.editBookingItems,
                estimatedTotal = current.editEstimatedTotal,
                servicedComponents = current.editServicedComponents,
            )
        } else {
            baseWo
        }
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

    fun updateEditOdometer(value: String) {
        _uiState.update {
            it.copy(editOdometerInput = value.filter { ch -> ch.isDigit() }.take(7), updateError = null)
        }
    }

    fun updateEditNextServiceNote(value: String) {
        _uiState.update { it.copy(editNextServiceNote = value.take(200), updateError = null) }
    }

    fun selectNextServicePreset(preset: String) {
        _uiState.update { state ->
            val next = if (state.editNextServiceNote.trim().equals(preset, ignoreCase = true)) {
                ""
            } else {
                preset
            }
            state.copy(editNextServiceNote = next, updateError = null)
        }
    }

    fun updateEditNextServiceKm(value: String) {
        _uiState.update {
            it.copy(editNextServiceKmInput = value.filter { ch -> ch.isDigit() }.take(7), updateError = null)
        }
    }

    fun applyQuickNextServiceKmDelta(deltaKm: Int) {
        if (deltaKm <= 0) return
        val current = _uiState.value
        val baseKm = current.editOdometerInput.trim().toIntOrNull()?.takeIf { it >= 0 }
            ?: current.selectedWorkOrder?.odometerKm?.takeIf { it >= 0 }
        if (baseKm == null) {
            _uiState.update {
                it.copy(updateError = "Isi Odometer Aktual terlebih dahulu untuk hitung cepat target KM berikutnya.")
            }
            return
        }
        val targetKm = (baseKm + deltaKm).coerceAtMost(9_999_999)
        _uiState.update {
            it.copy(
                editNextServiceKmInput = targetKm.toString(),
                updateError = null,
            )
        }
    }

    fun applyQuickNextServiceDateWeeks(weeks: Long, baseDate: LocalDate = LocalDate.now()) {
        if (weeks <= 0L) return
        val isoDate = baseDate.plusWeeks(weeks).toString()
        _uiState.update { it.copy(editNextServiceDate = isoDate, updateError = null) }
    }

    fun applyQuickNextServiceDateMonths(months: Long, baseDate: LocalDate = LocalDate.now()) {
        if (months <= 0L) return
        val isoDate = baseDate.plusMonths(months).toString()
        _uiState.update { it.copy(editNextServiceDate = isoDate, updateError = null) }
    }

    fun clearEditNextServiceDate() {
        _uiState.update { it.copy(editNextServiceDate = "", updateError = null) }
    }

    fun updateEditNextServiceDate(isoDate: String) {
        _uiState.update { it.copy(editNextServiceDate = isoDate.trim().take(10), updateError = null) }
    }

    fun updateEditNextServiceEstimatedPrice(value: String) {
        val cleaned = value.filter { it.isDigit() || it == '-' }.take(12)
        _uiState.update { it.copy(editNextServiceEstimatedPriceInput = cleaned, updateError = null) }
    }

    fun updateEditScheduledDate(isoDate: String) {
        _uiState.update { it.copy(editScheduledDate = isoDate.trim().take(10), updateError = null) }
    }

    fun clearEditScheduledDate() {
        _uiState.update { it.copy(editScheduledDate = "", updateError = null) }
    }

    fun updateEditScheduledTime(value: String) {
        val cleaned = value.filter { it.isDigit() || it == ':' }.take(5)
        _uiState.update { it.copy(editScheduledTime = cleaned, updateError = null) }
    }

    fun selectEditScheduledTimeSlot(slot: String) {
        _uiState.update { state ->
            val next = if (state.editScheduledTime == slot) "" else slot
            state.copy(editScheduledTime = next, updateError = null)
        }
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
        val rawEditOdometer = current.editOdometerInput.trim()
        val parsedOdometer = if (rawEditOdometer.isBlank()) {
            null
        } else {
            rawEditOdometer.toIntOrNull()?.takeIf { it >= 0 }
        }
        if (rawEditOdometer.isNotBlank() && parsedOdometer == null) {
            _uiState.update {
                it.copy(updateError = "Odometer aktual harus berupa angka ≥ 0.")
            }
            return
        }

        val cleanedNextNote = current.editNextServiceNote.trim().takeIf { it.isNotBlank() }
        val rawNextKm = current.editNextServiceKmInput.trim()
        val parsedNextKm = if (rawNextKm.isBlank()) {
            null
        } else {
            rawNextKm.toIntOrNull()?.takeIf { it > 0 }
        }
        if (rawNextKm.isNotBlank() && parsedNextKm == null) {
            _uiState.update {
                it.copy(updateError = "Target KM servis berikutnya harus berupa angka positif.")
            }
            return
        }
        if (parsedNextKm != null && parsedOdometer != null && parsedNextKm <= parsedOdometer) {
            _uiState.update {
                it.copy(
                    updateError = "Target KM servis berikutnya harus lebih besar dari Odometer Aktual ($parsedOdometer km).",
                )
            }
            return
        }

        val cleanedNextDate = current.editNextServiceDate.trim().takeIf { it.isNotBlank() }
        if (cleanedNextDate != null && runCatching { LocalDate.parse(cleanedNextDate) }.isFailure) {
            _uiState.update {
                it.copy(updateError = "Format tanggal target servis berikutnya tidak valid (YYYY-MM-DD).")
            }
            return
        }

        val rawNextPrice = current.editNextServiceEstimatedPriceInput.trim()
        val parsedNextPrice = if (rawNextPrice.isBlank()) {
            null
        } else {
            rawNextPrice.toLongOrNull()?.takeIf { it >= 0L }
        }
        if (rawNextPrice.isNotBlank() && parsedNextPrice == null) {
            _uiState.update {
                it.copy(updateError = "Estimasi biaya rekomendasi harus berupa angka ≥ 0.")
            }
            return
        }

        val cleanedScheduledDate = current.editScheduledDate.trim().takeIf { it.isNotBlank() }
        if (isFrontOffice && cleanedScheduledDate != null && runCatching { LocalDate.parse(cleanedScheduledDate) }.isFailure) {
            _uiState.update {
                it.copy(updateError = "Format tanggal jadwal servis tidak valid (YYYY-MM-DD).")
            }
            return
        }

        val cleanedScheduledTime = current.editScheduledTime.trim().takeIf { it.isNotBlank() }
        if (isFrontOffice && cleanedScheduledTime != null && !SCHEDULE_TIME_REGEX.matches(cleanedScheduledTime)) {
            _uiState.update {
                it.copy(updateError = "Format jam servis tidak valid (contoh: 09:00 atau 14:30).")
            }
            return
        }

        val updatedBookingItems = current.editBookingItems
        val updatedEstimatedTotal = current.editEstimatedTotal
        val updatedServicedComponents = current.editServicedComponents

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
                        odometerKm = parsedOdometer,
                        nextServiceNote = cleanedNextNote,
                        nextServiceKm = parsedNextKm,
                        nextServiceDate = cleanedNextDate,
                        nextServiceEstimatedPrice = parsedNextPrice,
                        scheduledDate = cleanedScheduledDate,
                        scheduledTime = cleanedScheduledTime,
                        bookingItems = updatedBookingItems,
                        estimatedTotal = updatedEstimatedTotal,
                        servicedComponents = updatedServicedComponents,
                    )
                } else {
                    repository.updateWorkOrderMechanic(
                        workOrderId = target.id,
                        workshopId = workshopId,
                        statusDbValue = current.editStatus.dbValue,
                        notes = cleanedNotes,
                        claimMechanicId = if (target.mechanicId == null) currentUserId else null,
                        odometerKm = parsedOdometer,
                        nextServiceNote = cleanedNextNote,
                        nextServiceKm = parsedNextKm,
                        nextServiceDate = cleanedNextDate,
                        nextServiceEstimatedPrice = parsedNextPrice,
                        bookingItems = updatedBookingItems,
                        estimatedTotal = updatedEstimatedTotal,
                        servicedComponents = updatedServicedComponents,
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
        private val SCHEDULE_TIME_REGEX = Regex("^([01]?\\d|2[0-3]):[0-5]\\d$")

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                WorkOrderViewModel(SupabaseWorkOrderRepository())
            }
        }
    }
}
