package com.motologic.serviceflow.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.motologic.serviceflow.ui.history.HistoryViewModel
import com.motologic.serviceflow.ui.inventory.InventoryViewModel
import com.motologic.serviceflow.ui.pos.PosViewModel
import com.motologic.serviceflow.ui.screens.AccessDeniedScreen
import com.motologic.serviceflow.ui.screens.LoginScreen
import com.motologic.serviceflow.ui.screens.MainScaffoldScreen
import com.motologic.serviceflow.ui.screens.RegisterWorkshopScreen
import com.motologic.serviceflow.ui.screens.SessionErrorScreen
import com.motologic.serviceflow.ui.session.SessionUiState
import com.motologic.serviceflow.ui.session.SessionViewModel
import com.motologic.serviceflow.ui.theme.Dimens
import com.motologic.serviceflow.ui.workorder.WorkOrderViewModel

private object Routes {
    const val LOADING = "loading"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val HOME = "home"
    const val ACCESS_DENIED = "access_denied"
    const val SESSION_ERROR = "session_error"
}

@Composable
fun MotoLogicNavGraph(
    sessionViewModel: SessionViewModel,
    inventoryViewModel: InventoryViewModel,
    posViewModel: PosViewModel,
    historyViewModel: HistoryViewModel,
    workOrderViewModel: WorkOrderViewModel,
) {
    val navController = rememberNavController()
    val uiState by sessionViewModel.uiState.collectAsStateWithLifecycle()
    val registerUiState by sessionViewModel.registerUiState.collectAsStateWithLifecycle()
    var lastAuthenticatedWorkshopId by remember { mutableStateOf<String?>(null) }

    val resetAllFeatureStates = {
        inventoryViewModel.resetAll()
        posViewModel.resetAll()
        historyViewModel.resetAll()
        workOrderViewModel.resetAll()
    }

    // Otomatis reset seluruh state Inventory, POS, Riwayat & Work Order setiap kali keluar dari Authenticated
    // atau ketika workshopId berubah (termasuk saat sesi expired dari server)
    val currentWorkshopId = (uiState as? SessionUiState.Authenticated)?.workshopId
    LaunchedEffect(currentWorkshopId) {
        if (currentWorkshopId == null || (lastAuthenticatedWorkshopId != null && lastAuthenticatedWorkshopId != currentWorkshopId)) {
            resetAllFeatureStates()
        }
        lastAuthenticatedWorkshopId = currentWorkshopId
    }

    val targetRoute = when (uiState) {
        is SessionUiState.Loading -> Routes.LOADING
        is SessionUiState.Unauthenticated -> Routes.LOGIN
        is SessionUiState.Error -> Routes.SESSION_ERROR
        is SessionUiState.AccessDenied -> Routes.ACCESS_DENIED
        is SessionUiState.Authenticated -> Routes.HOME
    }

    LaunchedEffect(targetRoute) {
        val currentRoute = navController.currentDestination?.route
        val isStayingOnRegister = targetRoute == Routes.LOGIN && currentRoute == Routes.REGISTER
        if (currentRoute != targetRoute && !isStayingOnRegister) {
            navController.navigate(targetRoute) {
                popUpTo(navController.graph.startDestinationId) {
                    inclusive = true
                }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.LOADING,
    ) {
        composable(Routes.LOADING) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(Dimens.smMd))
                        Text(
                            text = "Memeriksa sesi MotoLogic...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        composable(Routes.LOGIN) {
            val loginState = uiState as? SessionUiState.Unauthenticated
                ?: SessionUiState.Unauthenticated()

            LoginScreen(
                isSubmitting = loginState.isSubmitting,
                errorMessage = loginState.errorMessage,
                onLoginClick = { email, password ->
                    sessionViewModel.login(email, password)
                },
                onNavigateToRegister = {
                    sessionViewModel.clearRegisterMessages()
                    navController.navigate(Routes.REGISTER) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(Routes.REGISTER) {
            RegisterWorkshopScreen(
                uiState = registerUiState,
                onRegisterClick = { workshopName, ownerName, address, phone, email, password, confirmPassword ->
                    sessionViewModel.registerWorkshop(
                        workshopName = workshopName,
                        ownerName = ownerName,
                        address = address,
                        phone = phone,
                        email = email,
                        password = password,
                        confirmPassword = confirmPassword,
                    )
                },
                onInputChanged = sessionViewModel::clearRegisterMessages,
                onBackToLoginClick = {
                    sessionViewModel.clearRegisterMessages()
                    if (!navController.popBackStack()) {
                        navController.navigate(Routes.LOGIN) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }

        composable(Routes.SESSION_ERROR) {
            val errorState = uiState as? SessionUiState.Error
            if (errorState != null) {
                SessionErrorScreen(
                    userEmail = errorState.userEmail,
                    message = errorState.message,
                    isLoggingOut = errorState.isLoggingOut,
                    onRetryClick = { sessionViewModel.retrySession() },
                    onLogoutClick = {
                        resetAllFeatureStates()
                        sessionViewModel.logout()
                    },
                )
            }
        }

        composable(Routes.ACCESS_DENIED) {
            val deniedState = uiState as? SessionUiState.AccessDenied
            if (deniedState != null) {
                AccessDeniedScreen(
                    userEmail = deniedState.userEmail,
                    reason = deniedState.reason,
                    isLoggingOut = deniedState.isLoggingOut,
                    onLogoutClick = {
                        resetAllFeatureStates()
                        sessionViewModel.logout()
                    },
                )
            }
        }

        composable(Routes.HOME) {
            val authState = uiState as? SessionUiState.Authenticated
            if (authState != null) {
                MainScaffoldScreen(
                    sessionState = authState,
                    inventoryViewModel = inventoryViewModel,
                    posViewModel = posViewModel,
                    historyViewModel = historyViewModel,
                    workOrderViewModel = workOrderViewModel,
                    onRefreshInventory = { sessionViewModel.refreshInventory(force = true) },
                    onInventoryItemDeletedLocally = { itemId ->
                        sessionViewModel.removeInventoryItemLocally(itemId)
                    },
                    onLogoutClick = {
                        resetAllFeatureStates()
                        sessionViewModel.logout()
                    },
                )
            }
        }
    }
}
