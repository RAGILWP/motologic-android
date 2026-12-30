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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun `unknown workshop role transitions to AccessDenied`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.Authenticated(
                AuthenticatedUser(id = "user-unknown", email = "weird@moto.com")
            ),
        ).apply {
            membershipResult = WorkshopMemberDto(workshopId = "ws-1", role = "super_invalid")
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

    @Test
    fun `registerWorkshop rejects blank fields short password and mismatched confirmation`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.NotAuthenticated(isSignOut = false),
        )
        val vm = SessionViewModel(repo)
        advanceUntilIdle()

        // Nama bengkel kosong
        vm.registerWorkshop(
            workshopName = "",
            ownerName = "Budi",
            address = "Sleman",
            phone = "081234567890",
            email = "owner@bengkel.id",
            password = "password123",
            confirmPassword = "password123",
        )
        assertTrue(requireNotNull(vm.registerUiState.value.errorMessage).contains("Nama bengkel"))
        assertEquals(0, repo.signUpCalls)

        // Password < 6 karakter
        vm.registerWorkshop(
            workshopName = "Bengkel Maju",
            ownerName = "Budi",
            address = "Sleman",
            phone = "081234567890",
            email = "owner@bengkel.id",
            password = "123",
            confirmPassword = "123",
        )
        assertTrue(requireNotNull(vm.registerUiState.value.errorMessage).contains("minimal"))
        assertEquals(0, repo.signUpCalls)

        // Konfirmasi password tidak cocok
        vm.registerWorkshop(
            workshopName = "Bengkel Maju",
            ownerName = "Budi",
            address = "Sleman",
            phone = "081234567890",
            email = "owner@bengkel.id",
            password = "password123",
            confirmPassword = "password999",
        )
        assertTrue(requireNotNull(vm.registerUiState.value.errorMessage).contains("Konfirmasi password"))
        assertEquals(0, repo.signUpCalls)
    }

    @Test
    fun `registerWorkshop succeeds and transitions directly to Authenticated Owner session`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.NotAuthenticated(isSignOut = false),
        ).apply {
            autoActivateSessionOnSignUp = true
            registeredWorkshopIdResult = "ws-owner-777"
        }
        val vm = SessionViewModel(repo)
        advanceUntilIdle()

        vm.registerWorkshop(
            workshopName = "Bengkel Jaya Abadi",
            ownerName = "Budi Santoso",
            address = "Jl. Magelang KM 5, Sleman",
            phone = "081234567890",
            email = "owner@jayaabadi.id",
            password = "password123",
            confirmPassword = "password123",
        )
        advanceUntilIdle()

        assertEquals(1, repo.signUpCalls)
        assertEquals(1, repo.recordedWorkshopRegistrations.size)
        val recorded = repo.recordedWorkshopRegistrations.first()
        assertEquals("Bengkel Jaya Abadi", recorded.workshopName)
        assertEquals("Budi Santoso", recorded.ownerName)
        assertEquals("Jl. Magelang KM 5, Sleman", recorded.address)
        assertEquals("081234567890", recorded.phone)

        assertNull(vm.registerUiState.value.errorMessage)
        assertFalse(vm.registerUiState.value.isSubmitting)

        val authState = vm.uiState.value as SessionUiState.Authenticated
        assertEquals("ws-owner-777", authState.workshopId)
        assertEquals("Bengkel Jaya Abadi", authState.workshopName)
        assertEquals(WorkshopRole.OWNER, authState.role)
    }

    @Test
    fun `registerWorkshop shows verification message when email confirmation is required`() = runTest {
        val repo = FakeSessionRepository(
            initialStatus = AuthSessionEvent.NotAuthenticated(isSignOut = false),
        ).apply {
            autoActivateSessionOnSignUp = false
        }
        val vm = SessionViewModel(repo)
        advanceUntilIdle()

        vm.registerWorkshop(
            workshopName = "Bengkel Mandiri",
            ownerName = "Andi Wijaya",
            address = "Yogyakarta",
            phone = "081298765432",
            email = "andi@mandiri.id",
            password = "password123",
            confirmPassword = "password123",
        )
        advanceUntilIdle()

        assertEquals(1, repo.signUpCalls)
        assertTrue(repo.recordedWorkshopRegistrations.isEmpty())
        assertFalse(vm.registerUiState.value.isSubmitting)
        assertNull(vm.registerUiState.value.errorMessage)
        val info = requireNotNull(vm.registerUiState.value.infoMessage)
        assertTrue(info.contains("verifikasi email", ignoreCase = true))
        assertTrue(info.contains("andi@mandiri.id"))
        assertTrue(vm.uiState.value is SessionUiState.Unauthenticated)
    }
}
