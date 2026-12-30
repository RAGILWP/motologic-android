package com.motologic.serviceflow.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.motologic.serviceflow.ui.history.HistoryViewModel
import com.motologic.serviceflow.ui.inventory.InventoryViewModel
import com.motologic.serviceflow.ui.pos.PosViewModel
import com.motologic.serviceflow.ui.session.SessionUiState
import com.motologic.serviceflow.ui.theme.MotoLogicThemeDefaults
import com.motologic.serviceflow.ui.workorder.WorkOrderViewModel

private enum class AuthenticatedTab(val label: String) {
    STOCK("Stok"),
    POS("Kasir"),
    HISTORY("Riwayat"),
    SERVICE("Servis"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffoldScreen(
    sessionState: SessionUiState.Authenticated,
    inventoryViewModel: InventoryViewModel,
    posViewModel: PosViewModel,
    historyViewModel: HistoryViewModel,
    workOrderViewModel: WorkOrderViewModel,
    onRefreshInventory: () -> Unit,
    onInventoryItemDeletedLocally: (String) -> Unit = {},
    onLogoutClick: () -> Unit,
) {
    // Key selectedTab berdasarkan userId & workshopId agar ganti akun selalu mulai bersih di tab Stok
    var selectedTab by rememberSaveable(sessionState.userId, sessionState.workshopId) {
        mutableStateOf(AuthenticatedTab.STOCK)
    }
    val inventoryState by inventoryViewModel.uiState.collectAsStateWithLifecycle()
    val posState by posViewModel.uiState.collectAsStateWithLifecycle()
    val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
    val workOrderState by workOrderViewModel.uiState.collectAsStateWithLifecycle()

    // Sinkronkan stok & harga keranjang dengan daftar inventory terbaru dari server
    LaunchedEffect(sessionState.inventoryItems, sessionState.workshopId) {
        posViewModel.syncWithInventory(
            latestItems = sessionState.inventoryItems,
            workshopId = sessionState.workshopId,
        )
    }

    // Muat antrean servis & baseline riwayat saat bengkel aktif agar badge Bottom Navigation langsung akurat
    LaunchedEffect(sessionState.workshopId) {
        workOrderViewModel.loadWorkOrders(workshopId = sessionState.workshopId)
        historyViewModel.loadHistory(workshopId = sessionState.workshopId, markAsViewed = false)
    }

    // Muat data tab secara lazy saat tab Riwayat atau Servis dibuka + reset badge Riwayat saat dibuka
    LaunchedEffect(selectedTab, sessionState.workshopId) {
        when (selectedTab) {
            AuthenticatedTab.HISTORY -> {
                historyViewModel.markHistoryViewed()
                historyViewModel.loadHistory(
                    workshopId = sessionState.workshopId,
                    markAsViewed = true,
                )
            }
            AuthenticatedTab.SERVICE -> workOrderViewModel.loadWorkOrders(workshopId = sessionState.workshopId)
            else -> Unit
        }
    }

    val lowStockBadgeCount = sessionState.inventoryItems.count { !it.isService && it.stockQuantity <= 3 }
    val pendingWorkOrderBadgeCount = workOrderState.pendingBadgeCount
    val historyUnreadBadgeCount = if (selectedTab == AuthenticatedTab.HISTORY) 0 else historyState.unreadBadgeCount

    val isTopBarRefreshLoading = when (selectedTab) {
        AuthenticatedTab.HISTORY -> historyState.isLoading || historyState.isRefreshing
        AuthenticatedTab.SERVICE -> workOrderState.isLoading || workOrderState.isRefreshing
        else -> sessionState.isInventoryLoading
    }

    val semanticColors = MotoLogicThemeDefaults.colors

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            AuthenticatedTab.STOCK -> "MotoLogic • Stok"
                            AuthenticatedTab.POS -> "MotoLogic • POS Kasir"
                            AuthenticatedTab.HISTORY -> "MotoLogic • Riwayat"
                            AuthenticatedTab.SERVICE -> "MotoLogic • Antrean Servis"
                        },
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = semanticColors.bannerContainer,
                    titleContentColor = semanticColors.onBanner,
                    actionIconContentColor = semanticColors.onBanner,
                ),
                actions = {
                    IconButton(
                        onClick = {
                            when (selectedTab) {
                                AuthenticatedTab.HISTORY -> historyViewModel.loadHistory(
                                    workshopId = sessionState.workshopId,
                                    forceRefresh = true,
                                )
                                AuthenticatedTab.SERVICE -> workOrderViewModel.loadWorkOrders(
                                    workshopId = sessionState.workshopId,
                                    forceRefresh = true,
                                )
                                else -> onRefreshInventory()
                            }
                        },
                        enabled = !isTopBarRefreshLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Muat ulang data",
                        )
                    }
                    IconButton(
                        onClick = onLogoutClick,
                        enabled = !sessionState.isLoggingOut,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Keluar",
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                NavigationBarItem(
                    selected = selectedTab == AuthenticatedTab.STOCK,
                    onClick = { selectedTab = AuthenticatedTab.STOCK },
                    icon = {
                        if (lowStockBadgeCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge {
                                        Text(if (lowStockBadgeCount > 99) "99+" else lowStockBadgeCount.toString())
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inventory2,
                                    contentDescription = AuthenticatedTab.STOCK.label,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = AuthenticatedTab.STOCK.label,
                            )
                        }
                    },
                    label = {
                        Text(
                            text = AuthenticatedTab.STOCK.label,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                )
                NavigationBarItem(
                    selected = selectedTab == AuthenticatedTab.POS,
                    onClick = { selectedTab = AuthenticatedTab.POS },
                    icon = {
                        if (sessionState.role.canUsePos && posState.totalItemsCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge {
                                        Text(posState.totalItemsCount.toString())
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PointOfSale,
                                    contentDescription = AuthenticatedTab.POS.label,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PointOfSale,
                                contentDescription = AuthenticatedTab.POS.label,
                            )
                        }
                    },
                    label = {
                        Text(
                            text = AuthenticatedTab.POS.label,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                )
                NavigationBarItem(
                    selected = selectedTab == AuthenticatedTab.HISTORY,
                    onClick = {
                        selectedTab = AuthenticatedTab.HISTORY
                        historyViewModel.markHistoryViewed()
                    },
                    icon = {
                        if (historyUnreadBadgeCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge {
                                        Text(if (historyUnreadBadgeCount > 99) "99+" else historyUnreadBadgeCount.toString())
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = AuthenticatedTab.HISTORY.label,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = AuthenticatedTab.HISTORY.label,
                            )
                        }
                    },
                    label = {
                        Text(
                            text = AuthenticatedTab.HISTORY.label,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                )
                NavigationBarItem(
                    selected = selectedTab == AuthenticatedTab.SERVICE,
                    onClick = { selectedTab = AuthenticatedTab.SERVICE },
                    icon = {
                        if (pendingWorkOrderBadgeCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge {
                                        Text(if (pendingWorkOrderBadgeCount > 99) "99+" else pendingWorkOrderBadgeCount.toString())
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Build,
                                    contentDescription = AuthenticatedTab.SERVICE.label,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = AuthenticatedTab.SERVICE.label,
                            )
                        }
                    },
                    label = {
                        Text(
                            text = AuthenticatedTab.SERVICE.label,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            AuthenticatedTab.STOCK -> {
                HomeScreen(
                    state = sessionState,
                    inventoryState = inventoryState,
                    onRefreshInventory = onRefreshInventory,
                    onLogoutClick = onLogoutClick,
                    onSearchChange = inventoryViewModel::updateSearchQuery,
                    onFilterChange = inventoryViewModel::updateFilter,
                    onOpenCreateItem = {
                        inventoryViewModel.openCreateItemSheet(role = sessionState.role)
                    },
                    onOpenEditItem = { item ->
                        inventoryViewModel.openEditItemSheet(
                            role = sessionState.role,
                            item = item,
                        )
                    },
                    onCloseItemForm = inventoryViewModel::closeItemFormSheet,
                    onFormItemCodeChange = inventoryViewModel::updateFormItemCode,
                    onFormNameChange = inventoryViewModel::updateFormName,
                    onFormSellPriceChange = inventoryViewModel::updateFormSellPrice,
                    onFormInitialStockChange = inventoryViewModel::updateFormInitialStock,
                    onFormIsServiceChange = inventoryViewModel::updateFormIsService,
                    onToggleFormCompatibleVehicleType = inventoryViewModel::toggleFormCompatibleVehicleType,
                    onFormCompatibleModelsChange = inventoryViewModel::updateFormCompatibleModels,
                    onFormDescriptionChange = inventoryViewModel::updateFormDescription,
                    onSubmitItemForm = {
                        inventoryViewModel.submitItemForm(
                            role = sessionState.role,
                            workshopId = sessionState.workshopId,
                            onSuccessRefreshInventory = onRefreshInventory,
                        )
                    },
                    onOpenDeleteItem = { item ->
                        inventoryViewModel.openDeleteConfirm(
                            role = sessionState.role,
                            item = item,
                        )
                    },
                    onCloseDeleteItem = inventoryViewModel::closeDeleteConfirm,
                    onConfirmDeleteItem = {
                        inventoryViewModel.deleteItem(
                            role = sessionState.role,
                            workshopId = sessionState.workshopId,
                            onItemDeleted = onInventoryItemDeletedLocally,
                            onSuccessRefreshInventory = onRefreshInventory,
                        )
                    },
                    onOpenMovements = {
                        inventoryViewModel.openMovementsSheet(
                            role = sessionState.role,
                            workshopId = sessionState.workshopId,
                        )
                    },
                    onCloseMovements = inventoryViewModel::closeMovementsSheet,
                    onRefreshMovements = {
                        inventoryViewModel.loadMovements(
                            workshopId = sessionState.workshopId,
                            forceRefresh = true,
                        )
                    },
                    onOpenRestock = { item ->
                        inventoryViewModel.openAdjustModal(
                            role = sessionState.role,
                            item = item,
                        )
                    },
                    onCloseRestock = inventoryViewModel::closeAdjustModal,
                    onDirectionChange = inventoryViewModel::updateDirection,
                    onAmountChange = inventoryViewModel::updateAmountInput,
                    onReasonChange = inventoryViewModel::updateReason,
                    onNoteChange = inventoryViewModel::updateNote,
                    onSubmitRestock = {
                        inventoryViewModel.submitStockAdjustment(
                            role = sessionState.role,
                            workshopId = sessionState.workshopId,
                            onSuccessRefreshInventory = onRefreshInventory,
                        )
                    },
                    onDismissSuccess = inventoryViewModel::clearSuccessMessage,
                    modifier = Modifier.padding(innerPadding),
                )
            }

            AuthenticatedTab.POS -> {
                PosScreen(
                    sessionState = sessionState,
                    posState = posState,
                    onSearchChange = posViewModel::updateSearchQuery,
                    onFilterChange = posViewModel::updateFilter,
                    onAddToCart = posViewModel::addToCart,
                    onIncrementQty = posViewModel::incrementQty,
                    onDecrementQty = posViewModel::decrementQty,
                    onRemoveFromCart = posViewModel::removeFromCart,
                    onNopolChange = posViewModel::updateNopol,
                    onToggleTanpaPlat = posViewModel::toggleTanpaPlat,
                    onWhatsappChange = posViewModel::updateWhatsapp,
                    onPaymentMethodChange = posViewModel::updatePaymentMethod,
                    onClearLinkedWorkOrder = posViewModel::clearLinkedWorkOrder,
                    onCheckoutClick = {
                        posViewModel.checkout(
                            role = sessionState.role,
                            workshopId = sessionState.workshopId,
                            onRefreshInventory = onRefreshInventory,
                            onSuccessRefreshAll = {
                                onRefreshInventory()
                                if (selectedTab != AuthenticatedTab.HISTORY) {
                                    historyViewModel.notifyNewCompletedTransaction()
                                }
                                historyViewModel.loadHistory(
                                    workshopId = sessionState.workshopId,
                                    forceRefresh = true,
                                    markAsViewed = selectedTab == AuthenticatedTab.HISTORY,
                                )
                            },
                            onWorkOrderLinked = {
                                workOrderViewModel.loadWorkOrders(
                                    workshopId = sessionState.workshopId,
                                    forceRefresh = true,
                                )
                            },
                        )
                    },
                    onClearError = posViewModel::clearError,
                    onDismissReceipt = posViewModel::dismissReceipt,
                    onViewHistoryFromReceipt = {
                        posViewModel.dismissReceipt()
                        selectedTab = AuthenticatedTab.HISTORY
                        historyViewModel.loadHistory(
                            workshopId = sessionState.workshopId,
                            forceRefresh = true,
                        )
                    },
                    onRefreshInventory = onRefreshInventory,
                    onNavigateToStock = { selectedTab = AuthenticatedTab.STOCK },
                    modifier = Modifier.padding(innerPadding),
                )
            }

            AuthenticatedTab.HISTORY -> {
                HistoryScreen(
                    historyState = historyState,
                    canViewRevenue = sessionState.role.canViewRevenue,
                    onSearchChange = historyViewModel::updateSearchQuery,
                    onRefresh = {
                        historyViewModel.loadHistory(
                            workshopId = sessionState.workshopId,
                            forceRefresh = true,
                        )
                    },
                    onSelectTransaction = historyViewModel::selectTransaction,
                    onDismissDetail = { historyViewModel.selectTransaction(null) },
                    modifier = Modifier.padding(innerPadding),
                )
            }

            AuthenticatedTab.SERVICE -> {
                WorkOrderScreen(
                    sessionState = sessionState,
                    workOrderState = workOrderState,
                    onFilterChange = workOrderViewModel::updateFilter,
                    onSearchChange = workOrderViewModel::updateSearchQuery,
                    onRefresh = {
                        workOrderViewModel.loadWorkOrders(
                            workshopId = sessionState.workshopId,
                            forceRefresh = true,
                        )
                    },
                    onOpenCreate = { workOrderViewModel.openCreateSheet(sessionState.role) },
                    onCloseCreate = workOrderViewModel::closeCreateSheet,
                    onCreateNopolChange = workOrderViewModel::updateCreateNopol,
                    onCreateVehicleBrandChange = workOrderViewModel::updateCreateVehicleBrand,
                    onCreateVehicleModelChange = workOrderViewModel::updateCreateVehicleModel,
                    onCreateVehicleTypeChange = workOrderViewModel::updateCreateVehicleType,
                    onCreateOdometerChange = workOrderViewModel::updateCreateOdometer,
                    onCreateScheduledDateChange = workOrderViewModel::updateCreateScheduledDate,
                    onClearCreateScheduledDate = workOrderViewModel::clearCreateScheduledDate,
                    onCreateScheduledTimeChange = workOrderViewModel::updateCreateScheduledTime,
                    onSelectCreateScheduledTimeSlot = workOrderViewModel::selectCreateScheduledTimeSlot,
                    onCreateCustomerChange = workOrderViewModel::updateCreateCustomerName,
                    onCreateWhatsappChange = workOrderViewModel::updateCreateWhatsapp,
                    onCreateComplaintChange = workOrderViewModel::updateCreateComplaint,
                    onCreateMechanicChange = workOrderViewModel::updateCreateMechanicId,
                    onSubmitCreate = {
                        workOrderViewModel.submitCreateWorkOrder(
                            role = sessionState.role,
                            workshopId = sessionState.workshopId,
                        )
                    },
                    onSelectWorkOrder = workOrderViewModel::openWorkOrderDetail,
                    onCloseDetail = workOrderViewModel::closeWorkOrderDetail,
                    onEditStatusChange = workOrderViewModel::updateEditStatus,
                    onEditMechanicChange = workOrderViewModel::updateEditMechanicId,
                    onEditNotesChange = workOrderViewModel::updateEditNotes,
                    onEditOdometerChange = workOrderViewModel::updateEditOdometer,
                    onEditScheduledDateChange = workOrderViewModel::updateEditScheduledDate,
                    onClearEditScheduledDate = workOrderViewModel::clearEditScheduledDate,
                    onEditScheduledTimeChange = workOrderViewModel::updateEditScheduledTime,
                    onSelectEditScheduledTimeSlot = workOrderViewModel::selectEditScheduledTimeSlot,
                    onEditNextServiceNoteChange = workOrderViewModel::updateEditNextServiceNote,
                    onSelectNextServicePreset = workOrderViewModel::selectNextServicePreset,
                    onEditNextServiceKmChange = workOrderViewModel::updateEditNextServiceKm,
                    onQuickNextServiceKmDelta = workOrderViewModel::applyQuickNextServiceKmDelta,
                    onQuickNextServiceDateWeeks = { weeks ->
                        workOrderViewModel.applyQuickNextServiceDateWeeks(weeks)
                    },
                    onQuickNextServiceDateMonths = { months ->
                        workOrderViewModel.applyQuickNextServiceDateMonths(months)
                    },
                    onEditNextServiceDateChange = workOrderViewModel::updateEditNextServiceDate,
                    onClearNextServiceDate = workOrderViewModel::clearEditNextServiceDate,
                    onEditNextServiceEstimatedPriceChange = workOrderViewModel::updateEditNextServiceEstimatedPrice,
                    onToggleEditBookingItemChecked = workOrderViewModel::toggleEditBookingItemChecked,
                    onIncrementEditBookingItemQty = workOrderViewModel::incrementEditBookingItemQty,
                    onDecrementEditBookingItemQty = workOrderViewModel::decrementEditBookingItemQty,
                    onRemoveEditBookingItem = workOrderViewModel::removeEditBookingItem,
                    onOpenStockPicker = workOrderViewModel::openStockPicker,
                    onCloseStockPicker = workOrderViewModel::closeStockPicker,
                    onStockPickerQueryChange = workOrderViewModel::updateStockPickerQuery,
                    onAddInventoryItemToChecklist = workOrderViewModel::addInventoryItemToChecklist,
                    onToggleEditServicedComponent = workOrderViewModel::toggleEditServicedComponent,
                    onSubmitUpdate = {
                        workOrderViewModel.submitUpdateWorkOrder(
                            role = sessionState.role,
                            currentUserId = sessionState.userId,
                            workshopId = sessionState.workshopId,
                        )
                    },
                    onClaimWorkOrder = { wo ->
                        workOrderViewModel.claimWorkOrder(
                            wo = wo,
                            role = sessionState.role,
                            currentUserId = sessionState.userId,
                            workshopId = sessionState.workshopId,
                        )
                    },
                    onProceedToPos = { wo ->
                        val snapshotWo = workOrderViewModel.buildWorkOrderSnapshotForPos(wo)
                        workOrderViewModel.closeWorkOrderDetail()
                        posViewModel.loadCartFromWorkOrder(
                            workOrder = snapshotWo,
                            inventory = sessionState.inventoryItems,
                        )
                        selectedTab = AuthenticatedTab.POS
                    },
                    onDismissSuccess = workOrderViewModel::clearSuccessMessage,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}
