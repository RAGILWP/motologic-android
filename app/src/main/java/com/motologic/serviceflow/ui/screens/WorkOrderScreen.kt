package com.motologic.serviceflow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WORK_ORDER_NEXT_SERVICE_PRESETS
import com.motologic.serviceflow.data.model.WORK_ORDER_SCHEDULE_TIME_SLOTS
import com.motologic.serviceflow.data.model.WORK_ORDER_VEHICLE_TYPES
import com.motologic.serviceflow.data.model.WorkOrderBookingItemDto
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderFilter
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.model.formatIndonesianDate
import com.motologic.serviceflow.data.model.formatIndonesianRupiah
import com.motologic.serviceflow.ui.session.SessionUiState
import com.motologic.serviceflow.ui.theme.Dimens
import com.motologic.serviceflow.ui.theme.MotoLogicThemeDefaults
import com.motologic.serviceflow.ui.workorder.WorkOrderUiState
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val woLocale: Locale = Locale.forLanguageTag("id-ID")
private val woDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", woLocale)

private fun formatWorkOrderTime(isoString: String?): String {
    if (isoString.isNullOrBlank()) return "-"
    return runCatching {
        OffsetDateTime.parse(isoString)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(woDateFormatter)
    }.getOrElse {
        isoString.take(16).replace("T", " ")
    }
}

@Composable
private fun statusBadgeColors(status: WorkOrderStatus): Pair<Color, Color> {
    val semanticColors = MotoLogicThemeDefaults.colors
    return when (status) {
        WorkOrderStatus.QUEUED -> semanticColors.warningContainer to semanticColors.onWarningContainer
        WorkOrderStatus.IN_PROGRESS -> semanticColors.infoContainer to semanticColors.onInfoContainer
        WorkOrderStatus.DONE -> semanticColors.successContainer to semanticColors.onSuccessContainer
        WorkOrderStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkOrderScreen(
    sessionState: SessionUiState.Authenticated,
    workOrderState: WorkOrderUiState,
    onFilterChange: (WorkOrderFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenCreate: () -> Unit,
    onCloseCreate: () -> Unit,
    onCreateNopolChange: (String) -> Unit,
    onCreateVehicleBrandChange: (String) -> Unit,
    onCreateVehicleModelChange: (String) -> Unit,
    onCreateVehicleTypeChange: (String?) -> Unit,
    onCreateOdometerChange: (String) -> Unit,
    onCreateScheduledDateChange: (String) -> Unit = {},
    onClearCreateScheduledDate: () -> Unit = {},
    onCreateScheduledTimeChange: (String) -> Unit = {},
    onSelectCreateScheduledTimeSlot: (String) -> Unit = {},
    onCreateCustomerChange: (String) -> Unit,
    onCreateWhatsappChange: (String) -> Unit,
    onCreateComplaintChange: (String) -> Unit,
    onCreateMechanicChange: (String?) -> Unit,
    onSubmitCreate: () -> Unit,
    onSelectWorkOrder: (WorkOrderDto) -> Unit,
    onCloseDetail: () -> Unit,
    onEditStatusChange: (WorkOrderStatus) -> Unit,
    onEditMechanicChange: (String?) -> Unit,
    onEditNotesChange: (String) -> Unit,
    onEditOdometerChange: (String) -> Unit,
    onEditScheduledDateChange: (String) -> Unit = {},
    onClearEditScheduledDate: () -> Unit = {},
    onEditScheduledTimeChange: (String) -> Unit = {},
    onSelectEditScheduledTimeSlot: (String) -> Unit = {},
    onEditNextServiceNoteChange: (String) -> Unit,
    onSelectNextServicePreset: (String) -> Unit,
    onEditNextServiceKmChange: (String) -> Unit,
    onQuickNextServiceKmDelta: (Int) -> Unit,
    onQuickNextServiceDateWeeks: (Long) -> Unit,
    onQuickNextServiceDateMonths: (Long) -> Unit,
    onEditNextServiceDateChange: (String) -> Unit = {},
    onClearNextServiceDate: () -> Unit,
    onEditNextServiceEstimatedPriceChange: (String) -> Unit = {},
    onToggleEditBookingItemChecked: (Int) -> Unit = {},
    onIncrementEditBookingItemQty: (Int) -> Unit = {},
    onDecrementEditBookingItemQty: (Int) -> Unit = {},
    onRemoveEditBookingItem: (Int) -> Unit = {},
    onOpenStockPicker: () -> Unit = {},
    onCloseStockPicker: () -> Unit = {},
    onStockPickerQueryChange: (String) -> Unit = {},
    onAddInventoryItemToChecklist: (InventoryItemDto) -> Unit = {},
    onToggleEditServicedComponent: (String) -> Unit = {},
    onSubmitUpdate: () -> Unit,
    onClaimWorkOrder: (WorkOrderDto) -> Unit,
    onProceedToPos: (WorkOrderDto) -> Unit,
    onDismissSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val canManage = sessionState.role.canManageWorkOrders
    val isMechanic = sessionState.role == WorkshopRole.MECHANIC

    val mechanicNameMap = workOrderState.mechanicNameMap
    val queuedCount = workOrderState.queuedCount
    val inProgressCount = workOrderState.inProgressCount
    val doneCount = workOrderState.doneCount
    val filteredOrders = workOrderState.filteredOrders

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.md, vertical = Dimens.smMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        // Kartu Ringkasan Antrean + Tombol Buat WO (khusus Owner/Admin/Cashier)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Dimens.radiusLg),
            colors = CardDefaults.cardColors(containerColor = semanticColors.bannerContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = Dimens.elevationMd),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.md),
                verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ANTREAN SERVIS BENGKEL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semanticColors.onBannerMuted,
                        )
                        Text(
                            text = "${workOrderState.activeCount} Unit Aktif",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = semanticColors.onBanner,
                        )
                    }

                    if (canManage) {
                        Spacer(modifier = Modifier.width(Dimens.sm))
                        Button(
                            onClick = onOpenCreate,
                            shape = RoundedCornerShape(Dimens.radiusSm),
                            contentPadding = PaddingValues(horizontal = Dimens.smMd, vertical = Dimens.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(Dimens.iconSm),
                            )
                            Spacer(modifier = Modifier.width(Dimens.xs))
                            Text(
                                text = "Buat WO",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) {
                    QueueCounterPill(
                        label = "Antre",
                        count = queuedCount,
                        accent = semanticColors.bannerAccentWarning,
                    )
                    QueueCounterPill(
                        label = "Dikerjakan",
                        count = inProgressCount,
                        accent = semanticColors.bannerAccentInfo,
                    )
                    QueueCounterPill(
                        label = "Selesai",
                        count = doneCount,
                        accent = semanticColors.bannerAccentSuccess,
                    )
                }
            }
        }

        // Banner Sukses
        if (!workOrderState.successMessage.isNullOrBlank()) {
            Surface(
                color = semanticColors.successContainer,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Dimens.smMd, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = workOrderState.successMessage,
                        color = semanticColors.onSuccessContainer,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = Dimens.xs),
                    )
                    IconButton(onClick = onDismissSuccess) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Tutup notifikasi",
                            tint = semanticColors.onSuccessContainer,
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                    }
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = workOrderState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Cari nopol, motor, keluhan, pelanggan, atau mekanik...") },
            leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = "Cari antrean") },
            trailingIcon = {
                if (workOrderState.searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Bersihkan pencarian")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Filter Status: Semua / Antre / Dikerjakan / Selesai
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            WorkOrderFilter.entries.forEach { filter ->
                FilterChip(
                    selected = workOrderState.selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label, fontWeight = FontWeight.SemiBold) },
                )
            }
        }

        // Daftar Work Order dengan Pull-to-Refresh
        PullToRefreshBox(
            isRefreshing = workOrderState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                workOrderState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(Dimens.smMd))
                            Text(
                                text = "Memuat antrean servis...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                !workOrderState.errorMessage.isNullOrBlank() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(Dimens.radiusLg),
                    ) {
                        Column(
                            modifier = Modifier.padding(Dimens.md),
                            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                        ) {
                            Text(
                                text = "Gagal Memuat Antrean Servis",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = workOrderState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Button(
                                onClick = onRefresh,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                            ) {
                                Text("Coba Lagi")
                            }
                        }
                    }
                }

                filteredOrders.isEmpty() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(Dimens.radiusLg),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(Dimens.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(50),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Build,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(Dimens.smMd)
                                        .size(Dimens.lg),
                                )
                            }
                            Text(
                                text = if (workOrderState.workOrders.isEmpty()) {
                                    "Belum ada antrean servis"
                                } else {
                                    "Tidak ada Work Order yang cocok"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (workOrderState.workOrders.isEmpty()) {
                                    if (canManage) {
                                        "Tekan tombol 'Buat WO' untuk mencatat kendaraan yang masuk servis."
                                    } else {
                                        "Antrean kendaraan yang didaftarkan kasir akan tampil di sini."
                                    }
                                } else {
                                    "Coba pilih filter status lain atau ubah kata kunci pencarian."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = Dimens.md),
                        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                    ) {
                        items(
                            items = filteredOrders,
                            key = { it.id },
                        ) { wo ->
                            val assignedName = wo.mechanicId?.let { id ->
                                mechanicNameMap[id] ?: if (id == sessionState.userId) "Anda" else "Mekanik"
                            }
                            val isAssignedToSelf = wo.mechanicId == sessionState.userId
                            val canClaim = isMechanic &&
                                wo.mechanicId == null &&
                                (wo.parsedStatus == WorkOrderStatus.QUEUED || wo.parsedStatus == WorkOrderStatus.IN_PROGRESS)
                            val canProceedToPos = sessionState.role.canUsePos &&
                                wo.parsedStatus == WorkOrderStatus.DONE &&
                                !wo.isPaid

                            WorkOrderCard(
                                wo = wo,
                                assignedMechanicName = assignedName,
                                isAssignedToSelf = isAssignedToSelf,
                                canClaim = canClaim,
                                isClaiming = workOrderState.claimingWorkOrderId == wo.id,
                                canProceedToPos = canProceedToPos,
                                onClaimClick = { onClaimWorkOrder(wo) },
                                onProceedToPosClick = { onProceedToPos(wo) },
                                onClick = { onSelectWorkOrder(wo) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Bottom Sheet: Buat Work Order Baru (khusus Owner/Admin/Cashier)
    if (canManage && workOrderState.isCreateSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseCreate,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            CreateWorkOrderSheetContent(
                workOrderState = workOrderState,
                mechanics = workOrderState.mechanics,
                onNopolChange = onCreateNopolChange,
                onVehicleBrandChange = onCreateVehicleBrandChange,
                onVehicleModelChange = onCreateVehicleModelChange,
                onVehicleTypeChange = onCreateVehicleTypeChange,
                onOdometerChange = onCreateOdometerChange,
                onScheduledDateChange = onCreateScheduledDateChange,
                onClearScheduledDate = onClearCreateScheduledDate,
                onScheduledTimeChange = onCreateScheduledTimeChange,
                onSelectScheduledTimeSlot = onSelectCreateScheduledTimeSlot,
                onCustomerChange = onCreateCustomerChange,
                onWhatsappChange = onCreateWhatsappChange,
                onComplaintChange = onCreateComplaintChange,
                onMechanicChange = onCreateMechanicChange,
                onSubmit = onSubmitCreate,
                onClose = onCloseCreate,
            )
        }
    }

    // Modal Bottom Sheet: Detail & Update Work Order
    val selectedWo = workOrderState.selectedWorkOrder
    if (selectedWo != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseDetail,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            UpdateWorkOrderSheetContent(
                wo = selectedWo,
                workOrderState = workOrderState,
                inventoryItems = sessionState.inventoryItems,
                mechanics = workOrderState.mechanics,
                mechanicNameMap = mechanicNameMap,
                role = sessionState.role,
                currentUserId = sessionState.userId,
                onStatusChange = onEditStatusChange,
                onMechanicChange = onEditMechanicChange,
                onNotesChange = onEditNotesChange,
                onOdometerChange = onEditOdometerChange,
                onScheduledDateChange = onEditScheduledDateChange,
                onClearScheduledDate = onClearEditScheduledDate,
                onScheduledTimeChange = onEditScheduledTimeChange,
                onSelectScheduledTimeSlot = onSelectEditScheduledTimeSlot,
                onNextServiceNoteChange = onEditNextServiceNoteChange,
                onSelectNextServicePreset = onSelectNextServicePreset,
                onNextServiceKmChange = onEditNextServiceKmChange,
                onQuickNextServiceKmDelta = onQuickNextServiceKmDelta,
                onQuickNextServiceDateWeeks = onQuickNextServiceDateWeeks,
                onQuickNextServiceDateMonths = onQuickNextServiceDateMonths,
                onNextServiceDateChange = onEditNextServiceDateChange,
                onClearNextServiceDate = onClearNextServiceDate,
                onNextServiceEstimatedPriceChange = onEditNextServiceEstimatedPriceChange,
                onToggleBookingItemChecked = onToggleEditBookingItemChecked,
                onIncrementBookingItemQty = onIncrementEditBookingItemQty,
                onDecrementBookingItemQty = onDecrementEditBookingItemQty,
                onRemoveBookingItem = onRemoveEditBookingItem,
                onOpenStockPicker = onOpenStockPicker,
                onCloseStockPicker = onCloseStockPicker,
                onStockPickerQueryChange = onStockPickerQueryChange,
                onAddInventoryItemToChecklist = onAddInventoryItemToChecklist,
                onToggleServicedComponent = onToggleEditServicedComponent,
                onSubmit = onSubmitUpdate,
                onProceedToPos = { onProceedToPos(selectedWo) },
                onClose = onCloseDetail,
            )
        }
    }
}

@Composable
private fun QueueCounterPill(label: String, count: Int, accent: Color) {
    val semanticColors = MotoLogicThemeDefaults.colors

    Surface(
        color = semanticColors.bannerPillContainer,
        shape = RoundedCornerShape(Dimens.radiusSm),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.smMd, vertical = Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = semanticColors.onBannerMuted,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkOrderCard(
    wo: WorkOrderDto,
    assignedMechanicName: String?,
    isAssignedToSelf: Boolean,
    canClaim: Boolean,
    isClaiming: Boolean,
    canProceedToPos: Boolean,
    onClaimClick: () -> Unit,
    onProceedToPosClick: () -> Unit,
    onClick: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val status = wo.parsedStatus
    val (badgeBg, badgeText) = statusBadgeColors(status)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(Dimens.radiusMd),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = Dimens.elevationSm),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.smMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            // Baris 1: Badge Nopol di kiri & waktu di kanan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(Dimens.radiusXs),
                ) {
                    Text(
                        text = wo.displayNopol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Text(
                    text = formatWorkOrderTime(wo.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            // Baris 2: Badge Status & Pill Sudah Dibayar (FlowRow agar teks tidak pernah terpotong)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(Dimens.radiusXs),
                ) {
                    Text(
                        text = status.label,
                        color = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                    )
                }

                if (wo.isPaid) {
                    Surface(
                        color = semanticColors.successContainer,
                        shape = RoundedCornerShape(Dimens.radiusXs),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = semanticColors.onSuccessContainer,
                                modifier = Modifier.size(Dimens.iconXs),
                            )
                            Text(
                                text = "Sudah Dibayar",
                                color = semanticColors.onSuccessContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            Text(
                text = wo.displayCleanComplaint,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (!wo.displayCustomerName.isNullOrBlank() || !wo.displayWhatsapp.isNullOrBlank()) {
                val customerText = listOfNotNull(wo.displayCustomerName, wo.displayWhatsapp)
                    .joinToString(" • ")
                Text(
                    text = customerText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            wo.displayVehicleSummary?.let { vehicleSummary ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.TwoWheeler,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                    Text(
                        text = vehicleSummary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            wo.displayScheduledSlot?.let { scheduledSlot ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = semanticColors.onInfoContainer,
                        modifier = Modifier.size(Dimens.iconXs),
                    )
                    Text(
                        text = "Jadwal: $scheduledSlot",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (wo.displayBookingItems.isNotEmpty()) {
                val estSuffix = wo.displayEstimatedTotal?.let { " • Est. $it" }.orEmpty()
                val itemsSummary = wo.displayBookingItems.take(2).joinToString(", ") {
                    if (it.safeQty > 1) "${it.name} x${it.safeQty}" else it.name
                }
                val moreSuffix = if (wo.displayBookingItems.size > 2) {
                    " (+${wo.displayBookingItems.size - 2})"
                } else {
                    ""
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingCart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(Dimens.iconXs),
                    )
                    Text(
                        text = "Pesanan: $itemsSummary$moreSuffix$estSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!wo.displayNotes.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(Dimens.radiusSm),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Catatan: ${wo.displayNotes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.smMd, vertical = Dimens.xs),
                    )
                }
            }

            wo.displayNextServiceSummary?.let { nextSummary ->
                Surface(
                    color = semanticColors.infoContainer,
                    shape = RoundedCornerShape(Dimens.radiusSm),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.smMd, vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventRepeat,
                            contentDescription = null,
                            tint = semanticColors.onInfoContainer,
                            modifier = Modifier.size(Dimens.iconXs),
                        )
                        Text(
                            text = "Saran berikutnya: $nextSummary",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semanticColors.onInfoContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = if (assignedMechanicName != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                    Text(
                        text = when {
                            isAssignedToSelf -> "Mekanik: ${assignedMechanicName ?: "Anda"} (Anda)"
                            assignedMechanicName != null -> "Mekanik: $assignedMechanicName"
                            else -> "Belum ditugaskan"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isAssignedToSelf) FontWeight.Bold else FontWeight.Medium,
                        color = if (assignedMechanicName != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                if (canClaim) {
                    Spacer(modifier = Modifier.width(Dimens.sm))
                    OutlinedButton(
                        onClick = onClaimClick,
                        enabled = !isClaiming,
                        shape = RoundedCornerShape(Dimens.radiusSm),
                        contentPadding = PaddingValues(horizontal = Dimens.smMd, vertical = Dimens.xs),
                    ) {
                        if (isClaiming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(Dimens.iconXs),
                                strokeWidth = Dimens.strokeThin,
                            )
                        } else {
                            Text(
                                text = "Ambil & Kerjakan",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else if (canProceedToPos) {
                    Spacer(modifier = Modifier.width(Dimens.sm))
                    Button(
                        onClick = onProceedToPosClick,
                        shape = RoundedCornerShape(Dimens.radiusSm),
                        contentPadding = PaddingValues(horizontal = Dimens.smMd, vertical = Dimens.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PointOfSale,
                            contentDescription = null,
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                        Spacer(modifier = Modifier.width(Dimens.xs))
                        Text(
                            text = "Bayar di Kasir",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateWorkOrderSheetContent(
    workOrderState: WorkOrderUiState,
    mechanics: List<WorkshopMechanicDto>,
    onNopolChange: (String) -> Unit,
    onVehicleBrandChange: (String) -> Unit,
    onVehicleModelChange: (String) -> Unit,
    onVehicleTypeChange: (String?) -> Unit,
    onOdometerChange: (String) -> Unit,
    onScheduledDateChange: (String) -> Unit,
    onClearScheduledDate: () -> Unit,
    onScheduledTimeChange: (String) -> Unit,
    onSelectScheduledTimeSlot: (String) -> Unit,
    onCustomerChange: (String) -> Unit,
    onWhatsappChange: (String) -> Unit,
    onComplaintChange: (String) -> Unit,
    onMechanicChange: (String?) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
) {
    var showCreateScheduleDatePicker by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.sheetHorizontal)
            .padding(bottom = Dimens.sheetBottom),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Buat Work Order Baru",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                enabled = !workOrderState.isSubmittingCreate,
            ) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Tutup")
            }
        }

        OutlinedTextField(
            value = workOrderState.createNopol,
            onValueChange = onNopolChange,
            label = { Text("Nomor Polisi *") },
            placeholder = { Text("Contoh: AB 1234 CD") },
            singleLine = true,
            enabled = !workOrderState.isSubmittingCreate,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Detail Kendaraan (Opsional — untuk pelanggan walk-in)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            OutlinedTextField(
                value = workOrderState.createVehicleBrand,
                onValueChange = onVehicleBrandChange,
                label = { Text("Merk (Opsional)") },
                placeholder = { Text("Honda / Yamaha") },
                singleLine = true,
                enabled = !workOrderState.isSubmittingCreate,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = workOrderState.createVehicleModel,
                onValueChange = onVehicleModelChange,
                label = { Text("Model (Opsional)") },
                placeholder = { Text("Vario 160 / WR 155") },
                singleLine = true,
                enabled = !workOrderState.isSubmittingCreate,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.weight(1f),
            )
        }

        Text(
            text = "Jenis Motor (Opsional)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            WORK_ORDER_VEHICLE_TYPES.forEach { vehicleType ->
                FilterChip(
                    selected = workOrderState.createVehicleType == vehicleType,
                    onClick = {
                        if (!workOrderState.isSubmittingCreate) {
                            onVehicleTypeChange(vehicleType)
                        }
                    },
                    label = { Text(vehicleType, fontWeight = FontWeight.SemiBold) },
                    enabled = !workOrderState.isSubmittingCreate,
                )
            }
        }

        OutlinedTextField(
            value = workOrderState.createOdometerInput,
            onValueChange = onOdometerChange,
            label = { Text("Odometer (Opsional)") },
            placeholder = { Text("Contoh: 16500") },
            suffix = { Text("km") },
            singleLine = true,
            enabled = !workOrderState.isSubmittingCreate,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Jadwal Servis (Opsional — untuk walk-in / janji temu)
        Text(
            text = "Jadwal Servis (Opsional)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AssistChip(
                onClick = {
                    if (!workOrderState.isSubmittingCreate) {
                        showCreateScheduleDatePicker = true
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                },
                label = {
                    val formatted = formatIndonesianDate(workOrderState.createScheduledDate)
                    Text(
                        text = formatted?.let { "Tanggal: $it" } ?: "Pilih Tanggal Servis",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                enabled = !workOrderState.isSubmittingCreate,
            )
            if (workOrderState.createScheduledDate.isNotBlank()) {
                AssistChip(
                    onClick = { if (!workOrderState.isSubmittingCreate) onClearScheduledDate() },
                    label = { Text("Reset Tanggal", style = MaterialTheme.typography.labelSmall) },
                    enabled = !workOrderState.isSubmittingCreate,
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WORK_ORDER_SCHEDULE_TIME_SLOTS.forEach { slot ->
                FilterChip(
                    selected = workOrderState.createScheduledTime == slot,
                    onClick = {
                        if (!workOrderState.isSubmittingCreate) {
                            onSelectScheduledTimeSlot(slot)
                        }
                    },
                    label = { Text(slot, fontWeight = FontWeight.SemiBold) },
                    enabled = !workOrderState.isSubmittingCreate,
                )
            }
        }

        OutlinedTextField(
            value = workOrderState.createScheduledTime,
            onValueChange = onScheduledTimeChange,
            label = { Text("Jam Servis (Opsional)") },
            placeholder = { Text("Contoh: 10:00 atau 14:30") },
            suffix = { Text("WIB") },
            singleLine = true,
            enabled = !workOrderState.isSubmittingCreate,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = workOrderState.createComplaint,
            onValueChange = onComplaintChange,
            label = { Text("Keluhan / Pekerjaan Servis *") },
            placeholder = { Text("Contoh: Ganti oli, servis CVT, rem depan bunyi") },
            minLines = 2,
            maxLines = 4,
            enabled = !workOrderState.isSubmittingCreate,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = workOrderState.createCustomerName,
            onValueChange = onCustomerChange,
            label = { Text("Nama Pelanggan (Opsional)") },
            placeholder = { Text("Contoh: Pak Budi") },
            singleLine = true,
            enabled = !workOrderState.isSubmittingCreate,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = workOrderState.createWhatsapp,
            onValueChange = onWhatsappChange,
            label = { Text("No. WhatsApp (Opsional)") },
            placeholder = { Text("0812xxxxxxxx") },
            singleLine = true,
            enabled = !workOrderState.isSubmittingCreate,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "Tugaskan Mekanik (Opsional)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            FilterChip(
                selected = workOrderState.createMechanicId == null,
                onClick = { if (!workOrderState.isSubmittingCreate) onMechanicChange(null) },
                label = { Text("Belum Ditugaskan", fontWeight = FontWeight.SemiBold) },
                enabled = !workOrderState.isSubmittingCreate,
            )
            mechanics.forEach { mech ->
                FilterChip(
                    selected = workOrderState.createMechanicId == mech.resolvedId,
                    onClick = { if (!workOrderState.isSubmittingCreate) onMechanicChange(mech.resolvedId) },
                    label = { Text(mech.displayName, fontWeight = FontWeight.SemiBold) },
                    enabled = !workOrderState.isSubmittingCreate,
                )
            }
        }

        if (!workOrderState.createError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = workOrderState.createError,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(Dimens.smMd),
                )
            }
        }

        HorizontalDivider()

        Button(
            onClick = onSubmit,
            enabled = !workOrderState.isSubmittingCreate,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget),
            shape = RoundedCornerShape(Dimens.radiusMd),
        ) {
            if (workOrderState.isSubmittingCreate) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.spinnerMd),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = Dimens.strokeThin,
                )
                Spacer(modifier = Modifier.width(Dimens.sm))
                Text("Menyimpan Work Order...", fontWeight = FontWeight.Bold)
            } else {
                Text("Simpan ke Antrean", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showCreateScheduleDatePicker) {
        WorkOrderDatePickerDialog(
            initialIsoDate = workOrderState.createScheduledDate,
            onDateSelected = { iso ->
                showCreateScheduleDatePicker = false
                onScheduledDateChange(iso)
            },
            onDismiss = { showCreateScheduleDatePicker = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateWorkOrderSheetContent(
    wo: WorkOrderDto,
    workOrderState: WorkOrderUiState,
    inventoryItems: List<InventoryItemDto>,
    mechanics: List<WorkshopMechanicDto>,
    mechanicNameMap: Map<String, String>,
    role: WorkshopRole,
    currentUserId: String,
    onStatusChange: (WorkOrderStatus) -> Unit,
    onMechanicChange: (String?) -> Unit,
    onNotesChange: (String) -> Unit,
    onOdometerChange: (String) -> Unit,
    onScheduledDateChange: (String) -> Unit,
    onClearScheduledDate: () -> Unit,
    onScheduledTimeChange: (String) -> Unit,
    onSelectScheduledTimeSlot: (String) -> Unit,
    onNextServiceNoteChange: (String) -> Unit,
    onSelectNextServicePreset: (String) -> Unit,
    onNextServiceKmChange: (String) -> Unit,
    onQuickNextServiceKmDelta: (Int) -> Unit,
    onQuickNextServiceDateWeeks: (Long) -> Unit,
    onQuickNextServiceDateMonths: (Long) -> Unit,
    onNextServiceDateChange: (String) -> Unit,
    onClearNextServiceDate: () -> Unit,
    onNextServiceEstimatedPriceChange: (String) -> Unit,
    onToggleBookingItemChecked: (Int) -> Unit,
    onIncrementBookingItemQty: (Int) -> Unit,
    onDecrementBookingItemQty: (Int) -> Unit,
    onRemoveBookingItem: (Int) -> Unit,
    onOpenStockPicker: () -> Unit,
    onCloseStockPicker: () -> Unit,
    onStockPickerQueryChange: (String) -> Unit,
    onAddInventoryItemToChecklist: (InventoryItemDto) -> Unit,
    onToggleServicedComponent: (String) -> Unit,
    onSubmit: () -> Unit,
    onProceedToPos: () -> Unit,
    onClose: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    var showNextServiceDatePicker by remember { mutableStateOf(false) }
    var showEditScheduleDatePicker by remember { mutableStateOf(false) }
    val isFrontOffice = role.canManageWorkOrders
    val canProceedToPos = role.canUsePos && wo.parsedStatus == WorkOrderStatus.DONE && !wo.isPaid
    val isMechanicAssignedElsewhere = !isFrontOffice &&
        wo.mechanicId != null &&
        wo.mechanicId != currentUserId
    val isCancelledForMechanic = !isFrontOffice && wo.parsedStatus == WorkOrderStatus.CANCELLED
    val canEdit = isFrontOffice || (!isMechanicAssignedElsewhere && !isCancelledForMechanic)

    val selectableStatuses = if (isFrontOffice) {
        WorkOrderStatus.entries
    } else {
        listOf(WorkOrderStatus.QUEUED, WorkOrderStatus.IN_PROGRESS, WorkOrderStatus.DONE)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.sheetHorizontal)
            .padding(bottom = Dimens.sheetBottom),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Detail Work Order",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "${wo.shortCode} • ${wo.displayNopol}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onClose,
                enabled = !workOrderState.isSubmittingUpdate,
            ) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Tutup")
            }
        }

        // Info Pelanggan & Keluhan
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.smMd),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                WoInfoRow(label = "Masuk", value = formatWorkOrderTime(wo.createdAt))
                wo.displayScheduledSlot?.let { slot ->
                    WoInfoRow(label = "Jadwal Servis", value = slot)
                }
                WoInfoRow(label = "Kendaraan", value = wo.displayNopol)
                WoInfoRow(label = "Merk & Model", value = wo.displayVehicleName ?: "-")
                WoInfoRow(label = "Jenis Motor", value = wo.displayVehicleType ?: "-")
                WoInfoRow(label = "Odometer", value = wo.displayOdometer ?: "-")
                wo.displayCustomerName?.let { customer ->
                    WoInfoRow(label = "Pelanggan", value = customer)
                }
                wo.displayWhatsapp?.let { wa ->
                    WoInfoRow(label = "WhatsApp", value = wa)
                }
                WoInfoRow(
                    label = "Mekanik",
                    value = wo.mechanicId?.let { mechanicNameMap[it] ?: "Mekanik" } ?: "Belum ditugaskan",
                )
                wo.displayNextServiceSummary?.let { nextSummary ->
                    WoInfoRow(label = "Servis Berikutnya", value = nextSummary)
                }
            }
        }

        // BLOK 1: Keluhan Pelanggan (terpisah bersih dari daftar barang/jasa)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.smMd),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(
                    text = "Keluhan Pelanggan",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = wo.displayCleanComplaint,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        // BLOK 2: Checklist Pesanan Barang & Jasa (centang/lepas, qty, tambah dari stok)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.smMd),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ShoppingCart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                        Text(
                            text = "Checklist Pesanan Barang & Jasa",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (canEdit && !wo.isPaid) {
                        Spacer(modifier = Modifier.width(Dimens.xs))
                        FilledTonalButton(
                            onClick = onOpenStockPicker,
                            enabled = !workOrderState.isSubmittingUpdate,
                            shape = RoundedCornerShape(Dimens.radiusSm),
                            contentPadding = PaddingValues(horizontal = Dimens.sm, vertical = Dimens.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(Dimens.iconXs),
                            )
                            Spacer(modifier = Modifier.width(Dimens.xxs))
                            Text(
                                text = "Tambah dari Stok",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (workOrderState.editBookingItems.isEmpty()) {
                    Text(
                        text = if (canEdit && !wo.isPaid) {
                            "Belum ada item pesanan. Ketuk '+ Tambah dari Stok' untuk memasukkan barang/jasa ke checklist WO."
                        } else {
                            "Belum ada daftar pesanan barang/jasa pada WO ini."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        workOrderState.editBookingItems.forEachIndexed { index, item ->
                            WorkOrderChecklistItemRow(
                                item = item,
                                editable = canEdit && !wo.isPaid && !workOrderState.isSubmittingUpdate,
                                onToggleChecked = { onToggleBookingItemChecked(index) },
                                onIncrementQty = { onIncrementBookingItemQty(index) },
                                onDecrementQty = { onDecrementBookingItemQty(index) },
                                onRemove = { onRemoveBookingItem(index) },
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.xxs))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Estimasi Total (${workOrderState.editCheckedItemsCount} tercentang)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatIndonesianRupiah(workOrderState.editEstimatedTotal) ?: "Rp 0",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Status Pembayaran WO & Tombol Lanjut ke Kasir
        if (wo.isPaid) {
            Surface(
                color = semanticColors.successContainer,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Dimens.smMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = semanticColors.onSuccessContainer,
                        modifier = Modifier.size(Dimens.iconMd),
                    )
                    Text(
                        text = "Sudah Dibayar (Struk #${wo.transactionId?.take(8)?.uppercase().orEmpty()})",
                        color = semanticColors.onSuccessContainer,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        } else if (canProceedToPos) {
            Button(
                onClick = onProceedToPos,
                enabled = !workOrderState.isSubmittingUpdate,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.minTouchTarget),
                shape = RoundedCornerShape(Dimens.radiusMd),
                colors = ButtonDefaults.buttonColors(
                    containerColor = semanticColors.success,
                    contentColor = semanticColors.onSuccess,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.PointOfSale,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.iconMd),
                )
                Spacer(modifier = Modifier.width(Dimens.sm))
                Text(
                    text = "Bayar di Kasir (Auto-Isi Keranjang)",
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (!canEdit) {
            Surface(
                color = semanticColors.warningContainer,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isCancelledForMechanic) {
                        "Work Order ini sudah dibatalkan (mode baca saja)."
                    } else {
                        "Work Order ini sudah ditugaskan ke mekanik lain (mode baca saja)."
                    },
                    color = semanticColors.onWarningContainer,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(Dimens.smMd),
                )
            }
        } else {
            // Pilih Status Pengerjaan
            Text(
                text = "Status Pengerjaan",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                selectableStatuses.forEach { st ->
                    FilterChip(
                        selected = workOrderState.editStatus == st,
                        onClick = { if (!workOrderState.isSubmittingUpdate) onStatusChange(st) },
                        label = { Text(st.label, fontWeight = FontWeight.Bold) },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                }
            }

            // Pilih Mekanik (hanya Owner/Admin/Cashier)
            if (isFrontOffice) {
                Text(
                    text = "Penugasan Mekanik",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) {
                    FilterChip(
                        selected = workOrderState.editMechanicId == null,
                        onClick = { if (!workOrderState.isSubmittingUpdate) onMechanicChange(null) },
                        label = { Text("Belum Ditugaskan", fontWeight = FontWeight.SemiBold) },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                    mechanics.forEach { mech ->
                        FilterChip(
                            selected = workOrderState.editMechanicId == mech.resolvedId,
                            onClick = { if (!workOrderState.isSubmittingUpdate) onMechanicChange(mech.resolvedId) },
                            label = { Text(mech.displayName, fontWeight = FontWeight.SemiBold) },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                }
            } else if (wo.mechanicId == null) {
                Text(
                    text = "Menyimpan perubahan ini akan otomatis menugaskan Work Order ke akun Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Edit Jadwal Servis (khusus Front Office)
            if (isFrontOffice) {
                Text(
                    text = "Jadwal Servis (Opsional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(
                        onClick = {
                            if (!workOrderState.isSubmittingUpdate) {
                                showEditScheduleDatePicker = true
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(Dimens.iconSm),
                            )
                        },
                        label = {
                            val formatted = formatIndonesianDate(workOrderState.editScheduledDate)
                            Text(
                                text = formatted?.let { "Tanggal: $it" } ?: "Pilih Tanggal",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                    if (workOrderState.editScheduledDate.isNotBlank()) {
                        AssistChip(
                            onClick = { if (!workOrderState.isSubmittingUpdate) onClearScheduledDate() },
                            label = { Text("Reset", style = MaterialTheme.typography.labelSmall) },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                    WORK_ORDER_SCHEDULE_TIME_SLOTS.forEach { slot ->
                        FilterChip(
                            selected = workOrderState.editScheduledTime == slot,
                            onClick = {
                                if (!workOrderState.isSubmittingUpdate) {
                                    onSelectScheduledTimeSlot(slot)
                                }
                            },
                            label = { Text(slot, style = MaterialTheme.typography.labelSmall) },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                }
                OutlinedTextField(
                    value = workOrderState.editScheduledTime,
                    onValueChange = onScheduledTimeChange,
                    label = { Text("Jam Servis (Opsional)") },
                    placeholder = { Text("Contoh: 10:00") },
                    suffix = { Text("WIB") },
                    singleLine = true,
                    enabled = !workOrderState.isSubmittingUpdate,
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Odometer Aktual (Opsional)
            OutlinedTextField(
                value = workOrderState.editOdometerInput,
                onValueChange = onOdometerChange,
                label = { Text("Odometer Aktual (km)") },
                placeholder = { Text("Contoh: 16500") },
                suffix = { Text("km") },
                supportingText = {
                    Text("KM baru (≥ KM sebelumnya) otomatis tersinkron ke aplikasi pengguna motor.")
                },
                singleLine = true,
                enabled = !workOrderState.isSubmittingUpdate,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            )

            // Blok 3: Komponen yang Diservis (Auto-Update ke Motor Pengguna)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(
                    text = "Komponen yang Diservis (Auto-Update ke Motor Pengguna)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Komponen terpilih otomatis memperbarui kesehatan motor pengendara saat servis selesai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    workOrderState.editServicedComponentOptions.forEach { comp ->
                        val isSelected = workOrderState.editServicedComponents.any {
                            it.equals(comp, ignoreCase = true)
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (!workOrderState.isSubmittingUpdate) {
                                    onToggleServicedComponent(comp)
                                }
                            },
                            label = {
                                Text(
                                    text = comp,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                }
            }

            // Catatan Mekanik
            OutlinedTextField(
                value = workOrderState.editNotes,
                onValueChange = onNotesChange,
                label = { Text("Catatan Mekanik / Pengerjaan") },
                placeholder = { Text("Contoh: Kampas rem belakang sudah tipis, disarankan ganti") },
                minLines = 2,
                maxLines = 4,
                enabled = !workOrderState.isSubmittingUpdate,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider()

            // Bagian Opsional: Rekomendasi Servis Berikutnya
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.EventRepeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                    Text(
                        text = "Rekomendasi Servis Berikutnya (Opsional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Saran Servis + Chip Cepat
                OutlinedTextField(
                    value = workOrderState.editNextServiceNote,
                    onValueChange = onNextServiceNoteChange,
                    label = { Text("Saran Servis") },
                    placeholder = { Text("Contoh: Ganti Oli Mesin / Cek Kampas Rem") },
                    singleLine = true,
                    enabled = !workOrderState.isSubmittingUpdate,
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WORK_ORDER_NEXT_SERVICE_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = workOrderState.editNextServiceNote.trim()
                                .equals(preset, ignoreCase = true),
                            onClick = {
                                if (!workOrderState.isSubmittingUpdate) {
                                    onSelectNextServicePreset(preset)
                                }
                            },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                }

                // Target KM Berikutnya + Tombol Cepat
                OutlinedTextField(
                    value = workOrderState.editNextServiceKmInput,
                    onValueChange = onNextServiceKmChange,
                    label = { Text("Target KM Berikutnya") },
                    placeholder = { Text("Contoh: 37000") },
                    suffix = { Text("km") },
                    singleLine = true,
                    enabled = !workOrderState.isSubmittingUpdate,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        500 to "+500 km",
                        1_000 to "+1.000 km",
                        2_000 to "+2.000 km",
                    ).forEach { (delta, label) ->
                        AssistChip(
                            onClick = {
                                if (!workOrderState.isSubmittingUpdate) {
                                    onQuickNextServiceKmDelta(delta)
                                }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                }

                // Target Waktu + Preview Tanggal Indonesia
                Text(
                    text = "Target Waktu",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(
                        onClick = {
                            if (!workOrderState.isSubmittingUpdate) onQuickNextServiceDateWeeks(1L)
                        },
                        label = { Text("+1 Minggu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                    AssistChip(
                        onClick = {
                            if (!workOrderState.isSubmittingUpdate) onQuickNextServiceDateWeeks(2L)
                        },
                        label = { Text("+2 Minggu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                    AssistChip(
                        onClick = {
                            if (!workOrderState.isSubmittingUpdate) onQuickNextServiceDateMonths(1L)
                        },
                        label = { Text("+1 Bulan", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                    AssistChip(
                        onClick = {
                            if (!workOrderState.isSubmittingUpdate) showNextServiceDatePicker = true
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(Dimens.iconXs),
                            )
                        },
                        label = { Text("Pilih Kalender", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                        enabled = !workOrderState.isSubmittingUpdate,
                    )
                    if (workOrderState.editNextServiceDate.isNotBlank()) {
                        AssistChip(
                            onClick = {
                                if (!workOrderState.isSubmittingUpdate) onClearNextServiceDate()
                            },
                            label = { Text("Reset", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                            enabled = !workOrderState.isSubmittingUpdate,
                        )
                    }
                }

                val formattedDatePreview = formatIndonesianDate(workOrderState.editNextServiceDate)
                if (formattedDatePreview != null) {
                    Surface(
                        color = semanticColors.infoContainer,
                        shape = RoundedCornerShape(Dimens.radiusSm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Target tanggal servis berikutnya: $formattedDatePreview (${workOrderState.editNextServiceDate})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semanticColors.onInfoContainer,
                            modifier = Modifier.padding(horizontal = Dimens.smMd, vertical = Dimens.xs),
                        )
                    }
                }

                // Estimasi Biaya Rekomendasi (Rp)
                OutlinedTextField(
                    value = workOrderState.editNextServiceEstimatedPriceInput,
                    onValueChange = onNextServiceEstimatedPriceChange,
                    label = { Text("Estimasi Biaya Rekomendasi (Rp)") },
                    placeholder = { Text("Contoh: 85000") },
                    prefix = { Text("Rp ") },
                    supportingText = {
                        Text("Opsional — estimasi harga servis berikutnya yang tampil di aplikasi konsumen.")
                    },
                    singleLine = true,
                    enabled = !workOrderState.isSubmittingUpdate,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!workOrderState.updateError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = workOrderState.updateError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(Dimens.smMd),
                    )
                }
            }

            HorizontalDivider()

            Button(
                onClick = onSubmit,
                enabled = !workOrderState.isSubmittingUpdate,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.minTouchTarget),
                shape = RoundedCornerShape(Dimens.radiusMd),
            ) {
                if (workOrderState.isSubmittingUpdate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.spinnerMd),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = Dimens.strokeThin,
                    )
                    Spacer(modifier = Modifier.width(Dimens.sm))
                    Text("Menyimpan Perubahan...", fontWeight = FontWeight.Bold)
                } else {
                    Text("Simpan Perubahan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showNextServiceDatePicker) {
        WorkOrderDatePickerDialog(
            initialIsoDate = workOrderState.editNextServiceDate,
            onDateSelected = { iso ->
                showNextServiceDatePicker = false
                onNextServiceDateChange(iso)
            },
            onDismiss = { showNextServiceDatePicker = false },
        )
    }

    if (showEditScheduleDatePicker) {
        WorkOrderDatePickerDialog(
            initialIsoDate = workOrderState.editScheduledDate,
            onDateSelected = { iso ->
                showEditScheduleDatePicker = false
                onScheduledDateChange(iso)
            },
            onDismiss = { showEditScheduleDatePicker = false },
        )
    }

    if (workOrderState.isStockPickerOpen) {
        WorkOrderStockPickerDialog(
            inventoryItems = inventoryItems,
            query = workOrderState.stockPickerQuery,
            onQueryChange = onStockPickerQueryChange,
            onSelectItem = onAddInventoryItemToChecklist,
            onDismiss = onCloseStockPicker,
        )
    }
}

@Composable
private fun WorkOrderChecklistItemRow(
    item: WorkOrderBookingItemDto,
    editable: Boolean,
    onToggleChecked: () -> Unit,
    onIncrementQty: () -> Unit,
    onDecrementQty: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        color = if (item.checked) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
        },
        shape = RoundedCornerShape(Dimens.radiusSm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.sm, vertical = Dimens.xs),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = item.checked,
                    onCheckedChange = { if (editable) onToggleChecked() },
                    enabled = editable,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (item.checked) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val unitPrice = formatIndonesianRupiah(item.safePrice) ?: "Rp 0"
                    Text(
                        text = "$unitPrice / unit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (editable) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(Dimens.iconLg),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus ${item.name}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Dimens.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    if (editable) {
                        IconButton(
                            onClick = onDecrementQty,
                            enabled = item.safeQty > 1,
                            modifier = Modifier.size(Dimens.iconLg),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Kurangi jumlah",
                                modifier = Modifier.size(Dimens.iconSm),
                            )
                        }
                    }
                    Text(
                        text = "${item.safeQty}x",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                    )
                    if (editable) {
                        IconButton(
                            onClick = onIncrementQty,
                            modifier = Modifier.size(Dimens.iconLg),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Tambah jumlah",
                                modifier = Modifier.size(Dimens.iconSm),
                            )
                        }
                    }
                }

                Text(
                    text = formatIndonesianRupiah(item.subtotal) ?: "Rp 0",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (item.checked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun WorkOrderStockPickerDialog(
    inventoryItems: List<InventoryItemDto>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelectItem: (InventoryItemDto) -> Unit,
    onDismiss: () -> Unit,
) {
    val q = query.trim().lowercase()
    val filtered = inventoryItems.filter { item ->
        q.isBlank() ||
            item.name.lowercase().contains(q) ||
            item.itemCode.lowercase().contains(q)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah dari Stok Bengkel", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Cari nama barang atau jasa...") },
                    leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "Tidak ada item stok yang cocok.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        items(items = filtered, key = { it.id }) { item ->
                            val outOfStock = !item.isService && item.stockQuantity <= 0
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(Dimens.radiusSm),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !outOfStock) { onSelectItem(item) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Dimens.sm),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val priceText = formatIndonesianRupiah(item.sellPrice.toLong()) ?: "Rp 0"
                                        val stockText = if (item.isService) "Jasa" else "Stok: ${item.stockQuantity}"
                                        Text(
                                            text = "$priceText • $stockText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (outOfStock) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                    if (!outOfStock) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Tambah ${item.name}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(Dimens.iconSm),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkOrderDatePickerDialog(
    initialIsoDate: String,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = remember(initialIsoDate) {
        runCatching {
            val date = if (initialIsoDate.isNotBlank()) {
                LocalDate.parse(initialIsoDate.take(10))
            } else {
                LocalDate.now()
            }
            date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    if (selectedMillis != null) {
                        val isoDate = Instant.ofEpochMilli(selectedMillis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toString()
                        onDateSelected(isoDate)
                    } else {
                        onDismiss()
                    }
                },
            ) {
                Text("Pilih", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@Composable
private fun WoInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(Dimens.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
