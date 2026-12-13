package com.motologic.serviceflow.ui.workorder

import com.motologic.serviceflow.data.model.WorkOrderDto
import com.motologic.serviceflow.data.model.WorkOrderFilter
import com.motologic.serviceflow.data.model.WorkOrderStatus
import com.motologic.serviceflow.data.model.WorkshopMechanicDto
import com.motologic.serviceflow.data.model.WorkshopRole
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
        assertTrue(vm.uiState.value.updateError!!.contains("tidak diperbolehkan membatalkan"))

        // Tidak boleh ubah WO milik mekanik lain
        vm.openWorkOrderDetail(otherMechWo)
        vm.updateEditStatus(WorkOrderStatus.DONE)
        vm.submitUpdateWorkOrder(WorkshopRole.MECHANIC, currentUserId = "mech-1", workshopId = "ws-1")
        advanceUntilIdle()
        assertEquals(0, repo.mechanicUpdateCount)
        assertTrue(vm.uiState.value.updateError!!.contains("ditugaskan ke mekanik lain"))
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
        assertTrue(vm.uiState.value.errorMessage!!.contains("Periksa koneksi internet"))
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
}
