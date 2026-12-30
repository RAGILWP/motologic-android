package com.motologic.serviceflow.ui.workorder

import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkOrderBookingItemDto
import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderFilter
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.model.inferServicedComponentsFromItems
import com.motologic.serviceflow.data.model.servicedComponentOptionsForVehicleType
import com.motologic.serviceflow.fake.FakeWorkOrderRepository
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
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class WorkOrderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `submitCreateWorkOrder rejects blank nopol and blank complaint`() = runTest {
        val repo = FakeWorkOrderRepository()
        val vm = WorkOrderViewModel(repo)

        vm.openCreateSheet(WorkshopRole.CASHIER)
        vm.submitCreateWorkOrder(WorkshopRole.CASHIER, "ws-1")
        advanceUntilIdle()
        assertEquals("Nomor Polisi wajib diisi.", vm.uiState.value.createError)
        assertEquals(0, repo.createCallCount)

        vm.updateCreateNopol("AB 1234 XY")
        vm.submitCreateWorkOrder(WorkshopRole.CASHIER, "ws-1")
        advanceUntilIdle()
        assertEquals("Keluhan / pekerjaan servis wajib diisi.", vm.uiState.value.createError)
        assertEquals(0, repo.createCallCount)
    }

    @Test
    fun `submitCreateWorkOrder succeeds closes sheet and reloads list`() = runTest {
        val repo = FakeWorkOrderRepository().apply {
            mechanics = listOf(WorkshopMechanicDto(profileId = "mech-1", fullName = "Andi Mekanik"))
        }
        val vm = WorkOrderViewModel(repo)

        vm.openCreateSheet(WorkshopRole.OWNER)
        vm.updateCreateNopol("ab 9999 zz")
        vm.updateCreateCustomerName("Budi")
        vm.updateCreateWhatsapp("081234567890")
        vm.updateCreateComplaint("Servis CVT & ganti oli")
        vm.updateCreateMechanicId("mech-1")

        vm.submitCreateWorkOrder(WorkshopRole.OWNER, "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.createCallCount)
        assertFalse(vm.uiState.value.isCreateSheetOpen)
        assertEquals(1, vm.uiState.value.workOrders.size)
        assertEquals("AB 9999 ZZ", vm.uiState.value.workOrders.first().nopol)
        assertEquals(1, vm.uiState.value.mechanics.size)
        assertNotNull(vm.uiState.value.successMessage)
    }

    @Test
    fun `mechanic cannot cancel work order or edit work order assigned to another mechanic`() = runTest {
        val repo = FakeWorkOrderRepository()
        val otherMechWo = WorkOrderDto(
            id = "wo-other",
            workshopId = "ws-1",
            nopol = "B 1111 AA",
            complaint = "Ganti rantai",
            status = "in_progress",
            mechanicId = "mech-2",
        )
        val ownWo = otherMechWo.copy(id = "wo-own", mechanicId = "mech-1")
        repo.storedWorkOrders.addAll(listOf(otherMechWo, ownWo))

        val vm = WorkOrderViewModel(repo)

        // Tidak boleh cancel WO sendiri
        vm.openWorkOrderDetail(ownWo)
        vm.updateEditStatus(WorkOrderStatus.CANCELLED)
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()
        assertEquals(0, repo.mechanicUpdateCount)
        assertTrue(requireNotNull(vm.uiState.value.updateError).contains("tidak diperbolehkan membatalkan"))

        // Tidak boleh ubah WO milik mekanik lain
        vm.openWorkOrderDetail(otherMechWo)
        vm.updateEditStatus(WorkOrderStatus.DONE)
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()
        assertEquals(0, repo.mechanicUpdateCount)
        assertTrue(requireNotNull(vm.uiState.value.updateError).contains("ditugaskan ke mekanik lain"))
    }

    @Test
    fun `mechanic can claim unassigned work order and update status with notes`() = runTest {
        val repo = FakeWorkOrderRepository()
        val unassignedWo = WorkOrderDto(
            id = "wo-1",
            workshopId = "ws-1",
            nopol = "AB 5555 BB",
            complaint = "Rem bunyi",
            status = "queued",
            mechanicId = null,
        )
        repo.storedWorkOrders.add(unassignedWo)
        val vm = WorkOrderViewModel(repo)

        vm.claimWorkOrder(unassignedWo, WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.claimCallCount)
        assertEquals("in_progress", vm.uiState.value.workOrders.first().status)
        assertEquals("mech-1", vm.uiState.value.workOrders.first().mechanicId)

        vm.openWorkOrderDetail(vm.uiState.value.workOrders.first())
        vm.updateEditStatus(WorkOrderStatus.DONE)
        vm.updateEditNotes("Kampas rem diganti baru")
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.mechanicUpdateCount)
        assertEquals("done", vm.uiState.value.workOrders.first().status)
        assertEquals("Kampas rem diganti baru", vm.uiState.value.workOrders.first().notes)
    }

    @Test
    fun `front office can update status and reassign mechanic`() = runTest {
        val repo = FakeWorkOrderRepository()
        val wo = WorkOrderDto(
            id = "wo-2",
            workshopId = "ws-1",
            nopol = "AB 7777 CC",
            complaint = "Tune up",
            status = "queued",
        )
        repo.storedWorkOrders.add(wo)
        val vm = WorkOrderViewModel(repo)

        vm.openWorkOrderDetail(wo)
        vm.updateEditStatus(WorkOrderStatus.CANCELLED)
        vm.updateEditMechanicId("mech-1")
        vm.updateEditNotes("Pelanggan menjadwal ulang")
        vm.submitUpdateWorkOrder(WorkshopRole.OWNER, currentUserId = "owner-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.frontOfficeUpdateCount)
        assertNull(vm.uiState.value.selectedWorkOrder)
        assertEquals("cancelled", vm.uiState.value.workOrders.first().status)
    }

    @Test
    fun `loadWorkOrders maps network error cleanly`() = runTest {
        val repo = FakeWorkOrderRepository().apply {
            loadError = UnknownHostException("offline")
        }
        val vm = WorkOrderViewModel(repo)

        vm.loadWorkOrders("ws-1")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(requireNotNull(vm.uiState.value.errorMessage).contains("Periksa koneksi internet"))
    }

    @Test
    fun `derived status counters mechanicNameMap and filteredOrders compute accurately`() = runTest {
        val repo = FakeWorkOrderRepository()
        repo.mechanics = listOf(WorkshopMechanicDto(id = "mech-1", fullName = "Pak Joko"))
        repo.storedWorkOrders.addAll(
            listOf(
                WorkOrderDto(id = "wo-1", workshopId = "ws-1", nopol = "AB 1001 AA", complaint = "Ganti oli", status = "queued"),
                WorkOrderDto(id = "wo-2", workshopId = "ws-1", nopol = "AB 2002 BB", complaint = "Servis CVT", status = "in_progress", mechanicId = "mech-1"),
                WorkOrderDto(id = "wo-3", workshopId = "ws-1", nopol = "AB 3003 CC", complaint = "Rem belakang", status = "done"),
            )
        )
        val vm = WorkOrderViewModel(repo)

        vm.loadWorkOrders("ws-1")
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.queuedCount)
        assertEquals(1, vm.uiState.value.inProgressCount)
        assertEquals(1, vm.uiState.value.doneCount)
        assertEquals(2, vm.uiState.value.activeCount)
        assertEquals("Pak Joko", vm.uiState.value.mechanicNameMap["mech-1"])

        vm.updateFilter(WorkOrderFilter.IN_PROGRESS)
        assertEquals(listOf("wo-2"), vm.uiState.value.filteredOrders.map { it.id })

        vm.updateFilter(WorkOrderFilter.ALL)
        vm.updateSearchQuery("joko")
        assertEquals(listOf("wo-2"), vm.uiState.value.filteredOrders.map { it.id })
    }

    @Test
    fun `submitCreateWorkOrder stores vehicle details and formats display helpers`() = runTest {
        val repo = FakeWorkOrderRepository()
        val vm = WorkOrderViewModel(repo)

        vm.openCreateSheet(WorkshopRole.CASHIER)
        vm.updateCreateNopol("kt 6299 sz")
        vm.updateCreateVehicleBrand("Yamaha")
        vm.updateCreateVehicleModel("WR 155")
        vm.updateCreateVehicleType("Trail")
        vm.updateCreateOdometer("100000")
        vm.updateCreateComplaint("Service kecil & cek rem")

        vm.submitCreateWorkOrder(WorkshopRole.CASHIER, "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.createCallCount)
        val created = vm.uiState.value.workOrders.first()
        assertEquals("KT 6299 SZ", created.nopol)
        assertEquals("Yamaha", created.vehicleBrand)
        assertEquals("WR 155", created.vehicleModel)
        assertEquals("Trail", created.vehicleType)
        assertEquals(100_000, created.odometerKm)
        assertEquals("Yamaha WR 155", created.displayVehicleName)
        assertEquals("100.000 km", created.displayOdometer)
        assertEquals("Yamaha WR 155 • Trail • 100.000 km", created.displayVehicleSummary)

        // Form create harus kembali bersih setelah sukses
        assertEquals("", vm.uiState.value.createVehicleBrand)
        assertEquals("", vm.uiState.value.createVehicleModel)
        assertNull(vm.uiState.value.createVehicleType)
        assertEquals("", vm.uiState.value.createOdometerInput)

        // Pencarian juga cocok dengan merk/model/jenis motor
        vm.updateSearchQuery("wr 155")
        assertEquals(1, vm.uiState.value.filteredOrders.size)
        vm.updateSearchQuery("trail")
        assertEquals(1, vm.uiState.value.filteredOrders.size)
    }

    @Test
    fun `mechanic and front office can update actual odometer in work order detail`() = runTest {
        val repo = FakeWorkOrderRepository()
        val wo = WorkOrderDto(
            id = "wo-odo-1",
            workshopId = "ws-1",
            nopol = "KT 6299 SZ",
            complaint = "Ganti oli",
            status = "in_progress",
            mechanicId = "mech-1",
            vehicleBrand = "Yamaha",
            vehicleModel = "WR 155",
            vehicleType = "Trail",
            odometerKm = 99_500,
        )
        repo.storedWorkOrders.add(wo)
        val vm = WorkOrderViewModel(repo)

        // 1. Mekanik membuka detail -> input odometer terisi otomatis, lalu koreksi ke 100.250 km
        vm.openWorkOrderDetail(wo)
        assertEquals("99500", vm.uiState.value.editOdometerInput)
        vm.updateEditOdometer("100.250 km") // karakter non-digit otomatis disaring
        assertEquals("100250", vm.uiState.value.editOdometerInput)
        vm.updateEditStatus(WorkOrderStatus.DONE)
        vm.updateEditNotes("Oli & filter diganti")
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.mechanicUpdateCount)
        assertEquals(100_250, vm.uiState.value.workOrders.first().odometerKm)
        assertEquals("100.250 km", vm.uiState.value.workOrders.first().displayOdometer)

        // 2. Owner/Kasir juga bisa mengoreksi odometer pada WO yang sebelumnya null
        val legacyWo = WorkOrderDto(
            id = "wo-legacy",
            workshopId = "ws-1",
            nopol = "AB 1122 CD",
            complaint = "Cek aki",
            status = "queued",
        )
        assertNull(legacyWo.displayVehicleName)
        assertNull(legacyWo.displayOdometer)
        assertNull(legacyWo.displayVehicleSummary)
        repo.storedWorkOrders.add(legacyWo)

        vm.openWorkOrderDetail(legacyWo)
        assertEquals("", vm.uiState.value.editOdometerInput)
        vm.updateEditOdometer("24800")
        vm.submitUpdateWorkOrder(WorkshopRole.OWNER, currentUserId = "owner-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.frontOfficeUpdateCount)
        val updatedLegacy = vm.uiState.value.workOrders.first { it.id == "wo-legacy" }
        assertEquals(24_800, updatedLegacy.odometerKm)
        assertEquals("24.800 km", updatedLegacy.displayOdometer)
    }

    @Test
    fun `submitUpdateWorkOrder saves next service recommendation with quick delta and date helpers`() = runTest {
        val repo = FakeWorkOrderRepository()
        val wo = WorkOrderDto(
            id = "wo-next-1",
            workshopId = "ws-1",
            nopol = "KT 6299 SZ",
            complaint = "Service kecil",
            status = "in_progress",
            mechanicId = "mech-1",
            odometerKm = 36_500,
        )
        repo.storedWorkOrders.add(wo)
        val vm = WorkOrderViewModel(repo)

        vm.openWorkOrderDetail(wo)
        vm.selectNextServicePreset("Ganti Oli Mesin")
        vm.applyQuickNextServiceKmDelta(500)
        vm.applyQuickNextServiceDateWeeks(1L, baseDate = LocalDate.of(2026, 12, 30))

        assertEquals("Ganti Oli Mesin", vm.uiState.value.editNextServiceNote)
        assertEquals("37000", vm.uiState.value.editNextServiceKmInput)
        assertEquals("2027-01-06", vm.uiState.value.editNextServiceDate)

        vm.updateEditStatus(WorkOrderStatus.DONE)
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.mechanicUpdateCount)
        val updated = vm.uiState.value.workOrders.first()
        assertEquals("Ganti Oli Mesin", updated.nextServiceNote)
        assertEquals(37_000, updated.nextServiceKm)
        assertEquals("2027-01-06", updated.nextServiceDate)
        assertEquals("Ganti Oli Mesin • 37.000 km • 6 Jan 2027", updated.displayNextServiceSummary)
    }

    @Test
    fun `submitUpdateWorkOrder rejects next service km lower than or equal to actual odometer`() = runTest {
        val repo = FakeWorkOrderRepository()
        val wo = WorkOrderDto(
            id = "wo-next-err",
            workshopId = "ws-1",
            nopol = "AB 5050 ZZ",
            complaint = "Cek CVT",
            status = "in_progress",
            mechanicId = "mech-1",
            odometerKm = 20_000,
        )
        repo.storedWorkOrders.add(wo)
        val vm = WorkOrderViewModel(repo)

        vm.openWorkOrderDetail(wo)
        vm.updateEditOdometer("20500")
        vm.updateEditNextServiceNote("Servis CVT / Rantai")
        vm.updateEditNextServiceKm("20000") // lebih kecil dari odometer aktual 20.500

        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(0, repo.mechanicUpdateCount)
        val err = requireNotNull(vm.uiState.value.updateError)
        assertTrue(err.contains("lebih besar dari Odometer Aktual"))

        // Target KM = 0 juga ditolak
        vm.updateEditNextServiceKm("0")
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(0, repo.mechanicUpdateCount)
        assertTrue(requireNotNull(vm.uiState.value.updateError).contains("angka positif"))
    }

    @Test
    fun `submitUpdateWorkOrder supports manual calendar date and next service estimated price with validation`() = runTest {
        val repo = FakeWorkOrderRepository()
        val wo = WorkOrderDto(
            id = "wo-cal-1",
            workshopId = "ws-1",
            nopol = "KT 6299 SZ",
            complaint = "Ganti oli",
            status = "in_progress",
            mechanicId = "mech-1",
            odometerKm = 36_500,
        )
        repo.storedWorkOrders.add(wo)
        val vm = WorkOrderViewModel(repo)

        vm.openWorkOrderDetail(wo)
        vm.selectNextServicePreset("Ganti Oli Mesin")
        vm.applyQuickNextServiceKmDelta(500)
        // Tanggal dipilih manual dari Material 3 DatePickerDialog
        vm.updateEditNextServiceDate("2027-01-06")

        // Validasi angka negatif ditolak
        vm.updateEditNextServiceEstimatedPrice("-5000")
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()
        assertEquals(0, repo.mechanicUpdateCount)
        assertTrue(requireNotNull(vm.uiState.value.updateError).contains("Estimasi biaya"))

        // Estimasi biaya valid -> tersimpan & tampil di displayNextServiceSummary
        vm.updateEditNextServiceEstimatedPrice("85000")
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.mechanicUpdateCount)
        val updated = vm.uiState.value.workOrders.first()
        assertEquals("2027-01-06", updated.nextServiceDate)
        assertEquals(85_000L, updated.nextServiceEstimatedPrice)
        assertEquals("Rp 85.000", updated.displayNextServiceEstimatedPrice)
        assertEquals(
            "Ganti Oli Mesin • 37.000 km • 6 Jan 2027 • Est. Rp 85.000",
            updated.displayNextServiceSummary,
        )
    }

    @Test
    fun `createWorkOrder and WorkOrderDto support scheduled slot booking items and estimated total`() = runTest {
        val repo = FakeWorkOrderRepository()
        val vm = WorkOrderViewModel(repo)

        // 1. Buat WO walk-in dengan jadwal tanggal & jam servis
        vm.openCreateSheet(WorkshopRole.CASHIER)
        vm.updateCreateNopol("AB 3112 ZZ")
        vm.updateCreateScheduledDate("2026-12-31")
        vm.selectCreateScheduledTimeSlot("10:00")
        vm.updateCreateComplaint("Servis berkala & ganti oli")
        vm.submitCreateWorkOrder(WorkshopRole.CASHIER, "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.createCallCount)
        val created = vm.uiState.value.workOrders.first()
        assertEquals("2026-12-31", created.scheduledDate)
        assertEquals("10:00", created.scheduledTime)
        assertEquals("31 Des 2026 • 10:00 WIB", created.displayScheduledSlot)

        // 2. Verifikasi tampilan WO dari booking keranjang konsumen
        val consumerCartWo = WorkOrderDto(
            id = "wo-cart-1",
            workshopId = "ws-1",
            nopol = "KT 6299 SZ",
            complaint = "Ganti Oli & Rantai",
            status = "queued",
            scheduledDate = "2026-12-31",
            scheduledTime = "13:00",
            bookingItems = listOf(
                WorkOrderBookingItemDto(id = "i-1", name = "Oli Motul 5100", qty = 1, price = 115_000L),
                WorkOrderBookingItemDto(id = "i-2", name = "Jasa Servis Ringan", qty = 1, price = 50_000L),
            ),
            estimatedTotal = 165_000L,
        )
        assertEquals("31 Des 2026 • 13:00 WIB", consumerCartWo.displayScheduledSlot)
        assertEquals(2, consumerCartWo.displayBookingItems.size)
        assertEquals("Rp 165.000", consumerCartWo.displayEstimatedTotal)
    }

    @Test
    fun `checklist toggle qty addFromStock recomputes total and saves serviced components`() = runTest {
        val repo = FakeWorkOrderRepository()
        val wo = WorkOrderDto(
            id = "wo-chk-1",
            workshopId = "ws-1",
            nopol = "KT 6299 SZ",
            complaint = "Rem depan bunyi & tarikan berat\nItem Pilihan Konsumen:\n- Oli Motul 5100 x1",
            status = "in_progress",
            mechanicId = "mech-1",
            vehicleBrand = "Yamaha",
            vehicleModel = "WR 155",
            vehicleType = "Trail",
            bookingItems = listOf(
                WorkOrderBookingItemDto(
                    id = "item-oli",
                    name = "Oli Motul 5100",
                    qty = 1,
                    price = 115_000L,
                    checked = true,
                    isService = false,
                ),
                WorkOrderBookingItemDto(
                    id = "item-busi",
                    name = "Busi NGK Iridium",
                    qty = 1,
                    price = 90_000L,
                    checked = true,
                    isService = false,
                ),
            ),
            estimatedTotal = 205_000L,
        )
        repo.storedWorkOrders.add(wo)
        val vm = WorkOrderViewModel(repo)

        // Keluhan murni memisahkan daftar item bawaan
        assertEquals("Rem depan bunyi & tarikan berat", wo.displayCleanComplaint)

        vm.openWorkOrderDetail(wo)
        assertEquals(205_000L, vm.uiState.value.editEstimatedTotal)
        assertEquals(2, vm.uiState.value.editCheckedItemsCount)
        // Auto-deteksi komponen untuk Trail: Oli Mesin & Busi tercentang, TIDAK ada CVT/Oli Gardan
        assertTrue(vm.uiState.value.editServicedComponents.contains("Oli Mesin"))
        assertTrue(vm.uiState.value.editServicedComponents.contains("Busi"))
        assertFalse(vm.uiState.value.editServicedComponentOptions.contains("CVT"))
        assertFalse(vm.uiState.value.editServicedComponentOptions.contains("Oli Gardan"))

        // Lepas centang Busi -> total langsung turun jadi Rp 115.000
        vm.toggleEditBookingItemChecked(1)
        assertEquals(115_000L, vm.uiState.value.editEstimatedTotal)
        assertEquals(1, vm.uiState.value.editCheckedItemsCount)

        // Naikkan qty Oli jadi 2 -> total Rp 230.000
        vm.incrementEditBookingItemQty(0)
        assertEquals(230_000L, vm.uiState.value.editEstimatedTotal)

        // Tambah barang dari stok bengkel (Kampas Rem) -> total Rp 295.000 & Kampas Rem auto-terpilih
        val kampasRem = InventoryItemDto(
            id = "item-rem",
            itemCode = "REM-01",
            name = "Kampas Rem Depan WR 155",
            stockQuantity = 5,
            sellPrice = 65_000.0,
            isService = false,
        )
        vm.addInventoryItemToChecklist(kampasRem)
        assertEquals(295_000L, vm.uiState.value.editEstimatedTotal)
        assertEquals(2, vm.uiState.value.editCheckedItemsCount)
        assertTrue(vm.uiState.value.editServicedComponents.contains("Kampas Rem"))

        // Mekanik juga bisa centang manual "Rantai & Gir"
        vm.toggleEditServicedComponent("Rantai & Gir")
        assertTrue(vm.uiState.value.editServicedComponents.contains("Rantai & Gir"))

        // Simpan ke repository
        vm.updateEditStatus(WorkOrderStatus.DONE)
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()

        assertEquals(1, repo.mechanicUpdateCount)
        val saved = vm.uiState.value.workOrders.first()
        assertEquals(3, saved.displayBookingItems.size)
        assertEquals(295_000L, saved.estimatedTotal)
        assertTrue(saved.displayServicedComponents.contains("Oli Mesin"))
        assertTrue(saved.displayServicedComponents.contains("Kampas Rem"))
        assertTrue(saved.displayServicedComponents.contains("Rantai & Gir"))
    }

    @Test
    fun `serviced component options and inference adapt for Trail vs Skutik`() {
        val trailOptions = servicedComponentOptionsForVehicleType("Trail")
        assertFalse(trailOptions.contains("CVT"))
        assertFalse(trailOptions.contains("Oli Gardan"))
        assertTrue(trailOptions.contains("Rantai & Gir"))

        val skutikOptions = servicedComponentOptionsForVehicleType("Skutik")
        assertTrue(skutikOptions.contains("CVT"))
        assertTrue(skutikOptions.contains("Oli Gardan"))

        val itemsWithCvt = listOf(
            WorkOrderBookingItemDto(name = "Oli Gardan Yamalube", qty = 1, price = 25_000L, checked = true),
            WorkOrderBookingItemDto(name = "Servis CVT & V-Belt", qty = 1, price = 75_000L, checked = true),
            WorkOrderBookingItemDto(name = "Oli Mesin", qty = 1, price = 60_000L, checked = false),
        )
        val skutikInferred = inferServicedComponentsFromItems(itemsWithCvt, "Skutik")
        assertTrue(skutikInferred.contains("Oli Gardan"))
        assertTrue(skutikInferred.contains("CVT"))
        assertFalse(skutikInferred.contains("Oli Mesin")) // unchecked tidak dihitung

        val trailInferred = inferServicedComponentsFromItems(itemsWithCvt, "Trail")
        assertFalse(trailInferred.contains("Oli Gardan"))
        assertFalse(trailInferred.contains("CVT"))
    }

    @Test
    fun `pendingBadgeCount counts waiting statuses and ignores in progress done cancelled`() = runTest {
        val repo = FakeWorkOrderRepository()
        repo.storedWorkOrders.addAll(
            listOf(
                WorkOrderDto(id = "wo-1", workshopId = "ws-1", nopol = "AB 1", complaint = "A", status = "queued"),
                WorkOrderDto(id = "wo-2", workshopId = "ws-1", nopol = "AB 2", complaint = "B", status = "PENDING"),
                WorkOrderDto(id = "wo-3", workshopId = "ws-1", nopol = "AB 3", complaint = "C", status = "menunggu"),
                WorkOrderDto(id = "wo-4", workshopId = "ws-1", nopol = "AB 4", complaint = "D", status = "in_progress"),
                WorkOrderDto(id = "wo-5", workshopId = "ws-1", nopol = "AB 5", complaint = "E", status = "done"),
                WorkOrderDto(id = "wo-6", workshopId = "ws-1", nopol = "AB 6", complaint = "F", status = "cancelled"),
            ),
        )
        val vm = WorkOrderViewModel(repo)
        vm.loadWorkOrders("ws-1")
        advanceUntilIdle()

        assertEquals(3, vm.uiState.value.pendingBadgeCount)
    }
}
