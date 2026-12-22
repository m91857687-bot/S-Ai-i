package com.sai.admin

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val AdminDarkColorScheme = darkColorScheme(
    primary = Color(0xFF0095FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E2747),
    onPrimaryContainer = Color(0xFFE6F4FF),
    secondary = Color(0xFF00C4FF),
    onSecondary = Color(0xFF041C2C),
    background = Color(0xFF090D14),
    onBackground = Color(0xFFF3F6FB),
    surface = Color(0xFF131924),
    onSurface = Color(0xFFF3F6FB),
    surfaceContainerLow = Color(0xFF0E1420),
    surfaceContainer = Color(0xFF131924),
    surfaceContainerHigh = Color(0xFF1B2332),
    surfaceVariant = Color(0xFF1B2332),
    onSurfaceVariant = Color(0xFF9BA7BC),
    outline = Color(0xFF39465E),
    outlineVariant = Color(0xFF283346),
    error = Color(0xFFFF6B6B),
    errorContainer = Color(0xFF3D1218),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val CairoFontFamily = FontFamily(Font(R.font.cairo))
private val DefaultTypography = Typography()
private val AdminTypography = Typography(
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = CairoFontFamily),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = CairoFontFamily, fontWeight = FontWeight.SemiBold),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = CairoFontFamily, fontWeight = FontWeight.SemiBold),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = CairoFontFamily, fontWeight = FontWeight.SemiBold),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = CairoFontFamily, lineHeight = 24.sp),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = CairoFontFamily, lineHeight = 21.sp),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = CairoFontFamily),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = CairoFontFamily, fontWeight = FontWeight.Medium),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = CairoFontFamily),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = CairoFontFamily)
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
                onDeleteUser = viewModel::deleteUserAccount,
                onClearFeedback = viewModel::clearFeedback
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
    onDeleteUser: (String) -> Unit,
    onClearFeedback: () -> Unit = {}
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = AdminDarkColorScheme,
            typography = AdminTypography
        ) {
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
                    onDeleteUser = onDeleteUser,
                    onClearFeedback = onClearFeedback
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
