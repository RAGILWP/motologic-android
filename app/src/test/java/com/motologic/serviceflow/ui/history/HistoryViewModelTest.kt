package com.motologic.serviceflow.ui.history

import com.motologic.serviceflow.data.model.TransactionHistoryDto
import com.motologic.serviceflow.data.model.TransactionItemDto
import com.motologic.serviceflow.fake.FakeHistoryRepository
import com.motologic.serviceflow.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `loadHistory populates completed transactions for active workshop`() = runTest {
        val repo = FakeHistoryRepository()
        repo.transactionsByWorkshop["ws-1"] = listOf(
            TransactionHistoryDto(
                id = "tx-11112222",
                nopol = "AB 1234 CD",
                totalAmount = 95000.0,
                status = "completed",
                paymentMethod = "cash",
                items = listOf(
                    TransactionItemDto(id = "i-1", snapshotName = "Oli", snapshotPrice = 95000.0, quantity = 1)
                ),
            ),
        )
        val vm = HistoryViewModel(repo)

        vm.loadHistory(workshopId = "ws-1")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.errorMessage)
        assertEquals(1, vm.uiState.value.transactions.size)
        assertEquals("Tunai", vm.uiState.value.transactions.first().displayPaymentMethod)
        assertEquals("ws-1", vm.uiState.value.loadedWorkshopId)
    }

    @Test
    fun `loadHistory handles empty list without error`() = runTest {
        val repo = FakeHistoryRepository()
        val vm = HistoryViewModel(repo)

        vm.loadHistory(workshopId = "ws-empty")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.transactions.isEmpty())
        assertEquals("ws-empty", vm.uiState.value.loadedWorkshopId)
    }

    @Test
    fun `loadHistory maps repository error cleanly`() = runTest {
        val repo = FakeHistoryRepository().apply {
            loadError = SocketTimeoutException("Timed out")
        }
        val vm = HistoryViewModel(repo)

        vm.loadHistory(workshopId = "ws-1")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.transactions.isEmpty())
        assertTrue(requireNotNull(vm.uiState.value.errorMessage).contains("Tidak dapat terhubung ke server"))
    }

    @Test
    fun `resetAll clears transactions search query and selected item`() = runTest {
        val repo = FakeHistoryRepository()
        val sample = TransactionHistoryDto(id = "tx-1", totalAmount = 50000.0, status = "completed")
        repo.transactionsByWorkshop["ws-1"] = listOf(sample)
        val vm = HistoryViewModel(repo)

        vm.loadHistory("ws-1")
        advanceUntilIdle()
        vm.updateSearchQuery("AB")
        vm.selectTransaction(sample)

        vm.resetAll()

        assertTrue(vm.uiState.value.transactions.isEmpty())
        assertEquals("", vm.uiState.value.searchQuery)
        assertNull(vm.uiState.value.selectedTransaction)
        assertNull(vm.uiState.value.loadedWorkshopId)
    }

    @Test
    fun `derived filteredTransactions and totalRecordedAmount filter by query`() = runTest {
        val repo = FakeHistoryRepository()
        repo.transactionsByWorkshop["ws-1"] = listOf(
            TransactionHistoryDto(id = "tx-1", nopol = "AB 1111 AA", totalAmount = 50000.0, status = "completed"),
            TransactionHistoryDto(id = "tx-2", nopol = "B 2222 BB", totalAmount = 75000.0, status = "completed"),
        )
        val vm = HistoryViewModel(repo)

        vm.loadHistory("ws-1")
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.filteredTransactions.size)
        assertEquals(125000.0, vm.uiState.value.totalRecordedAmount, 0.01)

        vm.updateSearchQuery("AB 1111")
        assertEquals(1, vm.uiState.value.filteredTransactions.size)
        assertEquals(50000.0, vm.uiState.value.totalRecordedAmount, 0.01)
    }

    @Test
    fun `unreadBadgeCount increments for newly completed transactions and resets when viewed`() = runTest {
        val repo = FakeHistoryRepository()
        val tx1 = TransactionHistoryDto(id = "tx-1", nopol = "AB 1111 AA", totalAmount = 50000.0, status = "completed")
        repo.transactionsByWorkshop["ws-1"] = listOf(tx1)
        val vm = HistoryViewModel(repo)

        // Baseline load saat aplikasi baru buka -> badge tetap 0 (bukan notifikasi baru)
        vm.loadHistory(workshopId = "ws-1", markAsViewed = false)
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.unreadBadgeCount)

        // Kasir menyelesaikan checkout baru -> badge naik 1
        vm.notifyNewCompletedTransaction()
        assertEquals(1, vm.uiState.value.unreadBadgeCount)

        // Refresh background menemukan tx-2 baru -> badge mencerminkan transaksi belum dilihat
        val tx2 = TransactionHistoryDto(id = "tx-2", nopol = "KT 6299 SZ", totalAmount = 120000.0, status = "completed")
        repo.transactionsByWorkshop["ws-1"] = listOf(tx2, tx1)
        vm.loadHistory(workshopId = "ws-1", forceRefresh = true, markAsViewed = false)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.unreadBadgeCount)

        // User membuka tab Riwayat -> badge langsung direset ke 0
        vm.markHistoryViewed()
        assertEquals(0, vm.uiState.value.unreadBadgeCount)
    }
}
