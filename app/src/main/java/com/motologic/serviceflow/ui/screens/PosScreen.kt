package com.motologic.serviceflow.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.motologic.serviceflow.data.model.CartItem
import com.motologic.serviceflow.data.model.CatalogFilter
import com.motologic.serviceflow.data.model.CheckoutReceipt
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.PaymentMethod
import com.motologic.serviceflow.ui.pos.PosUiState
import com.motologic.serviceflow.ui.session.SessionUiState
import com.motologic.serviceflow.ui.theme.Dimens
import com.motologic.serviceflow.ui.theme.MotoLogicThemeDefaults
import java.text.NumberFormat
import java.util.Locale

private val posIdrFormat: NumberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))

private fun formatPosRupiah(amount: Double): String = "Rp ${posIdrFormat.format(amount.toLong())}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    sessionState: SessionUiState.Authenticated,
    posState: PosUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (CatalogFilter) -> Unit,
    onAddToCart: (InventoryItemDto) -> Unit,
    onIncrementQty: (String) -> Unit,
    onDecrementQty: (String) -> Unit,
    onRemoveFromCart: (String) -> Unit,
    onNopolChange: (String) -> Unit,
    onToggleTanpaPlat: (Boolean) -> Unit,
    onWhatsappChange: (String) -> Unit,
    onPaymentMethodChange: (PaymentMethod) -> Unit,
    onClearLinkedWorkOrder: () -> Unit,
    onCheckoutClick: () -> Unit,
    onClearError: () -> Unit,
    onDismissReceipt: () -> Unit,
    onViewHistoryFromReceipt: () -> Unit,
    onRefreshInventory: () -> Unit,
    onNavigateToStock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = MotoLogicThemeDefaults.colors

    // RBAC: Mekanik hanya melihat pesan akses terbatas (read-only)
    if (!sessionState.role.canUsePos) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Dimens.lg),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.radiusXl),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = Dimens.elevationMd),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Dimens.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
                ) {
                    Surface(
                        color = semanticColors.warningContainer,
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Akses kasir terbatas",
                            tint = semanticColors.warning,
                            modifier = Modifier
                                .padding(Dimens.md)
                                .size(Dimens.iconLg),
                        )
                    }
                    Text(
                        text = "Akses Kasir Terbatas",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Role Anda saat ini adalah ${sessionState.role.displayLabel} (mode baca saja). Fitur POS Kasir & Checkout hanya dapat digunakan oleh Kasir, Admin, atau Owner bengkel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(Dimens.xs))
                    Button(
                        onClick = onNavigateToStock,
                        modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
                        shape = RoundedCornerShape(Dimens.radiusMd),
                    ) {
                        Text("Kembali ke Daftar Stok", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    var isCartSheetOpen by rememberSaveable { mutableStateOf(false) }

    // Tutup sheet otomatis saat struk berhasil muncul
    if (posState.completedReceipt != null && isCartSheetOpen) {
        isCartSheetOpen = false
    }

    val cartQtyMap = posState.cartQtyMap
    val filteredCatalog = posState.filteredCatalog

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.md, vertical = Dimens.smMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        // Banner Tautan Work Order (jika kasir masuk dari "Bayar di Kasir")
        if (!posState.linkedWorkOrderId.isNullOrBlank()) {
            LinkedWorkOrderBanner(
                nopol = posState.linkedWorkOrderNopol ?: posState.nopol.ifBlank { "TANPA PLAT" },
                infoMessage = posState.workOrderLoadInfo,
                enabled = !posState.isCheckingOut,
                onClear = onClearLinkedWorkOrder,
            )
        }

        // Search Bar
        OutlinedTextField(
            value = posState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Cari sparepart atau jasa...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Cari katalog",
                )
            },
            trailingIcon = {
                if (posState.searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Bersihkan pencarian")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Filter Chips: Semua / Sparepart / Jasa
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            CatalogFilter.entries.forEach { filter ->
                FilterChip(
                    selected = posState.selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label, fontWeight = FontWeight.SemiBold) },
                )
            }
        }

        // Banner Error Lokal (validasi stok / checkout gagal)
        if (!posState.errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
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
                        text = posState.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = Dimens.xs),
                    )
                    IconButton(onClick = onClearError) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Tutup pesan error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                    }
                }
            }
        }

        // Daftar Katalog Item
        Box(modifier = Modifier.weight(1f)) {
            when {
                sessionState.isInventoryLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(Dimens.smMd))
                            Text(
                                text = "Memuat katalog kasir...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                !sessionState.inventoryError.isNullOrBlank() -> {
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
                                text = "Gagal Memuat Katalog",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = sessionState.inventoryError,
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
                                Text("Muat Ulang")
                            }
                        }
                    }
                }

                filteredCatalog.isEmpty() -> {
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
                        ) {
                            Text(
                                text = "Item tidak ditemukan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(Dimens.xs))
                            Text(
                                text = "Coba ubah kata kunci pencarian atau pilih filter lain.",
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
                            items = filteredCatalog,
                            key = { it.id },
                        ) { item ->
                            val inCartQty = cartQtyMap[item.id] ?: 0
                            CatalogItemRow(
                                item = item,
                                inCartQty = inCartQty,
                                onAddClick = { onAddToCart(item) },
                            )
                        }
                    }
                }
            }
        }

        // Sticky Bottom Checkout Summary Bar
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Dimens.radiusLg),
            colors = CardDefaults.cardColors(containerColor = semanticColors.bannerContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = Dimens.elevationLg),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.md, vertical = Dimens.smMd),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${posState.totalItemsCount} Item di Keranjang",
                        style = MaterialTheme.typography.labelMedium,
                        color = semanticColors.onBannerMuted,
                    )
                    Text(
                        text = formatPosRupiah(posState.totalAmount),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = semanticColors.onBanner,
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Button(
                    onClick = { isCartSheetOpen = true },
                    enabled = posState.cart.isNotEmpty(),
                    shape = RoundedCornerShape(Dimens.radiusMd),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = semanticColors.bannerDisabledContainer,
                        disabledContentColor = semanticColors.bannerDisabledContent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingCart,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.iconSm),
                    )
                    Spacer(modifier = Modifier.width(Dimens.xs))
                    Text(
                        text = "Bayar",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    // Bottom Sheet Keranjang & Checkout
    if (isCartSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                if (!posState.isCheckingOut) {
                    isCartSheetOpen = false
                }
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            CheckoutCartSheetContent(
                posState = posState,
                onIncrementQty = onIncrementQty,
                onDecrementQty = onDecrementQty,
                onRemoveFromCart = onRemoveFromCart,
                onNopolChange = onNopolChange,
                onToggleTanpaPlat = onToggleTanpaPlat,
                onWhatsappChange = onWhatsappChange,
                onPaymentMethodChange = onPaymentMethodChange,
                onClearLinkedWorkOrder = onClearLinkedWorkOrder,
                onCheckoutClick = onCheckoutClick,
                onClose = {
                    if (!posState.isCheckingOut) {
                        isCartSheetOpen = false
                    }
                },
            )
        }
    }

    // Dialog Struk Ringkas Setelah Checkout Sukses
    val receipt = posState.completedReceipt
    if (receipt != null) {
        CheckoutReceiptDialog(
            receipt = receipt,
            onDismiss = onDismissReceipt,
            onViewHistory = onViewHistoryFromReceipt,
        )
    }
}

@Composable
private fun CatalogItemRow(
    item: InventoryItemDto,
    inCartQty: Int,
    onAddClick: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val isOutOfStock = !item.isService && item.stockQuantity <= 0
    val isStockMaxed = !item.isService && inCartQty >= item.stockQuantity
    val canAdd = item.isService || (!isOutOfStock && !isStockMaxed)

    val (badgeBg, badgeText) = when {
        item.isService -> semanticColors.infoContainer to semanticColors.onInfoContainer
        item.stockQuantity <= 5 -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> semanticColors.successContainer to semanticColors.onSuccessContainer
    }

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
                    text = "${item.itemCode} • ${formatPosRupiah(item.sellPrice)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(Dimens.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(Dimens.radiusXs),
                    ) {
                        Text(
                            text = if (item.isService) "Jasa" else if (isOutOfStock) "Habis" else "Stok: ${item.stockQuantity}",
                            color = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                        )
                    }
                    if (inCartQty > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(Dimens.radiusXs),
                        ) {
                            Text(
                                text = "Di keranjang: $inCartQty",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(Dimens.sm))

            Button(
                onClick = onAddClick,
                enabled = canAdd,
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
                    text = if (isOutOfStock) "Habis" else if (isStockMaxed) "Maks" else "Tambah",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun CheckoutCartSheetContent(
    posState: PosUiState,
    onIncrementQty: (String) -> Unit,
    onDecrementQty: (String) -> Unit,
    onRemoveFromCart: (String) -> Unit,
    onNopolChange: (String) -> Unit,
    onToggleTanpaPlat: (Boolean) -> Unit,
    onWhatsappChange: (String) -> Unit,
    onPaymentMethodChange: (PaymentMethod) -> Unit,
    onClearLinkedWorkOrder: () -> Unit,
    onCheckoutClick: () -> Unit,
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
                text = "Keranjang & Pembayaran",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                enabled = !posState.isCheckingOut,
            ) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Tutup")
            }
        }

        if (posState.cart.isEmpty()) {
            Text(
                text = "Keranjang belanja kosong.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                posState.cart.forEach { cartItem ->
                    CartItemRow(
                        cartItem = cartItem,
                        enabled = !posState.isCheckingOut,
                        onIncrement = { onIncrementQty(cartItem.item.id) },
                        onDecrement = { onDecrementQty(cartItem.item.id) },
                        onRemove = { onRemoveFromCart(cartItem.item.id) },
                    )
                }
            }
        }

        HorizontalDivider()

        // Info Tautan Work Order di atas form checkout
        if (!posState.linkedWorkOrderId.isNullOrBlank()) {
            LinkedWorkOrderBanner(
                nopol = posState.linkedWorkOrderNopol ?: posState.nopol.ifBlank { "TANPA PLAT" },
                infoMessage = posState.workOrderLoadInfo,
                enabled = !posState.isCheckingOut,
                onClear = onClearLinkedWorkOrder,
            )
        }

        // Identitas Kendaraan & Pelanggan (Opsional)
        Text(
            text = "Data Kendaraan & Pelanggan (Opsional)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        OutlinedTextField(
            value = posState.nopol,
            onValueChange = onNopolChange,
            label = { Text("Nomor Polisi / Plat Kendaraan") },
            placeholder = { Text("Contoh: AB 1234 CD (kosong = TANPA PLAT)") },
            singleLine = true,
            enabled = !posState.isCheckingOut && !posState.isTanpaPlat,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Checkbox(
                checked = posState.isTanpaPlat,
                onCheckedChange = onToggleTanpaPlat,
                enabled = !posState.isCheckingOut,
            )
            Text(
                text = "Tanpa Plat / Pembelian Sparepart Saja",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        OutlinedTextField(
            value = posState.whatsapp,
            onValueChange = onWhatsappChange,
            label = { Text("No. WhatsApp Pelanggan (Opsional)") },
            placeholder = { Text("0812xxxxxxxx") },
            singleLine = true,
            enabled = !posState.isCheckingOut,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Pilihan Metode Pembayaran
        Text(
            text = "Metode Pembayaran",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            PaymentMethod.entries.forEach { method ->
                FilterChip(
                    selected = posState.paymentMethod == method,
                    onClick = { if (!posState.isCheckingOut) onPaymentMethodChange(method) },
                    label = { Text(method.label, fontWeight = FontWeight.Bold) },
                    enabled = !posState.isCheckingOut,
                )
            }
        }

        if (!posState.errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(Dimens.radiusMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = posState.errorMessage,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(Dimens.smMd),
                )
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Total Pembayaran",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = formatPosRupiah(posState.totalAmount),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Button(
            onClick = onCheckoutClick,
            enabled = !posState.isCheckingOut && posState.cart.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget),
            shape = RoundedCornerShape(Dimens.radiusMd),
        ) {
            if (posState.isCheckingOut) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.spinnerMd),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = Dimens.strokeThin,
                )
                Spacer(modifier = Modifier.width(Dimens.sm))
                Text("Memproses Transaksi...", fontWeight = FontWeight.Bold)
            } else {
                Text(
                    text = "Bayar / Checkout (${posState.paymentMethod.label})",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun CartItemRow(
    cartItem: CartItem,
    enabled: Boolean,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onRemove: () -> Unit,
) {
    val canIncrement = enabled && (cartItem.item.isService || cartItem.quantity < cartItem.item.stockQuantity)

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cartItem.item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${cartItem.item.itemCode} • ${formatPosRupiah(cartItem.item.sellPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Hapus ${cartItem.item.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(Dimens.iconMd),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedIconButton(
                        onClick = onDecrement,
                        enabled = enabled && cartItem.quantity > 1,
                        shape = RoundedCornerShape(Dimens.radiusSm),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = "Kurangi jumlah ${cartItem.item.name}",
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                    }
                    Text(
                        text = cartItem.quantity.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .widthIn(min = Dimens.xl)
                            .padding(horizontal = Dimens.xs),
                    )
                    OutlinedIconButton(
                        onClick = onIncrement,
                        enabled = canIncrement,
                        shape = RoundedCornerShape(Dimens.radiusSm),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Tambah jumlah ${cartItem.item.name}",
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Text(
                    text = formatPosRupiah(cartItem.subtotal),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

@Composable
private fun CheckoutReceiptDialog(
    receipt: CheckoutReceipt,
    onDismiss: () -> Unit,
    onViewHistory: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Transaksi berhasil",
                tint = semanticColors.success,
                modifier = Modifier.size(Dimens.iconXl),
            )
        },
        title = {
            Text(
                text = "Transaksi Berhasil!",
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                ReceiptRow(label = "No. Transaksi", value = "#${receipt.transactionId.take(8).uppercase()}")
                ReceiptRow(label = "Kendaraan", value = receipt.nopol)
                if (!receipt.whatsapp.isNullOrBlank()) {
                    ReceiptRow(label = "WhatsApp", value = receipt.whatsapp)
                }
                ReceiptRow(label = "Metode Bayar", value = receipt.paymentMethodLabel)

                HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.xs))

                Text(
                    text = "Rincian Item",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                receipt.items.forEach { lineItem ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${lineItem.quantity}x ${lineItem.name}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(Dimens.sm))
                        Text(
                            text = formatPosRupiah(lineItem.subtotal),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = Dimens.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TOTAL",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = formatPosRupiah(receipt.totalAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (!receipt.linkWarning.isNullOrBlank()) {
                    Surface(
                        color = semanticColors.warningContainer,
                        shape = RoundedCornerShape(Dimens.radiusSm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = receipt.linkWarning,
                            color = semanticColors.onWarningContainer,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(Dimens.smMd),
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onViewHistory,
                shape = RoundedCornerShape(Dimens.radiusSm),
            ) {
                Text("Lihat Riwayat", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(Dimens.radiusSm),
            ) {
                Text("Selesai", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun LinkedWorkOrderBanner(
    nopol: String,
    infoMessage: String? = null,
    enabled: Boolean,
    onClear: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = Dimens.xs),
                verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
            ) {
                Text(
                    text = "Terhubung dengan WO: $nopol",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                )
                if (!infoMessage.isNullOrBlank()) {
                    Text(
                        text = infoMessage,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            IconButton(
                onClick = onClear,
                enabled = enabled,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Lepas tautan Work Order",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(Dimens.iconSm),
                )
            }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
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
        )
    }
}
