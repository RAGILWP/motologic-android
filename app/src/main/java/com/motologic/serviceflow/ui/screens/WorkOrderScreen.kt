package com.motologic.serviceflow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderFilter
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.ui.session.SessionUiState
import com.motologic.serviceflow.ui.theme.Dimens
import com.motologic.serviceflow.ui.theme.MotoLogicThemeDefaults
import com.motologic.serviceflow.ui.workorder.WorkOrderUiState
import java.time.OffsetDateTime
import java.time.ZoneId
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
            placeholder = { Text("Cari nopol, keluhan, pelanggan, atau mekanik...") },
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
                mechanics = workOrderState.mechanics,
                mechanicNameMap = mechanicNameMap,
                role = sessionState.role,
                currentUserId = sessionState.userId,
                onStatusChange = onEditStatusChange,
                onMechanicChange = onEditMechanicChange,
                onNotesChange = onEditNotesChange,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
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
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                        )
                    }

                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(Dimens.radiusXs),
                    ) {
                        Text(
                            text = status.label,
                            color = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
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
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Text(
                    text = formatWorkOrderTime(wo.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = wo.complaint,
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
                            text = "Lanjut ke Kasir",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateWorkOrderSheetContent(
    workOrderState: WorkOrderUiState,
    mechanics: List<WorkshopMechanicDto>,
    onNopolChange: (String) -> Unit,
    onCustomerChange: (String) -> Unit,
    onWhatsappChange: (String) -> Unit,
    onComplaintChange: (String) -> Unit,
    onMechanicChange: (String?) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
) {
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
}

@Composable
private fun UpdateWorkOrderSheetContent(
    wo: WorkOrderDto,
    workOrderState: WorkOrderUiState,
    mechanics: List<WorkshopMechanicDto>,
    mechanicNameMap: Map<String, String>,
    role: WorkshopRole,
    currentUserId: String,
    onStatusChange: (WorkOrderStatus) -> Unit,
    onMechanicChange: (String?) -> Unit,
    onNotesChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onProceedToPos: () -> Unit,
    onClose: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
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
                WoInfoRow(label = "Kendaraan", value = wo.displayNopol)
                if (!wo.displayCustomerName.isNullOrBlank()) {
                    WoInfoRow(label = "Pelanggan", value = wo.displayCustomerName!!)
                }
                if (!wo.displayWhatsapp.isNullOrBlank()) {
                    WoInfoRow(label = "WhatsApp", value = wo.displayWhatsapp!!)
                }
                WoInfoRow(
                    label = "Mekanik",
                    value = wo.mechanicId?.let { mechanicNameMap[it] ?: "Mekanik" } ?: "Belum ditugaskan",
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.xs))
                Text(
                    text = "Keluhan / Pekerjaan",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = wo.complaint,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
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
                    text = "Lanjut ke Kasir",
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
