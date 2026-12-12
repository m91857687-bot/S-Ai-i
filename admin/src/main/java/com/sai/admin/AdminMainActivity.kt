package com.sai.admin

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val AdminDarkColorScheme = darkColorScheme(
    primary = Color(0xFF0095FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E2747),
    onPrimaryContainer = Color(0xFFE6F4FF),
    background = Color(0xFF090D14),
    onBackground = Color(0xFFF3F6FB),
    surface = Color(0xFF131924),
    onSurface = Color(0xFFF3F6FB),
    surfaceVariant = Color(0xFF1B2332),
    onSurfaceVariant = Color(0xFF9BA7BC),
    outlineVariant = Color(0xFF283346)
)

class AdminMainActivity : ComponentActivity() {
    private val viewModel: AdminViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent?.let(viewModel::handleDeepLink)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            AdminAppRoot(
                uiState = uiState,
                onSignInGoogle = viewModel::signInWithGoogle,
                onSaveGatewayUrl = viewModel::saveGatewayUrl,
                onSignOut = viewModel::signOut,
                onSelectTab = viewModel::selectTab,
                onRefresh = viewModel::refreshOverview,
                onAddWorker = viewModel::addWorker,
                onTestWorker = viewModel::testWorkerHealth,
                onDeleteWorker = viewModel::deleteWorker,
                onUpdateDistribution = viewModel::updateDistribution,
                onSearchUsers = viewModel::updateUserSearch,
                onAssignUserEcosystem = viewModel::assignUserEcosystem,
                onDeleteUser = viewModel::deleteUserAccount
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleDeepLink(intent)
    }
}

@Composable
fun AdminAppRoot(
    uiState: AdminUiState,
    onSignInGoogle: () -> Unit,
    onSaveGatewayUrl: (String) -> Boolean,
    onSignOut: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onRefresh: () -> Unit,
    onAddWorker: (name: String, url: String, ecosystemId: Int, maxUsers: Int, notes: String) -> Unit,
    onTestWorker: (String) -> Unit,
    onDeleteWorker: (String) -> Unit,
    onUpdateDistribution: (mode: DistributionRoutingMode, maxUsers: Int, ecoCount: Int) -> Unit,
    onSearchUsers: (String) -> Unit,
    onAssignUserEcosystem: (userId: String, ecosystemId: Int) -> Unit,
    onDeleteUser: (String) -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = AdminDarkColorScheme) {
            when (val auth = uiState.authState) {
                is AdminAuthState.AuthenticatedOwner -> AdminDashboardScreen(
                    uiState = uiState,
                    ownerEmail = auth.email,
                    onSelectTab = onSelectTab,
                    onRefresh = onRefresh,
                    onSignOut = onSignOut,
                    onSaveGatewayUrl = onSaveGatewayUrl,
                    onAddWorker = onAddWorker,
                    onTestWorker = onTestWorker,
                    onDeleteWorker = onDeleteWorker,
                    onUpdateDistribution = onUpdateDistribution,
                    onSearchUsers = onSearchUsers,
                    onAssignUserEcosystem = onAssignUserEcosystem,
                    onDeleteUser = onDeleteUser
                )
                else -> AdminLoginScreen(
                    uiState = uiState,
                    onSignInGoogle = onSignInGoogle,
                    onSaveGatewayUrl = onSaveGatewayUrl,
                    onRetrySignOut = onSignOut
                )
            }
        }
    }
}
