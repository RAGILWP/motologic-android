package com.motologic.serviceflow.ui.session

import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkshopMemberDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.repository.AuthSessionEvent
import com.motologic.serviceflow.data.repository.AuthenticatedUser
import com.motologic.serviceflow.fake.FakeSessionRepository
import com.motologic.serviceflow.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `authenticated member transitions to Authenticated and loads inventory`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.Authenticated(
                AuthenticatedUser(id = "user-1", email = "owner@moto.com")
            ),
        ).apply {
            membershipResult = WorkshopMemberDto(workshopId = "ws-1", role = "owner")
            workshopNameResult = "Bengkel Jaya"
            inventoryResult = listOf(
                InventoryItemDto(id = "item-1", itemCode = "OLI-1", name = "Oli", stockQuantity = 8, sellPrice = 45000.0)
            )
        }

        val vm = SessionViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value as SessionUiState.Authenticated
        assertEquals("ws-1", state.workshopId)
        assertEquals("Bengkel Jaya", state.workshopName)
        assertEquals(WorkshopRole.OWNER, state.role)
        assertEquals(1, state.inventoryItems.size)
    }

    @Test
    fun `authenticated user without workshop membership transitions to AccessDenied`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.Authenticated(
                AuthenticatedUser(id = "user-2", email = "stranger@moto.com")
            ),
        ).apply {
            membershipResult = null
        }

        val vm = SessionViewModel(repo)
        advanceUntilIdle()

        assertTrue(vm.uiState.value is SessionUiState.AccessDenied)
    }

    @Test
    fun `network error resolving membership transitions to SessionUiState Error and logout resets to Unauthenticated`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.Authenticated(
                AuthenticatedUser(id = "user-3", email = "kasir@moto.com")
            ),
        ).apply {
            membershipError = UnknownHostException("offline")
        }

        val vm = SessionViewModel(repo)
        advanceUntilIdle()

        val errorState = vm.uiState.value as SessionUiState.Error
        assertTrue(errorState.message.contains("Periksa koneksi internet"))

        vm.logout()
        advanceUntilIdle()

        assertEquals(1, repo.signOutCalls)
        assertTrue(vm.uiState.value is SessionUiState.Unauthenticated)
    }
}
