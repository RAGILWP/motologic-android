package com.motologic.serviceflow.ui.inventory

import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.StockMovementDirection
import com.motologic.serviceflow.data.model.StockMovementDto
import com.motologic.serviceflow.data.model.StockMovementItemRefDto
import com.motologic.serviceflow.data.model.StockMovementReasonOption
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.fake.FakeInventoryRepository
import com.motologic.serviceflow.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sampleSparepart = InventoryItemDto(
        id = "item-1",
        itemCode = "OLI-MPX2",
        name = "Oli Mesin MPX 2",
        stockQuantity = 10,
        sellPrice = 55000.0,
        isService = false,
    )

    private val sampleService = InventoryItemDto(
        id = "item-jasa",
        itemCode = "JASA-01",
        name = "Servis Ringan",
        stockQuantity = 0,
        sellPrice = 45000.0,
        isService = true,
    )

    @Test
    fun `submitStockAdjustment rejects zero or empty amount without calling repository`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)

        vm.openAdjustModal(WorkshopRole.OWNER, sampleSparepart)
        vm.updateAmountInput("0")
        vm.submitStockAdjustment(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onSuccessRefreshInventory = {},
        )
        advanceUntilIdle()

        assertTrue(repo.recordedAdjustments.isEmpty())
        assertEquals("Jumlah perubahan stok harus lebih dari 0.", vm.uiState.value.adjustError)
    }

    @Test
    fun `submitStockAdjustment rejects negative final stock without calling repository`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)

        vm.openAdjustModal(WorkshopRole.ADMIN, sampleSparepart)
        vm.updateDirection(StockMovementDirection.OUT)
        vm.updateAmountInput("15") // stok saat ini 10 -> 10 - 15 = -5
        vm.submitStockAdjustment(
            role = WorkshopRole.ADMIN,
            workshopId = "ws-1",
            onSuccessRefreshInventory = {},
        )
        advanceUntilIdle()

        assertTrue(repo.recordedAdjustments.isEmpty())
        assertTrue(vm.uiState.value.adjustError!!.contains("tidak boleh minus"))
    }

    @Test
    fun `openAdjustModal blocks cashier and service items`() {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)

        vm.openAdjustModal(WorkshopRole.CASHIER, sampleSparepart)
        assertNull(vm.uiState.value.adjustTarget)

        vm.openAdjustModal(WorkshopRole.OWNER, sampleService)
        assertNull(vm.uiState.value.adjustTarget)
    }

    @Test
    fun `submitStockAdjustment succeeds records formatted reason and refreshes inventory`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)
        var refreshCalled = false

        vm.openAdjustModal(WorkshopRole.OWNER, sampleSparepart)
        vm.updateDirection(StockMovementDirection.IN)
        vm.updateAmountInput("5")
        vm.updateReason(StockMovementReasonOption.RESTOCK)
        vm.updateNote("Supplier Utama")

        vm.submitStockAdjustment(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onSuccessRefreshInventory = { refreshCalled = true },
        )
        advanceUntilIdle()

        assertEquals(1, repo.recordedAdjustments.size)
        val recorded = repo.recordedAdjustments.first()
        assertEquals(10, recorded.currentStock)
        assertEquals(15, recorded.nextStock)
        assertEquals(5, recorded.qtyChange)
        assertEquals("restock: Supplier Utama", recorded.reason)
        assertTrue(refreshCalled)
        assertNull(vm.uiState.value.adjustTarget)
        assertNotNull(vm.uiState.value.successMessage)
    }

    @Test
    fun `loadMovements populates movements for active workshop`() = runTest {
        val repo = FakeInventoryRepository()
        repo.movementsByWorkshop["ws-1"] = listOf(
            StockMovementDto(
                id = "mov-1",
                inventoryItemId = "item-1",
                qtyChange = 10,
                reason = "restock: Pembelian awal",
                inventoryItem = StockMovementItemRefDto(
                    id = "item-1",
                    name = "Oli Mesin MPX 2",
                    itemCode = "OLI-MPX2",
                    workshopId = "ws-1",
                ),
            ),
        )
        val vm = InventoryViewModel(repo)

        vm.openMovementsSheet(WorkshopRole.OWNER, "ws-1")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isMovementsSheetOpen)
        assertFalse(vm.uiState.value.isMovementsLoading)
        assertNull(vm.uiState.value.movementsError)
        assertEquals(1, vm.uiState.value.movements.size)
        assertEquals("+10", vm.uiState.value.movements.first().formattedDelta)
    }

    @Test
    fun `submitStockAdjustment maps repository network error and keeps modal open`() = runTest {
        val repo = FakeInventoryRepository().apply {
            adjustError = UnknownHostException("offline")
        }
        val vm = InventoryViewModel(repo)

        vm.openAdjustModal(WorkshopRole.OWNER, sampleSparepart)
        vm.updateAmountInput("3")
        vm.submitStockAdjustment(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onSuccessRefreshInventory = {},
        )
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.adjustTarget)
        assertFalse(vm.uiState.value.isSubmittingAdjust)
        assertTrue(vm.uiState.value.adjustError!!.contains("Periksa koneksi internet"))
    }
}
