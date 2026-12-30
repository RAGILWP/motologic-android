package com.motologic.serviceflow.fake

import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkshopMemberDto
import com.motologic.serviceflow.data.repository.AuthSessionEvent
import com.motologic.serviceflow.data.repository.AuthenticatedUser
import com.motologic.serviceflow.data.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

data class RecordedWorkshopRegistration(
    val workshopName: String,
    val address: String,
    val phone: String,
    val ownerName: String,
)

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
    var signUpError: Throwable? = null
    var registerWorkshopError: Throwable? = null
    var membershipError: Throwable? = null
    var inventoryError: Throwable? = null

    /**
     * Jika true, `signUp(...)` langsung mengaktifkan sesi user baru.
     * Jika false, mensimulasikan Supabase dengan konfirmasi email aktif (`getCurrentUser() == null`).
     */
    var autoActivateSessionOnSignUp: Boolean = true
    var registeredWorkshopIdResult: String = "ws-new-001"

    var signUpCalls: Int = 0
        private set
    val recordedWorkshopRegistrations = mutableListOf<RecordedWorkshopRegistration>()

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

    override suspend fun signUp(
        email: String,
        password: String,
        ownerName: String,
        phone: String,
    ) {
        signUpError?.let { throw it }
        signUpCalls++
        if (autoActivateSessionOnSignUp) {
            val createdUser = AuthenticatedUser(id = "owner-new-1", email = email)
            activeUser = createdUser
            sessionFlow.value = AuthSessionEvent.Authenticated(createdUser)
        } else {
            activeUser = null
        }
    }

    override suspend fun registerNewWorkshop(
        workshopName: String,
        address: String,
        phone: String,
        ownerName: String,
    ): String {
        registerWorkshopError?.let { throw it }
        recordedWorkshopRegistrations.add(
            RecordedWorkshopRegistration(
                workshopName = workshopName,
                address = address,
                phone = phone,
                ownerName = ownerName,
            )
        )
        membershipResult = WorkshopMemberDto(
            workshopId = registeredWorkshopIdResult,
            role = "owner",
        )
        workshopNameResult = workshopName
        return registeredWorkshopIdResult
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
