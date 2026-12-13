package com.motologic.serviceflow.ui.pos

import com.motologic.serviceflow.data.model.CatalogFilter
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.PaymentMethod
import com.motologic.serviceflow.data.model.TransactionItemDto
import com.motologic.serviceflow.data.model.TransactionReceiptDto
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.fake.FakePosRepository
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
class PosViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val oliItem = InventoryItemDto(
        id = "item-oli",
        itemCode = "OLI-01",
        name = "Oli MPX 2",
        stockQuantity = 2,
        sellPrice = 50000.0,
        isService = false,
    )

    private val jasaItem = InventoryItemDto(
        id = "item-jasa",
        itemCode = "JASA-01",
        name = "Jasa Tune Up",
        stockQuantity = 0,
        sellPrice = 35000.0,
        isService = true,
    )

    @Test
    fun `cart add increment decrement remove calculates totals accurately`() {
        val vm = PosViewModel(FakePosRepository())

        vm.addToCart(oliItem)
        vm.incrementQty(oliItem.id)
        vm.addToCart(jasaItem)

        assertEquals(3, vm.uiState.value.totalItemsCount)
        assertEquals(135000.0, vm.uiState.value.totalAmount, 0.01)

        vm.decrementQty(oliItem.id)
        assertEquals(2, vm.uiState.value.totalItemsCount)
        assertEquals(85000.0, vm.uiState.value.totalAmount, 0.01)

        vm.removeFromCart(jasaItem.id)
        assertEquals(1, vm.uiState.value.totalItemsCount)
        assertEquals(50000.0, vm.uiState.value.totalAmount, 0.01)
    }

    @Test
    fun `addToCart enforces sparepart stock limit while service can be added freely`() {
        val vm = PosViewModel(FakePosRepository())

        vm.addToCart(oliItem)
        vm.addToCart(oliItem)
        vm.addToCart(oliItem) // melebihi stok 2

        assertEquals(2, vm.uiState.value.cart.first { it.item.id == oliItem.id }.quantity)
        assertTrue(vm.uiState.value.errorMessage!!.contains("tidak mencukupi"))

        // Jasa tetap bisa ditambah walau stockQuantity == 0
        vm.addToCart(jasaItem)
        vm.incrementQty(jasaItem.id)
        assertEquals(2, vm.uiState.value.cart.first { it.item.id == jasaItem.id }.quantity)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `syncWithInventory clamps stale cart quantity when server stock drops`() {
        val vm = PosViewModel(FakePosRepository())
        vm.addToCart(oliItem)
        vm.incrementQty(oliItem.id) // qty = 2

        val updatedOli = oliItem.copy(stockQuantity = 1)
        vm.syncWithInventory(listOf(updatedOli, jasaItem), workshopId = "ws-1")

        assertEquals(1, vm.uiState.value.cart.first { it.item.id == oliItem.id }.quantity)
        assertNotNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `checkout blocks mechanic role and invalid whatsapp format`() = runTest {
        val repo = FakePosRepository()
        val vm = PosViewModel(repo)
        vm.addToCart(oliItem)

        vm.checkout(
            role = WorkshopRole.MECHANIC,
            workshopId = "ws-1",
            onRefreshInventory = {},
            onSuccessRefreshAll = {},
        )
        advanceUntilIdle()
        assertTrue(repo.checkoutCalls.isEmpty())
        assertTrue(vm.uiState.value.errorMessage!!.contains("Akses kasir terbatas"))

        vm.updateWhatsapp("abc12")
        vm.checkout(
            role = WorkshopRole.CASHIER,
            workshopId = "ws-1",
            onRefreshInventory = {},
            onSuccessRefreshAll = {},
        )
        advanceUntilIdle()
        assertTrue(repo.checkoutCalls.isEmpty())
        assertTrue(vm.uiState.value.errorMessage!!.contains("WhatsApp tidak valid"))
    }

    @Test
    fun `checkout success clears cart shows receipt links work order and refreshes`() = runTest {
        val repo = FakePosRepository().apply {
            nextTransactionId = "tx-9999"
            receiptResult = TransactionReceiptDto(
                totalAmount = 85000.0,
                paymentMethod = "qris",
                items = listOf(
                    TransactionItemDto(id = "ti-1", snapshotName = "Oli MPX 2", snapshotPrice = 50000.0, quantity = 1),
                    TransactionItemDto(id = "ti-2", snapshotName = "Jasa Tune Up", snapshotPrice = 35000.0, quantity = 1),
                ),
            )
        }
        val vm = PosViewModel(repo)
        val wo = WorkOrderDto(
            id = "wo-77",
            workshopId = "ws-1",
            nopol = "AB 2050 GG",
            whatsapp = "08123456789",
            complaint = "Ganti oli",
            status = "done",
        )

        vm.prefillFromWorkOrder(wo)
        vm.addToCart(oliItem)
        vm.addToCart(jasaItem)
        vm.updatePaymentMethod(PaymentMethod.QRIS)

        var refreshedAll = false
        var woLinkedCallback = false
        vm.checkout(
            role = WorkshopRole.CASHIER,
            workshopId = "ws-1",
            onRefreshInventory = {},
            onSuccessRefreshAll = { refreshedAll = true },
            onWorkOrderLinked = { woLinkedCallback = true },
        )
        advanceUntilIdle()

        assertEquals(1, repo.checkoutCalls.size)
        assertEquals("AB 2050 GG", repo.checkoutCalls.first().nopol)
        assertEquals("qris", repo.checkoutCalls.first().paymentMethodDbValue)
        assertEquals(1, repo.workOrderLinks.size)
        assertEquals("wo-77", repo.workOrderLinks.first().workOrderId)
        assertTrue(vm.uiState.value.cart.isEmpty())
        assertNull(vm.uiState.value.linkedWorkOrderId)
        assertNotNull(vm.uiState.value.completedReceipt)
        assertEquals(85000.0, vm.uiState.value.completedReceipt!!.totalAmount, 0.01)
        assertEquals("QRIS", vm.uiState.value.completedReceipt!!.paymentMethodLabel)
        assertTrue(refreshedAll)
        assertTrue(woLinkedCallback)
    }

    @Test
    fun `checkout failure preserves cart reuses idempotency key and refreshes on stock error`() = runTest {
        val repo = FakePosRepository().apply {
            checkoutError = UnknownHostException("offline")
        }
        val vm = PosViewModel(repo)
        vm.addToCart(oliItem)

        vm.checkout(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onRefreshInventory = {},
            onSuccessRefreshAll = {},
        )
        advanceUntilIdle()

        // Keranjang tetap aman & error ramah tampil
        assertEquals(1, vm.uiState.value.cart.size)
        assertFalse(vm.uiState.value.isCheckingOut)
        assertTrue(vm.uiState.value.errorMessage!!.contains("Periksa koneksi internet"))

        // Retry dengan error stok: idempotency key sama & memicu onRefreshInventory
        repo.checkoutError = RuntimeException("Stok barang tidak mencukupi")
        var inventoryRefreshed = false
        vm.checkout(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onRefreshInventory = { inventoryRefreshed = true },
            onSuccessRefreshAll = {},
        )
        advanceUntilIdle()

        assertEquals(2, repo.checkoutCalls.size)
        assertEquals(repo.checkoutCalls[0].idempotencyKey, repo.checkoutCalls[1].idempotencyKey)
        assertEquals(1, vm.uiState.value.cart.size)
        assertTrue(inventoryRefreshed)
        assertTrue(vm.uiState.value.errorMessage!!.contains("Stok barang tidak mencukupi"))
    }

    @Test
    fun `derived filteredCatalog and cartQtyMap reflect catalog filter query and cart`() {
        val vm = PosViewModel(FakePosRepository())
        vm.syncWithInventory(listOf(oliItem, jasaItem), workshopId = "ws-1")
        vm.addToCart(oliItem)
        vm.addToCart(oliItem)

        assertEquals(2, vm.uiState.value.filteredCatalog.size)
        assertEquals(mapOf(oliItem.id to 2), vm.uiState.value.cartQtyMap)

        vm.updateFilter(CatalogFilter.SERVICE)
        assertEquals(listOf(jasaItem.id), vm.uiState.value.filteredCatalog.map { it.id })

        vm.updateFilter(CatalogFilter.ALL)
        vm.updateSearchQuery("oli")
        assertEquals(listOf(oliItem.id), vm.uiState.value.filteredCatalog.map { it.id })
    }
}
