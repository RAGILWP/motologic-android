package com.motologic.serviceflow.fake

import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkshopMemberDto
import com.motologic.serviceflow.data.repository.AuthSessionEvent
import com.motologic.serviceflow.data.repository.AuthenticatedUser
import com.motologic.serviceflow.data.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSessionRepository(
    override var isConfigured: Boolean = true,
    initialStatus: AuthSessionEvent = AuthSessionEvent.Initializing,
) : SessionRepository {

    val sessionFlow = MutableStateFlow(initialStatus)
    var activeUser: AuthenticatedUser? = null
    var membershipResult: WorkshopMemberDto? = null
    var workshopNameResult: String? = "Bengkel MotoLogic Test"
    var inventoryResult: List<InventoryItemDto> = emptyList()

    var signInError: Throwable? = null
    var membershipError: Throwable? = null
    var inventoryError: Throwable? = null

    var signOutCalls: Int = 0
        private set

    override fun observeSessionStatus(): Flow<AuthSessionEvent> = sessionFlow

    override fun getCurrentUser(): AuthenticatedUser? = activeUser

    override suspend fun signIn(email: String, password: String): AuthenticatedUser {
        signInError?.let { throw it }
        val user = activeUser ?: AuthenticatedUser(id = "user-1", email = email)
        activeUser = user
        return user
    }

    override suspend fun getWorkshopMembership(profileId: String): WorkshopMemberDto? {
        membershipError?.let { throw it }
        return membershipResult
    }

    override suspend fun getWorkshopName(workshopId: String): String? = workshopNameResult

    override suspend fun getActiveInventory(workshopId: String): List<InventoryItemDto> {
        inventoryError?.let { throw it }
        return inventoryResult.toList()
    }

    override suspend fun signOutSafely() {
        signOutCalls++
        activeUser = null
        sessionFlow.value = AuthSessionEvent.NotAuthenticated(isSignOut = true)
    }
}
