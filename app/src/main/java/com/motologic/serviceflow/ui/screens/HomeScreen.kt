package com.motologic.serviceflow.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.MovementBadgeType
import com.motologic.serviceflow.data.model.StockMovementDirection
import com.motologic.serviceflow.data.model.StockMovementDto
import com.motologic.serviceflow.data.model.StockMovementReasonOption
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.ui.inventory.InventoryUiState
import com.motologic.serviceflow.ui.inventory.InventoryViewModel
import com.motologic.serviceflow.ui.session.SessionUiState
import com.motologic.serviceflow.ui.theme.Dimens
import com.motologic.serviceflow.ui.theme.MotoLogicThemeDefaults
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stockLocale: Locale = Locale.forLanguageTag("id-ID")
private val idrFormat: NumberFormat = NumberFormat.getNumberInstance(stockLocale)
private val movementDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", stockLocale)

private fun formatRupiah(amount: Double): String = "Rp ${idrFormat.format(amount.toLong())}"

private fun formatMovementTime(isoString: String?): String {
    if (isoString.isNullOrBlank()) return "-"
    return runCatching {
        OffsetDateTime.parse(isoString)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(movementDateFormatter)
    }.getOrElse {
        isoString.take(16).replace("T", " ")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: SessionUiState.Authenticated,
    inventoryState: InventoryUiState,
    onRefreshInventory: () -> Unit,
    onLogoutClick: () -> Unit,
    onOpenMovements: () -> Unit,
    onCloseMovements: () -> Unit,
    onRefreshMovements: () -> Unit,
    onOpenRestock: (InventoryItemDto) -> Unit,
    onCloseRestock: () -> Unit,
    onDirectionChange: (StockMovementDirection) -> Unit,
    onAmountChange: (String) -> Unit,
    onReasonChange: (StockMovementReasonOption) -> Unit,
    onNoteChange: (String) -> Unit,
    onSubmitRestock: () -> Unit,
    onDismissSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canManageStock = state.role.canManageStock
    val semanticColors = MotoLogicThemeDefaults.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Dimens.md),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        // Kartu Status Bengkel & Role Aktif
        WorkshopStatusCard(
            workshopName = state.workshopName,
            workshopId = state.workshopId,
            userEmail = state.userEmail,
            role = state.role,
            isLoggingOut = state.isLoggingOut,
            onLogoutClick = onLogoutClick,
        )

        // Banner Sukses Update Stok
        if (!inventoryState.successMessage.isNullOrBlank()) {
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
                        text = inventoryState.successMessage,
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

        // Header Daftar Ringkas Stok + Tombol Mutasi (Khusus Owner & Admin)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ringkasan Inventory & Stok",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${state.inventoryItems.size} item aktif terdaftar di bengkel ini",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (canManageStock) {
                Spacer(modifier = Modifier.width(Dimens.sm))
                OutlinedButton(
                    onClick = onOpenMovements,
                    shape = RoundedCornerShape(Dimens.radiusSm),
                    contentPadding = PaddingValues(horizontal = Dimens.smMd, vertical = Dimens.sm),
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                    Spacer(modifier = Modifier.width(Dimens.xs))
                    Text(
                        text = "Mutasi",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Konten Inventory (Loading / Error / Empty / List)
        when {
            state.isInventoryLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(Dimens.smMd))
                        Text(
                            text = "Memuat data stok bengkel...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            !state.inventoryError.isNullOrBlank() -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = RoundedCornerShape(Dimens.radiusLg),
                ) {
                    Column(
                        modifier = Modifier.padding(Dimens.md),
                        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
                    ) {
                        Text(
                            text = "Gagal Memuat Stok",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = state.inventoryError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Button(
                            onClick = onRefreshInventory,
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

            state.inventoryItems.isEmpty() -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(Dimens.radiusLg),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimens.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Belum ada data stok",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(Dimens.xs))
                        Text(
                            text = "Tambahkan sparepart atau jasa melalui web/admin MotoLogic.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = Dimens.md),
                    verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) {
                    items(
                        items = state.inventoryItems,
                        key = { it.id },
                    ) { item ->
                        InventoryItemCard(
                            item = item,
                            canManageStock = canManageStock,
                            onRestockClick = { onOpenRestock(item) },
                        )
                    }
                }
            }
        }
    }

    // Modal Bottom Sheet: Restock & Penyesuaian Stok (Khusus Owner & Admin)
    val adjustTarget = inventoryState.adjustTarget
    if (canManageStock && adjustTarget != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseRestock,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RestockSheetContent(
                target = adjustTarget,
                inventoryState = inventoryState,
                onDirectionChange = onDirectionChange,
                onAmountChange = onAmountChange,
                onReasonChange = onReasonChange,
                onNoteChange = onNoteChange,
                onSubmit = onSubmitRestock,
                onClose = onCloseRestock,
            )
        }
    }

    // Modal Bottom Sheet: Riwayat Mutasi Stok (Khusus Owner & Admin)
    if (canManageStock && inventoryState.isMovementsSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseMovements,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            StockMovementsSheetContent(
                inventoryState = inventoryState,
                onRefresh = onRefreshMovements,
                onClose = onCloseMovements,
            )
        }
    }
}

@Composable
private fun WorkshopStatusCard(
    workshopName: String?,
    workshopId: String,
    userEmail: String,
    role: WorkshopRole,
    isLoggingOut: Boolean,
    onLogoutClick: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val (roleBadgeBg, roleBadgeContent) = when (role) {
        WorkshopRole.OWNER -> semanticColors.roleOwnerContainer to semanticColors.onRoleOwnerContainer
        WorkshopRole.ADMIN -> semanticColors.roleAdminContainer to semanticColors.onRoleAdminContainer
        WorkshopRole.CASHIER -> semanticColors.roleCashierContainer to semanticColors.onRoleCashierContainer
        WorkshopRole.MECHANIC -> semanticColors.roleMechanicContainer to semanticColors.onRoleMechanicContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.radiusLg),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = Dimens.elevationMd),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BENGKEL AKTIF",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = workshopName?.takeIf { it.isNotBlank() } ?: "MotoLogic Workshop",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = "ID: ${workshopId.take(8)}...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Surface(
                    color = roleBadgeBg,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = role.displayLabel,
                        color = roleBadgeContent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = Dimens.smMd, vertical = Dimens.xs),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = userEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )

                Spacer(modifier = Modifier.width(Dimens.sm))

                Button(
                    onClick = onLogoutClick,
                    enabled = !isLoggingOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    shape = RoundedCornerShape(Dimens.radiusSm),
                    contentPadding = PaddingValues(horizontal = Dimens.smMd, vertical = Dimens.sm),
                ) {
                    if (isLoggingOut) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(Dimens.iconXs),
                            strokeWidth = Dimens.strokeThin,
                        )
                    } else {
                        Text(
                            text = "Logout",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InventoryItemCard(
    item: InventoryItemDto,
    canManageStock: Boolean,
    onRestockClick: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val (stockBg, stockTextColor) = when {
        item.isService -> semanticColors.infoContainer to semanticColors.onInfoContainer
        item.stockQuantity <= 5 -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> semanticColors.successContainer to semanticColors.onSuccessContainer
    }
    val stockLabel = if (item.isService) "Jasa" else "Stok: ${item.stockQuantity}"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.radiusMd),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = Dimens.elevationSm),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.smMd),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(Dimens.xxs))
                Text(
                    text = "${item.itemCode} • ${formatRupiah(item.sellPrice)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(Dimens.xs))
                Surface(
                    color = stockBg,
                    shape = RoundedCornerShape(Dimens.radiusSm),
                ) {
                    Text(
                        text = stockLabel,
                        color = stockTextColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                    )
                }
            }

            if (canManageStock && !item.isService) {
                Spacer(modifier = Modifier.width(Dimens.sm))
                OutlinedButton(
                    onClick = onRestockClick,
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
                        text = "Restock",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun RestockSheetContent(
    target: InventoryItemDto,
    inventoryState: InventoryUiState,
    onDirectionChange: (StockMovementDirection) -> Unit,
    onAmountChange: (String) -> Unit,
    onReasonChange: (StockMovementReasonOption) -> Unit,
    onNoteChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val isNegativePreview = inventoryState.previewNextStock < 0
    val deltaText = when {
        inventoryState.previewDelta > 0 -> "+${inventoryState.previewDelta}"
        else -> inventoryState.previewDelta.toString()
    }
    val (deltaBg, deltaTextColor) = when {
        isNegativePreview -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        inventoryState.previewDelta > 0 -> semanticColors.successContainer to semanticColors.onSuccessContainer
        inventoryState.previewDelta < 0 -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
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
                    text = "Restock & Penyesuaian Stok",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "${target.itemCode} • ${target.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onClose,
                enabled = !inventoryState.isSubmittingAdjust,
            ) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Tutup")
            }
        }

        // Info Stok Saat Ini
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.smMd),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PERUBAHAN STOK",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${target.stockQuantity} → ${inventoryState.previewNextStock}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = if (isNegativePreview) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Surface(
                    color = deltaBg,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = deltaText,
                        color = deltaTextColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = Dimens.smMd, vertical = Dimens.xs),
                    )
                }
            }
        }

        // Pilihan Tipe Mutasi: Stok Masuk (+) / Penyesuaian (-)
        Text(
            text = "Tipe Mutasi",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            StockMovementDirection.entries.forEach { dir ->
                FilterChip(
                    selected = inventoryState.direction == dir,
                    onClick = { if (!inventoryState.isSubmittingAdjust) onDirectionChange(dir) },
                    label = { Text(dir.label, fontWeight = FontWeight.Bold) },
                    enabled = !inventoryState.isSubmittingAdjust,
                )
            }
        }

        // Input Jumlah (> 0)
        OutlinedTextField(
            value = inventoryState.amountInput,
            onValueChange = onAmountChange,
            label = {
                Text(
                    if (inventoryState.direction == StockMovementDirection.IN) {
                        "Jumlah Stok Masuk"
                    } else {
                        "Jumlah Pengurangan Stok"
                    }
                )
            },
            placeholder = { Text("Masukkan angka > 0") },
            singleLine = true,
            enabled = !inventoryState.isSubmittingAdjust,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = isNegativePreview,
            supportingText = if (isNegativePreview) {
                { Text("Stok akhir tidak boleh kurang dari 0.") }
            } else {
                null
            },
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Pilihan Alasan (restock / adjustment / return)
        Text(
            text = "Alasan Mutasi",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            StockMovementReasonOption.entries.forEach { reason ->
                FilterChip(
                    selected = inventoryState.selectedReason == reason,
                    onClick = { if (!inventoryState.isSubmittingAdjust) onReasonChange(reason) },
                    label = { Text(reason.label, fontWeight = FontWeight.SemiBold) },
                    enabled = !inventoryState.isSubmittingAdjust,
                )
            }
        }

        // Catatan Opsional
        OutlinedTextField(
            value = inventoryState.note,
            onValueChange = onNoteChange,
            label = { Text("Catatan (Opsional)") },
            placeholder = { Text("Contoh: Beli dari supplier / stok opname") },
            singleLine = true,
            enabled = !inventoryState.isSubmittingAdjust,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        if (!inventoryState.adjustError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = inventoryState.adjustError,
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
            enabled = !inventoryState.isSubmittingAdjust &&
                inventoryState.parsedAmount > 0 &&
                !isNegativePreview,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget),
            shape = RoundedCornerShape(Dimens.radiusMd),
        ) {
            if (inventoryState.isSubmittingAdjust) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.spinnerMd),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = Dimens.strokeThin,
                )
                Spacer(modifier = Modifier.width(Dimens.sm))
                Text("Menyimpan Perubahan...", fontWeight = FontWeight.Bold)
            } else {
                Text("Simpan Perubahan Stok", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StockMovementsSheetContent(
    inventoryState: InventoryUiState,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.85f)
            .padding(horizontal = Dimens.sheetHorizontal)
            .padding(bottom = Dimens.sheetHorizontal),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Riwayat Mutasi Stok",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Maks. ${InventoryViewModel.MOVEMENTS_LIMIT} mutasi terbaru bengkel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !inventoryState.isMovementsLoading,
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Muat ulang mutasi")
                }
                IconButton(onClick = onClose) {
                    Icon(imageVector = Icons.Filled.Close, contentDescription = "Tutup")
                }
            }
        }

        HorizontalDivider()

        Box(modifier = Modifier.weight(1f)) {
            when {
                inventoryState.isMovementsLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(Dimens.smMd))
                            Text(
                                text = "Memuat riwayat mutasi stok...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                !inventoryState.movementsError.isNullOrBlank() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(Dimens.radiusMd),
                    ) {
                        Column(
                            modifier = Modifier.padding(Dimens.md),
                            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                        ) {
                            Text(
                                text = "Gagal Memuat Mutasi",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = inventoryState.movementsError,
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

                inventoryState.movements.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Belum ada mutasi stok",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(Dimens.xs))
                            Text(
                                text = "Penjualan kasir dan restock manual akan tercatat otomatis di sini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = Dimens.smMd),
                        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                    ) {
                        items(
                            items = inventoryState.movements,
                            key = { it.id },
                        ) { movement ->
                            StockMovementCard(movement = movement)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockMovementCard(movement: StockMovementDto) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val (badgeBg, badgeTextColor) = when (movement.badgeType) {
        MovementBadgeType.IN_GREEN -> semanticColors.successContainer to semanticColors.onSuccessContainer
        MovementBadgeType.OUT_RED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        MovementBadgeType.ADJUST_AMBER -> semanticColors.warningContainer to semanticColors.onWarningContainer
    }
    val deltaColor = when {
        movement.qtyChange > 0 -> semanticColors.success
        movement.qtyChange < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = movement.itemName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${movement.itemCode} • ${formatMovementTime(movement.createdAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Text(
                    text = movement.formattedDelta,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = deltaColor,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(Dimens.radiusXs),
                    ) {
                        Text(
                            text = movement.reasonLabel,
                            color = badgeTextColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                        )
                    }

                    val note = movement.parsedNote
                    if (!note.isNullOrBlank()) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!movement.transactionId.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(Dimens.sm))
                    Text(
                        text = "Struk #${movement.transactionId.take(8).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
