package com.motologic.serviceflow.ui.inventory

import com.motologic.serviceflow.data.model.InventoryFilter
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

    private val lowStockSparepart = InventoryItemDto(
        id = "item-low",
        itemCode = "REM-01",
        name = "Kampas Rem Depan",
        stockQuantity = 3,
        sellPrice = 45000.0,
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
        vm.updateAmountInput("15")
        vm.submitStockAdjustment(
            role = WorkshopRole.ADMIN,
            workshopId = "ws-1",
            onSuccessRefreshInventory = {},
        )
        advanceUntilIdle()

        assertTrue(repo.recordedAdjustments.isEmpty())
        assertTrue(requireNotNull(vm.uiState.value.adjustError).contains("tidak boleh minus"))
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
        assertTrue(requireNotNull(vm.uiState.value.adjustError).contains("Periksa koneksi internet"))
    }

    @Test
    fun `createItem validates blank name or negative price and succeeds for owner`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)
        var refreshCalled = false

        // Non-owner/admin diblokir
        vm.openCreateItemSheet(WorkshopRole.CASHIER)
        assertFalse(vm.uiState.value.isItemFormOpen)

        vm.openCreateItemSheet(WorkshopRole.OWNER)
        assertTrue(vm.uiState.value.isItemFormOpen)

        // Kode & nama kosong gagal validasi
        vm.createItem(WorkshopRole.OWNER, "ws-1") {}
        advanceUntilIdle()
        assertTrue(requireNotNull(vm.uiState.value.itemFormError).contains("Kode barang"))
        assertTrue(repo.createdItems.isEmpty())

        vm.updateFormItemCode("busi-01")
        vm.createItem(WorkshopRole.OWNER, "ws-1") {}
        advanceUntilIdle()
        assertTrue(requireNotNull(vm.uiState.value.itemFormError).contains("Nama barang"))
        assertTrue(repo.createdItems.isEmpty())

        // Harga negatif gagal validasi
        vm.updateFormName("Busi NGK")
        vm.updateFormSellPrice("-5000")
        vm.createItem(WorkshopRole.OWNER, "ws-1") {}
        advanceUntilIdle()
        assertTrue(requireNotNull(vm.uiState.value.itemFormError).contains("Harga jual"))
        assertTrue(repo.createdItems.isEmpty())

        // Input valid -> sukses
        vm.updateFormSellPrice("25000")
        vm.updateFormInitialStock("12")
        vm.createItem(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onSuccessRefreshInventory = { refreshCalled = true },
        )
        advanceUntilIdle()

        assertEquals(1, repo.createdItems.size)
        val created = repo.createdItems.first()
        assertEquals("BUSI-01", created.itemCode)
        assertEquals("Busi NGK", created.name)
        assertEquals(25000.0, created.sellPrice, 0.01)
        assertEquals(12, created.initialStock)
        assertFalse(created.isService)
        assertFalse(vm.uiState.value.isItemFormOpen)
        assertTrue(refreshCalled)
        assertTrue(requireNotNull(vm.uiState.value.successMessage).contains("berhasil ditambahkan"))
    }

    @Test
    fun `updateItemDetails updates name sku price and service flag`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)
        var refreshCalled = false

        vm.openEditItemSheet(WorkshopRole.ADMIN, sampleSparepart)
        assertTrue(vm.uiState.value.isEditMode)
        assertEquals("OLI-MPX2", vm.uiState.value.formItemCode)

        vm.updateFormItemCode("oli-spx2")
        vm.updateFormName("Oli Mesin SPX 2")
        vm.updateFormSellPrice("68000")
        vm.updateItemDetails(
            role = WorkshopRole.ADMIN,
            workshopId = "ws-1",
            onSuccessRefreshInventory = { refreshCalled = true },
        )
        advanceUntilIdle()

        assertEquals(1, repo.updatedItems.size)
        val updated = repo.updatedItems.first()
        assertEquals("item-1", updated.itemId)
        assertEquals("OLI-SPX2", updated.itemCode)
        assertEquals("Oli Mesin SPX 2", updated.name)
        assertEquals(68000.0, updated.sellPrice, 0.01)
        assertFalse(updated.isService)
        assertFalse(vm.uiState.value.isItemFormOpen)
        assertTrue(refreshCalled)
    }

    @Test
    fun `deleteItem performs soft delete removes item from active list and blocks mechanic`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)
        var refreshCalled = false
        var deletedIdCallback: String? = null

        vm.openDeleteConfirm(WorkshopRole.MECHANIC, sampleSparepart)
        assertNull(vm.uiState.value.deleteTarget)

        // Juga bisa menghapus dari dalam form Edit Barang
        vm.openEditItemSheet(WorkshopRole.OWNER, sampleSparepart)
        vm.openDeleteConfirm(WorkshopRole.OWNER, sampleSparepart)
        assertNotNull(vm.uiState.value.deleteTarget)

        vm.deleteItem(
            role = WorkshopRole.OWNER,
            workshopId = "ws-1",
            onItemDeleted = { deletedIdCallback = it },
            onSuccessRefreshInventory = { refreshCalled = true },
        )
        advanceUntilIdle()

        assertEquals(1, repo.softDeletedItems.size)
        assertEquals("item-1", repo.softDeletedItems.first().itemId)
        assertEquals("ws-1", repo.softDeletedItems.first().workshopId)
        assertEquals("item-1", deletedIdCallback)
        assertNull(vm.uiState.value.deleteTarget)
        assertFalse(vm.uiState.value.isItemFormOpen)
        assertTrue(refreshCalled)
        assertTrue(requireNotNull(vm.uiState.value.successMessage).contains("Barang berhasil dihapus"))

        // Item yang baru dihapus langsung hilang dari filterItems aktif
        val remaining = vm.uiState.value.filterItems(listOf(sampleSparepart, lowStockSparepart))
        assertEquals(listOf("item-low"), remaining.map { it.id })
    }

    @Test
    fun `search and filter handle ALL SPAREPART SERVICE and LOW_STOCK accurately`() {
        val vm = InventoryViewModel(FakeInventoryRepository())
        val catalog = listOf(sampleSparepart, lowStockSparepart, sampleService)

        assertEquals(3, vm.uiState.value.filterItems(catalog).size)
        assertEquals(1, vm.uiState.value.lowStockCount(catalog))

        vm.updateFilter(InventoryFilter.LOW_STOCK)
        assertEquals(listOf("item-low"), vm.uiState.value.filterItems(catalog).map { it.id })

        vm.updateFilter(InventoryFilter.SERVICE)
        assertEquals(listOf("item-jasa"), vm.uiState.value.filterItems(catalog).map { it.id })

        vm.updateFilter(InventoryFilter.SPAREPART)
        assertEquals(listOf("item-1", "item-low"), vm.uiState.value.filterItems(catalog).map { it.id })

        vm.updateSearchQuery("rem-01")
        assertEquals(listOf("item-low"), vm.uiState.value.filterItems(catalog).map { it.id })
    }

    @Test
    fun `toggleFormCompatibleVehicleType switches cleanly between Universal and specific multi-types`() {
        val vm = InventoryViewModel(FakeInventoryRepository())
        vm.openCreateItemSheet(WorkshopRole.OWNER)

        // Default awal: Universal
        assertEquals(listOf("Universal"), vm.uiState.value.formCompatibleVehicleTypes)

        // Pilih Trail -> Universal otomatis dihapus
        vm.toggleFormCompatibleVehicleType("Trail")
        assertEquals(listOf("Trail"), vm.uiState.value.formCompatibleVehicleTypes)

        // Tambah Sport -> multi-pilih Sport & Trail (terurut kanonis sesuai INVENTORY_VEHICLE_TYPE_OPTIONS)
        vm.toggleFormCompatibleVehicleType("Sport")
        assertEquals(listOf("Sport", "Trail"), vm.uiState.value.formCompatibleVehicleTypes)

        // Pilih Universal -> otomatis hapus semua tipe spesifik
        vm.toggleFormCompatibleVehicleType("Universal")
        assertEquals(listOf("Universal"), vm.uiState.value.formCompatibleVehicleTypes)

        // Pilih Skutik lalu lepas Skutik -> fallback otomatis ke ["Universal"] agar minimal 1 aktif
        vm.toggleFormCompatibleVehicleType("Skutik")
        assertEquals(listOf("Skutik"), vm.uiState.value.formCompatibleVehicleTypes)
        vm.toggleFormCompatibleVehicleType("Skutik")
        assertEquals(listOf("Universal"), vm.uiState.value.formCompatibleVehicleTypes)
    }

    @Test
    fun `createItem and updateItemDetails persist compatibleVehicleTypes compatibleModels and support search`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)

        // 1. Tambah barang baru dengan multi-tipe Trail + Sport & catatan model
        vm.openCreateItemSheet(WorkshopRole.OWNER)
        vm.updateFormItemCode("rnt-428")
        vm.updateFormName("Rantai SSS 428HSBT")
        vm.updateFormSellPrice("185000")
        vm.updateFormInitialStock("6")
        vm.toggleFormCompatibleVehicleType("Trail")
        vm.toggleFormCompatibleVehicleType("Sport")
        vm.updateFormCompatibleModels("WR 155, CRF 150, KLX 150")
        vm.createItem(WorkshopRole.OWNER, "ws-1") {}
        advanceUntilIdle()

        assertEquals(1, repo.createdItems.size)
        val created = repo.createdItems.first()
        assertEquals(listOf("Sport", "Trail"), created.compatibleVehicleTypes)
        assertEquals("WR 155, CRF 150, KLX 150", created.compatibleModels)

        // 2. Edit barang existing -> prefill kecocokan & update ke Skutik + Maxi
        val existingTrailItem = InventoryItemDto(
            id = "item-trail",
            itemCode = "RNT-428",
            name = "Rantai SSS 428HSBT",
            stockQuantity = 6,
            sellPrice = 185000.0,
            isService = false,
            compatibleVehicleTypes = listOf("Trail", "Sport"),
            compatibleModels = "WR 155, CRF 150",
        )
        assertEquals("Trail • Sport", existingTrailItem.displayCompatibleTypes)

        // Pencarian cocok dengan tipe motor maupun model motor
        val searchCatalog = listOf(sampleSparepart, existingTrailItem)
        vm.updateSearchQuery("wr 155")
        assertEquals(listOf("item-trail"), vm.uiState.value.filterItems(searchCatalog).map { it.id })
        vm.updateSearchQuery("trail")
        assertEquals(listOf("item-trail"), vm.uiState.value.filterItems(searchCatalog).map { it.id })

        vm.openEditItemSheet(WorkshopRole.ADMIN, existingTrailItem)
        assertEquals(listOf("Trail", "Sport"), vm.uiState.value.formCompatibleVehicleTypes)
        assertEquals("WR 155, CRF 150", vm.uiState.value.formCompatibleModels)

        vm.toggleFormCompatibleVehicleType("Universal")
        vm.updateFormCompatibleModels("")
        vm.updateItemDetails(WorkshopRole.ADMIN, "ws-1") {}
        advanceUntilIdle()

        assertEquals(1, repo.updatedItems.size)
        val updated = repo.updatedItems.first()
        assertEquals(listOf("Universal"), updated.compatibleVehicleTypes)
        assertNull(updated.compatibleModels)
    }

    @Test
    fun `createItem and updateItemDetails support long multi-line description clamped safely to 1000 chars`() = runTest {
        val repo = FakeInventoryRepository()
        val vm = InventoryViewModel(repo)

        val longSpec = buildString {
            append("Oli full synthetic SAE 10W-40 standar API SN & JASO MA2. ")
            append("Dirancang khusus untuk mesin motor trail dan sport berputaran tinggi. ")
            append("Menjaga suhu mesin stabil di jalur off-road maupun kemacetan harian, ")
            append("melindungi kopling basah dari selip, serta mengurangi keausan piston & silinder. ")
            append("Interval penggantian disarankan setiap 1.500 - 2.000 km pemakaian normal.")
        }
        assertTrue(longSpec.length > 300)

        // 1. Tambah item baru dengan deskripsi panjang > 300 karakter
        vm.openCreateItemSheet(WorkshopRole.OWNER)
        vm.updateFormItemCode("oli-ma2")
        vm.updateFormName("Oli Motul 5100 10W-40")
        vm.updateFormSellPrice("115000")
        vm.updateFormInitialStock("10")
        vm.updateFormDescription(longSpec)
        vm.createItem(WorkshopRole.OWNER, "ws-1") {}
        advanceUntilIdle()

        assertEquals(1, repo.createdItems.size)
        assertEquals(longSpec, repo.createdItems.first().description)

        // 2. Input melebihi 1.000 karakter otomatis dipangkas aman ke tepat 1.000 karakter
        val overLimitText = "A".repeat(1_250)
        val existingWithDesc = sampleSparepart.copy(description = longSpec)
        vm.openEditItemSheet(WorkshopRole.ADMIN, existingWithDesc)
        assertEquals(longSpec, vm.uiState.value.formDescription)

        // Pencarian juga mencocokkan kata kunci di dalam deskripsi
        vm.updateSearchQuery("kopling basah")
        assertEquals(listOf("item-1"), vm.uiState.value.filterItems(listOf(existingWithDesc, sampleService)).map { it.id })

        vm.updateFormDescription(overLimitText)
        assertEquals(InventoryUiState.MAX_DESCRIPTION_LENGTH, vm.uiState.value.formDescription.length)

        vm.updateItemDetails(WorkshopRole.ADMIN, "ws-1") {}
        advanceUntilIdle()

        assertEquals(1, repo.updatedItems.size)
        assertEquals(1_000, repo.updatedItems.first().description?.length)
    }
}
