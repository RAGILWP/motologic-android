package com.motologic.serviceflow.data.repository

import com.motologic.serviceflow.data.SupabaseClientProvider
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkshopDto
import com.motologic.serviceflow.data.model.WorkshopMemberDto
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class AuthenticatedUser(
    val id: String,
    val email: String,
)

sealed interface AuthSessionEvent {
    data object Initializing : AuthSessionEvent
    data class Authenticated(val user: AuthenticatedUser?) : AuthSessionEvent
    data class NotAuthenticated(val isSignOut: Boolean) : AuthSessionEvent
    data class RefreshFailure(val userEmail: String?) : AuthSessionEvent
}

interface SessionRepository {
    val isConfigured: Boolean
    fun observeSessionStatus(): Flow<AuthSessionEvent>
    fun getCurrentUser(): AuthenticatedUser?
    suspend fun signIn(email: String, password: String): AuthenticatedUser
    suspend fun signUp(
        email: String,
        password: String,
        ownerName: String,
        phone: String,
    )

    suspend fun registerNewWorkshop(
        workshopName: String,
        address: String,
        phone: String,
        ownerName: String,
    ): String

    suspend fun getWorkshopMembership(profileId: String): WorkshopMemberDto?
    suspend fun getWorkshopName(workshopId: String): String?
    suspend fun getActiveInventory(workshopId: String): List<InventoryItemDto>
    suspend fun signOutSafely()
}

class SupabaseSessionRepository : SessionRepository {

    override val isConfigured: Boolean
        get() = SupabaseClientProvider.isConfigured

    override fun observeSessionStatus(): Flow<AuthSessionEvent> {
        val client = SupabaseClientProvider.client
        return client.auth.sessionStatus.map { status ->
            when (status) {
                is SessionStatus.Initializing -> AuthSessionEvent.Initializing
                is SessionStatus.Authenticated -> {
                    val userInfo = status.session.user ?: client.auth.currentUserOrNull()
                    AuthSessionEvent.Authenticated(
                        user = userInfo?.let {
                            AuthenticatedUser(
                                id = it.id,
                                email = it.email ?: "Staff Bengkel",
                            )
                        }
                    )
                }
                is SessionStatus.NotAuthenticated -> AuthSessionEvent.NotAuthenticated(
                    isSignOut = status.isSignOut,
                )
                is SessionStatus.RefreshFailure -> AuthSessionEvent.RefreshFailure(
                    userEmail = client.auth.currentUserOrNull()?.email,
                )
            }
        }
    }

    override fun getCurrentUser(): AuthenticatedUser? {
        if (!isConfigured) return null
        val user = SupabaseClientProvider.client.auth.currentUserOrNull() ?: return null
        return AuthenticatedUser(
            id = user.id,
            email = user.email ?: "Staff Bengkel",
        )
    }

    override suspend fun signIn(email: String, password: String): AuthenticatedUser {
        val client = SupabaseClientProvider.client
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        val currentUser = client.auth.currentUserOrNull()
            ?: throw IllegalStateException("Sesi pengguna tidak ditemukan setelah login.")
        return AuthenticatedUser(
            id = currentUser.id,
            email = currentUser.email ?: email,
        )
    }

    override suspend fun signUp(
        email: String,
        password: String,
        ownerName: String,
        phone: String,
    ) {
        val client = SupabaseClientProvider.client
        client.auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = buildJsonObject {
                put("full_name", ownerName)
                put("phone", phone)
            }
        }
    }

    override suspend fun registerNewWorkshop(
        workshopName: String,
        address: String,
        phone: String,
        ownerName: String,
    ): String {
        val params = buildJsonObject {
            put("p_workshop_name", workshopName)
            put("p_address", address)
            put("p_phone", phone)
            put("p_owner_name", ownerName)
        }

        val result = SupabaseClientProvider.client.postgrest.rpc(
            function = "register_new_workshop",
            parameters = params,
        )

        val workshopId = runCatching { result.decodeAs<String>() }
            .getOrElse { result.data.trim().trim('"') }

        if (workshopId.isBlank()) {
            throw IllegalStateException("Server tidak mengembalikan ID bengkel baru.")
        }

        return workshopId
    }

    override suspend fun getWorkshopMembership(profileId: String): WorkshopMemberDto? {
        // Guardrail: kolom relasi user di public.workshop_members adalah profile_id
        return SupabaseClientProvider.client.from("workshop_members")
            .select(columns = Columns.list("workshop_id", "role")) {
                filter {
                    eq("profile_id", profileId)
                }
                limit(1)
            }
            .decodeList<WorkshopMemberDto>()
            .firstOrNull()
    }

    override suspend fun getWorkshopName(workshopId: String): String? {
        return runCatching {
            SupabaseClientProvider.client.from("workshops")
                .select(columns = Columns.list("id", "name")) {
                    filter {
                        eq("id", workshopId)
                    }
                    limit(1)
                }
                .decodeList<WorkshopDto>()
                .firstOrNull()
                ?.name
        }.getOrNull()
    }

    override suspend fun getActiveInventory(workshopId: String): List<InventoryItemDto> {
        val fullColumns = Columns.list(
            "id",
            "item_code",
            "name",
            "stock_quantity",
            "sell_price",
            "is_service",
            "is_active",
            "compatible_vehicle_types",
            "compatible_models",
            "description",
        )
        val compatOnlyColumns = Columns.list(
            "id",
            "item_code",
            "name",
            "stock_quantity",
            "sell_price",
            "is_service",
            "is_active",
            "compatible_vehicle_types",
            "compatible_models",
        )
        val legacyColumns = Columns.list(
            "id",
            "item_code",
            "name",
            "stock_quantity",
            "sell_price",
            "is_service",
            "is_active",
        )

        suspend fun queryWith(columns: Columns): List<InventoryItemDto> =
            SupabaseClientProvider.client.from("inventory_items")
                .select(columns = columns) {
                    filter {
                        eq("workshop_id", workshopId)
                        eq("is_active", true)
                    }
                    order(column = "name", order = Order.ASCENDING)
                }
                .decodeList<InventoryItemDto>()
                .toList()

        val candidates = listOf(fullColumns, compatOnlyColumns, legacyColumns)
        var lastError: Exception? = null
        for (cols in candidates) {
            try {
                return queryWith(cols)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.message.orEmpty().lowercase()
                val isMissingColumn = msg.contains("pgrst204") ||
                    msg.contains("42703") ||
                    msg.contains("schema cache") ||
                    msg.contains("column") ||
                    msg.contains("compatible_vehicle_types") ||
                    msg.contains("compatible_models") ||
                    msg.contains("description")
                if (!isMissingColumn) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gagal memuat daftar stok barang.")
    }

    override suspend fun signOutSafely() {
        if (!isConfigured) return
        val auth = SupabaseClientProvider.client.auth
        val globalSignOut = runCatching { auth.signOut(SignOutScope.GLOBAL) }
        if (globalSignOut.isFailure) {
            // Fallback offline: pastikan sesi & token lokal tetap 100% bersih
            runCatching { auth.signOut(SignOutScope.LOCAL) }
            runCatching { auth.clearSession() }
        }
    }
}
