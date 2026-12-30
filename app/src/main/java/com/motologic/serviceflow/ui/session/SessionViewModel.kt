package com.motologic.serviceflow.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.motologic.serviceflow.data.model.InventoryItemDto
import com.motologic.serviceflow.data.model.WorkshopRole
import com.motologic.serviceflow.data.repository.AuthSessionEvent
import com.motologic.serviceflow.data.repository.SessionRepository
import com.motologic.serviceflow.data.repository.SupabaseSessionRepository
import com.motologic.serviceflow.data.util.ErrorMessageMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SessionUiState {
    data object Loading : SessionUiState

    data class Unauthenticated(
        val isSubmitting: Boolean = false,
        val errorMessage: String? = null,
    ) : SessionUiState

    data class Error(
        val userEmail: String? = null,
        val message: String,
        val isLoggingOut: Boolean = false,
    ) : SessionUiState

    data class AccessDenied(
        val userEmail: String,
        val reason: String,
        val isLoggingOut: Boolean = false,
    ) : SessionUiState

    data class Authenticated(
        val userId: String,
        val userEmail: String,
        val workshopId: String,
        val workshopName: String?,
        val role: WorkshopRole,
        val inventoryItems: List<InventoryItemDto> = emptyList(),
        val isInventoryLoading: Boolean = false,
        val inventoryError: String? = null,
        val isLoggingOut: Boolean = false,
    ) : SessionUiState
}

data class RegisterWorkshopUiState(
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class SessionViewModel(
    private val repository: SessionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SessionUiState>(SessionUiState.Loading)
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    private val _registerUiState = MutableStateFlow(RegisterWorkshopUiState())
    val registerUiState: StateFlow<RegisterWorkshopUiState> = _registerUiState.asStateFlow()

    private var loginJob: Job? = null
    private var registerJob: Job? = null
    private var resolveContextJob: Job? = null
    private var inventoryJob: Job? = null
    private var logoutJob: Job? = null

    // Mencegah observer sessionStatus memicu AccessDenied sebelum RPC register_new_workshop selesai
    private var isRegisteringWorkshop: Boolean = false

    init {
        observeSessionStatus()
    }

    private fun observeSessionStatus() {
        if (!repository.isConfigured) {
            _uiState.value = SessionUiState.Unauthenticated(
                errorMessage = "Konfigurasi SUPABASE_URL / SUPABASE_ANON_KEY belum tersedia di local.properties."
            )
            return
        }

        viewModelScope.launch {
            try {
                repository.observeSessionStatus().collect { status ->
                    when (status) {
                        is AuthSessionEvent.Initializing -> {
                            if (_uiState.value !is SessionUiState.Authenticated && !isRegisteringWorkshop) {
                                _uiState.value = SessionUiState.Loading
                            }
                        }

                        is AuthSessionEvent.Authenticated -> {
                            if (isRegisteringWorkshop) return@collect

                            val user = status.user
                            if (user == null) {
                                cancelActiveWorkJobs()
                                _uiState.value = SessionUiState.Unauthenticated(
                                    errorMessage = "Sesi pengguna tidak valid. Silakan login kembali."
                                )
                                return@collect
                            }

                            val current = _uiState.value
                            val alreadyResolvedSameUser =
                                current is SessionUiState.Authenticated && current.userId == user.id
                            if (!alreadyResolvedSameUser) {
                                startResolveWorkshopContext(
                                    userId = user.id,
                                    userEmail = user.email,
                                )
                            }
                        }

                        is AuthSessionEvent.NotAuthenticated -> {
                            if (isRegisteringWorkshop) return@collect
                            cancelActiveWorkJobs()
                            val current = _uiState.value
                            // Jangan timpa pesan error login yang baru saja ditampilkan
                            if (current !is SessionUiState.Unauthenticated || current.isSubmitting) {
                                _uiState.value = SessionUiState.Unauthenticated(
                                    errorMessage = if (current is SessionUiState.Authenticated && !status.isSignOut) {
                                        "Sesi Anda telah berakhir. Silakan login kembali."
                                    } else {
                                        null
                                    }
                                )
                            }
                        }

                        is AuthSessionEvent.RefreshFailure -> {
                            val current = _uiState.value
                            if (current is SessionUiState.Loading) {
                                _uiState.value = SessionUiState.Error(
                                    userEmail = status.userEmail,
                                    message = "Gagal menyegarkan sesi login. Periksa koneksi internet Anda lalu coba lagi.",
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = SessionUiState.Error(
                    message = ErrorMessageMapper.map(
                        error = e,
                        fallback = "Gagal memantau status sesi. Silakan coba lagi.",
                    )
                )
            }
        }
    }

    fun clearRegisterMessages() {
        _registerUiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun retrySession() {
        if (!repository.isConfigured) {
            _uiState.value = SessionUiState.Unauthenticated(
                errorMessage = "Konfigurasi SUPABASE_URL / SUPABASE_ANON_KEY belum tersedia."
            )
            return
        }

        val user = repository.getCurrentUser()
        if (user == null) {
            _uiState.value = SessionUiState.Unauthenticated()
        } else {
            startResolveWorkshopContext(
                userId = user.id,
                userEmail = user.email,
            )
        }
    }

    fun login(email: String, password: String) {
        if (loginJob?.isActive == true) return
        val currentState = _uiState.value
        if (currentState is SessionUiState.Unauthenticated && currentState.isSubmitting) return

        val trimmedEmail = email.trim()
        if (trimmedEmail.isBlank() || password.isBlank()) {
            _uiState.value = SessionUiState.Unauthenticated(
                errorMessage = "Email dan password wajib diisi."
            )
            return
        }

        if (!repository.isConfigured) {
            _uiState.value = SessionUiState.Unauthenticated(
                errorMessage = "Konfigurasi SUPABASE_URL / SUPABASE_ANON_KEY belum tersedia."
            )
            return
        }

        // Set submitting secara sinkron sebelum meluncurkan coroutine
        _uiState.value = SessionUiState.Unauthenticated(isSubmitting = true, errorMessage = null)

        loginJob = viewModelScope.launch {
            try {
                val authenticatedUser = repository.signIn(
                    email = trimmedEmail,
                    password = password,
                )

                startResolveWorkshopContext(
                    userId = authenticatedUser.id,
                    userEmail = authenticatedUser.email,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = SessionUiState.Unauthenticated(
                    isSubmitting = false,
                    errorMessage = ErrorMessageMapper.map(
                        error = e,
                        fallback = "Login gagal. Periksa email dan password Anda.",
                    ),
                )
            }
        }
    }

    fun registerWorkshop(
        workshopName: String,
        ownerName: String,
        address: String,
        phone: String,
        email: String,
        password: String,
        confirmPassword: String,
    ) {
        if (registerJob?.isActive == true || _registerUiState.value.isSubmitting) return

        val trimmedWorkshop = workshopName.trim()
        val trimmedOwner = ownerName.trim()
        val trimmedAddress = address.trim()
        val trimmedPhone = phone.trim()
        val trimmedEmail = email.trim()

        val validationError = validateRegisterInput(
            workshopName = trimmedWorkshop,
            ownerName = trimmedOwner,
            phone = trimmedPhone,
            email = trimmedEmail,
            password = password,
            confirmPassword = confirmPassword,
        )
        if (validationError != null) {
            _registerUiState.value = RegisterWorkshopUiState(errorMessage = validationError)
            return
        }

        if (!repository.isConfigured) {
            _registerUiState.value = RegisterWorkshopUiState(
                errorMessage = "Konfigurasi SUPABASE_URL / SUPABASE_ANON_KEY belum tersedia."
            )
            return
        }

        isRegisteringWorkshop = true
        _registerUiState.value = RegisterWorkshopUiState(isSubmitting = true)

        registerJob = viewModelScope.launch {
            try {
                repository.signUp(
                    email = trimmedEmail,
                    password = password,
                    ownerName = trimmedOwner,
                    phone = trimmedPhone,
                )

                val currentUser = repository.getCurrentUser()
                if (currentUser == null) {
                    // Supabase mengaktifkan konfirmasi email: sesi belum aktif setelah signUp
                    isRegisteringWorkshop = false
                    _registerUiState.value = RegisterWorkshopUiState(
                        isSubmitting = false,
                        infoMessage = "Pendaftaran akun untuk $trimmedEmail berhasil! Silakan verifikasi email Anda terlebih dahulu, lalu kembali ke halaman Masuk.",
                    )
                    return@launch
                }

                repository.registerNewWorkshop(
                    workshopName = trimmedWorkshop,
                    address = trimmedAddress,
                    phone = trimmedPhone,
                    ownerName = trimmedOwner,
                )

                isRegisteringWorkshop = false
                _registerUiState.value = RegisterWorkshopUiState(isSubmitting = false)

                startResolveWorkshopContext(
                    userId = currentUser.id,
                    userEmail = currentUser.email,
                )
            } catch (e: CancellationException) {
                isRegisteringWorkshop = false
                throw e
            } catch (e: Exception) {
                isRegisteringWorkshop = false
                _registerUiState.value = RegisterWorkshopUiState(
                    isSubmitting = false,
                    errorMessage = ErrorMessageMapper.map(
                        error = e,
                        fallback = "Gagal mendaftarkan bengkel baru. Silakan periksa data Anda lalu coba lagi.",
                    ),
                )
            }
        }
    }

    private fun startResolveWorkshopContext(userId: String, userEmail: String) {
        resolveContextJob?.cancel()
        inventoryJob?.cancel()

        _uiState.value = SessionUiState.Loading

        resolveContextJob = viewModelScope.launch {
            try {
                val membership = repository.getWorkshopMembership(profileId = userId)
                if (membership == null) {
                    _uiState.value = SessionUiState.AccessDenied(
                        userEmail = userEmail,
                        reason = "Akun Anda belum terdaftar sebagai anggota bengkel mana pun di MotoLogic. Silakan hubungi Owner bengkel.",
                    )
                    return@launch
                }

                val role = WorkshopRole.fromDbValue(membership.role)
                if (role == null) {
                    _uiState.value = SessionUiState.AccessDenied(
                        userEmail = userEmail,
                        reason = "Role akun ('${membership.role}') tidak dikenali oleh sistem. Hubungi Owner bengkel.",
                    )
                    return@launch
                }

                val workshopName = repository.getWorkshopName(workshopId = membership.workshopId)

                _uiState.value = SessionUiState.Authenticated(
                    userId = userId,
                    userEmail = userEmail,
                    workshopId = membership.workshopId,
                    workshopName = workshopName,
                    role = role,
                    isInventoryLoading = true,
                )

                startLoadInventory(membership.workshopId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (ErrorMessageMapper.isAuthExpiredError(e)) {
                    repository.signOutSafely()
                    _uiState.value = SessionUiState.Unauthenticated(
                        errorMessage = "Sesi Anda telah berakhir. Silakan login kembali."
                    )
                } else {
                    // Pisahkan error jaringan/server ke SessionUiState.Error (dengan tombol Coba Lagi)
                    _uiState.value = SessionUiState.Error(
                        userEmail = userEmail,
                        message = ErrorMessageMapper.map(
                            error = e,
                            fallback = "Gagal memuat data keanggotaan bengkel. Silakan coba lagi.",
                        ),
                    )
                }
            }
        }
    }

    fun refreshInventory(force: Boolean = false) {
        val current = _uiState.value as? SessionUiState.Authenticated ?: return
        if (!force && (inventoryJob?.isActive == true || current.isInventoryLoading)) return

        _uiState.value = current.copy(isInventoryLoading = true, inventoryError = null)
        startLoadInventory(current.workshopId)
    }

    fun removeInventoryItemLocally(itemId: String) {
        val current = _uiState.value as? SessionUiState.Authenticated ?: return
        _uiState.value = current.copy(
            inventoryItems = current.inventoryItems.filterNot { it.id == itemId },
        )
    }

    private fun startLoadInventory(workshopId: String) {
        inventoryJob?.cancel()
        inventoryJob = viewModelScope.launch {
            try {
                val items = repository.getActiveInventory(workshopId = workshopId)

                // Validasi kesesuaian workshopId sebelum emit agar data bengkel lama tidak menimpa bengkel baru
                val latest = _uiState.value as? SessionUiState.Authenticated ?: return@launch
                if (latest.workshopId != workshopId) return@launch

                _uiState.value = latest.copy(
                    inventoryItems = items,
                    isInventoryLoading = false,
                    inventoryError = null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = _uiState.value as? SessionUiState.Authenticated ?: return@launch
                if (latest.workshopId != workshopId) return@launch

                _uiState.value = latest.copy(
                    isInventoryLoading = false,
                    inventoryError = ErrorMessageMapper.map(
                        error = e,
                        fallback = "Gagal memuat daftar stok barang. Silakan coba lagi.",
                    ),
                )
            }
        }
    }

    fun logout() {
        if (logoutJob?.isActive == true) return

        cancelActiveWorkJobs()
        _registerUiState.value = RegisterWorkshopUiState()

        when (val current = _uiState.value) {
            is SessionUiState.Authenticated -> {
                _uiState.value = current.copy(isLoggingOut = true)
            }
            is SessionUiState.AccessDenied -> {
                _uiState.value = current.copy(isLoggingOut = true)
            }
            is SessionUiState.Error -> {
                _uiState.value = current.copy(isLoggingOut = true)
            }
            else -> Unit
        }

        logoutJob = viewModelScope.launch {
            repository.signOutSafely()
            _uiState.value = SessionUiState.Unauthenticated()
        }
    }

    private fun cancelActiveWorkJobs() {
        isRegisteringWorkshop = false
        loginJob?.cancel()
        loginJob = null
        registerJob?.cancel()
        registerJob = null
        resolveContextJob?.cancel()
        resolveContextJob = null
        inventoryJob?.cancel()
        inventoryJob = null
    }

    companion object {
        private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
        private val PHONE_REGEX = Regex("^[0-9+\\-\\s]{8,20}$")

        fun validateRegisterInput(
            workshopName: String,
            ownerName: String,
            phone: String,
            email: String,
            password: String,
            confirmPassword: String,
        ): String? = when {
            workshopName.length < 2 -> "Nama bengkel wajib diisi (minimal 2 karakter)."
            ownerName.length < 2 -> "Nama pemilik wajib diisi (minimal 2 karakter)."
            phone.isNotBlank() && !PHONE_REGEX.matches(phone) ->
                "Format nomor WhatsApp tidak valid (8–20 digit)."
            email.isBlank() -> "Email wajib diisi."
            !EMAIL_REGEX.matches(email) -> "Format email tidak valid."
            password.length < 6 -> "Password minimal terdiri dari 6 karakter."
            password != confirmPassword -> "Konfirmasi password tidak cocok."
            else -> null
        }

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SessionViewModel(SupabaseSessionRepository())
            }
        }
    }
}
