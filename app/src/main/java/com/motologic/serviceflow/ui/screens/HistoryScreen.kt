package com.motologic.serviceflow.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.motologic.serviceflow.data.model.TransactionHistoryDto
import com.motologic.serviceflow.ui.history.HistoryUiState
import com.motologic.serviceflow.ui.history.HistoryViewModel
import com.motologic.serviceflow.ui.theme.Dimens
import com.motologic.serviceflow.ui.theme.MotoLogicThemeDefaults
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val historyLocale: Locale = Locale.forLanguageTag("id-ID")
private val historyIdrFormat: NumberFormat = NumberFormat.getNumberInstance(historyLocale)
private val historyDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", historyLocale)

private fun formatHistoryRupiah(amount: Double): String =
    "Rp ${historyIdrFormat.format(amount.toLong())}"

private fun formatHistoryDateTime(isoString: String?): String {
    if (isoString.isNullOrBlank()) return "-"
    return runCatching {
        OffsetDateTime.parse(isoString)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(historyDateFormatter)
    }.getOrElse {
        isoString.take(16).replace("T", " ")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    historyState: HistoryUiState,
    canViewRevenue: Boolean,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectTransaction: (TransactionHistoryDto) -> Unit,
    onDismissDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = MotoLogicThemeDefaults.colors
    val filteredTransactions = historyState.filteredTransactions
    val totalRecordedAmount = historyState.totalRecordedAmount

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.md, vertical = Dimens.smMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.smMd),
    ) {
        // Kartu Ringkasan Cepat (RBAC: Total Omzet hanya untuk Owner & Admin)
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
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TRANSAKSI TERCATAT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semanticColors.onBannerMuted,
                        )
                        Spacer(modifier = Modifier.height(Dimens.xxs))
                        Text(
                            text = "${filteredTransactions.size} Transaksi",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = semanticColors.onBanner,
                        )
                    }

                    if (canViewRevenue) {
                        Spacer(modifier = Modifier.width(Dimens.sm))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "TOTAL OMZET DAFTAR",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = semanticColors.onBannerMuted,
                            )
                            Spacer(modifier = Modifier.height(Dimens.xxs))
                            Text(
                                text = formatHistoryRupiah(totalRecordedAmount),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = semanticColors.bannerAccentInfo,
                            )
                        }
                    }
                }

                Text(
                    text = "Menampilkan maks. ${HistoryViewModel.HISTORY_LIMIT} transaksi selesai terbaru",
                    style = MaterialTheme.typography.labelSmall,
                    color = semanticColors.onBannerMuted,
                )
            }
        }

        // Search Bar
        OutlinedTextField(
            value = historyState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Cari kode struk, nopol, WA, atau metode bayar...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Cari riwayat",
                )
            },
            trailingIcon = {
                if (historyState.searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Bersihkan pencarian")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(Dimens.radiusMd),
            modifier = Modifier.fillMaxWidth(),
        )

        // Daftar Transaksi dengan Pull-to-Refresh
        PullToRefreshBox(
            isRefreshing = historyState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                historyState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(Dimens.smMd))
                            Text(
                                text = "Memuat riwayat transaksi...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                !historyState.errorMessage.isNullOrBlank() -> {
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
                                text = "Gagal Memuat Riwayat",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = historyState.errorMessage,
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

                filteredTransactions.isEmpty() -> {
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
                                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(Dimens.smMd)
                                        .size(Dimens.lg),
                                )
                            }
                            Text(
                                text = if (historyState.searchQuery.isBlank()) {
                                    "Belum ada riwayat transaksi"
                                } else {
                                    "Transaksi tidak ditemukan"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (historyState.searchQuery.isBlank()) {
                                    "Transaksi yang selesai di Kasir akan muncul otomatis di sini."
                                } else {
                                    "Coba gunakan kata kunci pencarian yang lain."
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
                            items = filteredTransactions,
                            key = { it.id },
                        ) { tx ->
                            TransactionHistoryCard(
                                tx = tx,
                                onClick = { onSelectTransaction(tx) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Bottom Sheet Detail Struk
    val selectedTx = historyState.selectedTransaction
    if (selectedTx != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissDetail,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            TransactionDetailSheetContent(
                tx = selectedTx,
                onClose = onDismissDetail,
            )
        }
    }
}

@Composable
private fun TransactionHistoryCard(
    tx: TransactionHistoryDto,
    onClick: () -> Unit,
) {
    val semanticColors = MotoLogicThemeDefaults.colors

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
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tx.shortCode,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Surface(
                        color = semanticColors.successContainer,
                        shape = RoundedCornerShape(Dimens.radiusXs),
                    ) {
                        Text(
                            text = if (tx.status == "completed") "Selesai" else (tx.status ?: "Selesai"),
                            color = semanticColors.onSuccessContainer,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xxs),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Text(
                    text = formatHistoryDateTime(tx.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(Dimens.radiusXs),
                    ) {
                        Text(
                            text = tx.displayNopol,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                        )
                    }

                    val paymentLabel = tx.displayPaymentMethod
                    if (!paymentLabel.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(Dimens.radiusXs),
                        ) {
                            Text(
                                text = paymentLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                            )
                        }
                    }

                    Text(
                        text = "${tx.items.size} item",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.sm))

                Text(
                    text = formatHistoryRupiah(tx.totalAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun TransactionDetailSheetContent(
    tx: TransactionHistoryDto,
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Detail Struk",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Kode: ${tx.shortCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) {
                Icon(imageVector = Icons.Filled.Close, contentDescription = "Tutup detail")
            }
        }

        // Info Ringkas Transaksi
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
                DetailInfoRow(label = "Waktu", value = formatHistoryDateTime(tx.createdAt))
                DetailInfoRow(label = "Kendaraan", value = tx.displayNopol)
                if (!tx.displayWhatsapp.isNullOrBlank()) {
                    DetailInfoRow(label = "Kontak (WA)", value = tx.displayWhatsapp!!)
                }
                val paymentLabel = tx.displayPaymentMethod
                if (!paymentLabel.isNullOrBlank()) {
                    DetailInfoRow(label = "Metode Bayar", value = paymentLabel)
                }
                DetailInfoRow(
                    label = "Status",
                    value = if (tx.status == "completed") "Selesai" else (tx.status ?: "-"),
                )
            }
        }

        Text(
            text = "Rincian Jasa & Sparepart",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )

        if (tx.items.isEmpty()) {
            Text(
                text = "Tidak ada rincian item tercatat pada transaksi ini.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                tx.items.forEach { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(Dimens.radiusMd),
                        tonalElevation = Dimens.elevationSm,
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
                                    text = item.snapshotName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${item.quantity} x ${formatHistoryRupiah(item.snapshotPrice)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(Dimens.sm))
                            Text(
                                text = formatHistoryRupiah(item.subtotal),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "TOTAL BAYAR",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = formatHistoryRupiah(tx.totalAmount),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Button(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget),
            shape = RoundedCornerShape(Dimens.radiusMd),
        ) {
            Text("Tutup", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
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
