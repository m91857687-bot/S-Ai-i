package com.sai.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.material3.Typography
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sai.app.core.config.SupabaseConfig
import com.sai.app.core.ui.ElectricBluePalette
import com.sai.app.core.ui.interactivePressScale
import com.sai.app.data.auth.SupabaseProvider
import com.sai.app.data.local.SavedConversation
import com.sai.app.domain.auth.AuthSessionState
import com.sai.app.feature.auth.AuthLoadingScreen
import com.sai.app.feature.auth.AuthUiState
import com.sai.app.feature.auth.AuthViewModel
import com.sai.app.feature.auth.LoginScreen
import com.sai.app.feature.chat.ChatScreen
import com.sai.app.feature.chat.ChatViewModel
import com.sai.app.feature.settings.SettingsScreen
import com.sai.app.feature.settings.SettingsStore
import com.sai.app.feature.settings.UserSettings
import io.github.jan.supabase.auth.handleDeeplinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal)
)

private val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal)
)

private fun saiTypography(fontFamily: FontFamily): Typography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        headlineSmall = headlineSmall.copy(
            fontFamily = fontFamily,
            lineHeight = 32.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        bodyLarge = bodyLarge.copy(
            fontFamily = fontFamily,
            fontSize = 16.sp,
            lineHeight = 25.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        bodyMedium = bodyMedium.copy(
            fontFamily = fontFamily,
            fontSize = 15.sp,
            lineHeight = 23.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        bodySmall = bodySmall.copy(
            fontFamily = fontFamily,
            lineHeight = 20.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        titleLarge = titleLarge.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        titleMedium = titleMedium.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        titleSmall = titleSmall.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        labelLarge = labelLarge.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        labelMedium = labelMedium.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        labelSmall = labelSmall.copy(
            fontFamily = fontFamily,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
    )
}

private val SAIDarkColorScheme = darkColorScheme(
    primary = Color(0xFF0095FF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0E2747),
    onPrimaryContainer = Color(0xFFE6F4FF),
    secondary = Color(0xFF00D1FF),
    onSecondary = Color(0xFF00202C),
    background = Color(0xFF090D14),
    onBackground = Color(0xFFF3F6FB),
    surface = Color(0xFF131924),
    onSurface = Color(0xFFF3F6FB),
    surfaceVariant = Color(0xFF1B2332),
    onSurfaceVariant = Color(0xFFA0AEC2),
    surfaceContainerLow = Color(0xFF0F141E),
    surfaceContainer = Color(0xFF151C28),
    surfaceContainerHigh = Color(0xFF1D2535),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF283244),
    error = Color(0xFFFF6B72),
    onError = Color(0xFF3D0009),
    errorContainer = Color(0xFF4F1219),
    onErrorContainer = Color(0xFFFFDADF)
)

private val SAILightColorScheme = lightColorScheme(
    primary = Color(0xFF006BE6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEDFF),
    onPrimaryContainer = Color(0xFF062144),
    secondary = Color(0xFF0077C2),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F8FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEAF0F7),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = Color(0xFFF1F5FA),
    surfaceContainerHigh = Color(0xFFE8EEF6),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFD32F2F),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE5E7),
    onErrorContainer = Color(0xFF5F0A10)
)

class MainActivity : ComponentActivity() {
    private val authViewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingAuthIntent(intent)

        setContent {
            val settingsStore = remember(applicationContext) { SettingsStore(applicationContext) }
            val userSettings by settingsStore.settings.collectAsState(initial = UserSettings())
            SAITheme(
                themeMode = userSettings.theme,
                languageMode = userSettings.language
            ) {
                val authState by authViewModel.uiState.collectAsStateWithLifecycle()
                SAIRoot(
                    authState = authState,
                    onGoogleSignIn = authViewModel::startGoogleSignIn,
                    onRetryRefresh = authViewModel::retrySessionRefresh,
                    onSignOut = authViewModel::signOut,
                    languageMode = userSettings.language,
                    onDeleteAccount = { onResult ->
                        authViewModel.deleteAccount(
                            clearLocalStorage = {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    com.sai.app.data.local.ChatLocalStore(applicationContext).clearAll()
                                    java.io.File(applicationContext.filesDir, "sai_media").deleteRecursively()
                                    java.io.File(applicationContext.filesDir, "sai_files").deleteRecursively()
                                    java.io.File(applicationContext.cacheDir, "shared_media").deleteRecursively()
                                    java.io.File(applicationContext.filesDir, "ai_content_reports.log").delete()
                                }
                                settingsStore.setTheme("system")
                                settingsStore.setLanguage("system")
                            },
                            onResult = onResult
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAuthIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (authViewModel.uiState.value.awaitingOAuthCallback && !isAuthCallbackIntent(intent)) {
            lifecycleScope.launch {
                delay(750)
                authViewModel.onAppResumedWithoutCallback()
            }
        }
    }

    private fun isAuthCallbackIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        return uri.scheme == "sai" && uri.host == "auth"
    }

    private fun handleIncomingAuthIntent(intent: Intent?) {
        val uri = intent?.data
        if (uri != null && uri.scheme == "sai" && uri.host == "auth") {
            val oauthError = extractOAuthError(uri)
            if (oauthError != null) {
                val (code, desc) = oauthError
                authViewModel.onOAuthDeepLinkError(
                    isCancelled = code.equals("access_denied", ignoreCase = true),
                    description = desc
                )
                return
            }
            if (SupabaseConfig.isConfigured) {
                runCatching { SupabaseProvider.client.handleDeeplinks(intent) }
                    .onFailure { err ->
                        authViewModel.onOAuthDeepLinkError(
                            isCancelled = false,
                            description = err.message
                        )
                    }
            }
        }
    }

    private fun extractOAuthError(uri: Uri): Pair<String, String?>? {
        val queryError = uri.getQueryParameter("error")
        if (!queryError.isNullOrBlank()) {
            return queryError to uri.getQueryParameter("error_description")
        }
        val fragment = uri.fragment.orEmpty()
        if (fragment.contains("error=")) {
            val params = fragment.split('&').mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else Uri.decode(part.substring(0, idx)) to Uri.decode(part.substring(idx + 1))
            }.toMap()
            val err = params["error"]
            if (!err.isNullOrBlank()) {
                return err to params["error_description"]
            }
        }
        return null
    }
}

@Composable
fun SAITheme(
    themeMode: String = "dark",
    languageMode: String = "system",
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val localizedContext = remember(baseContext, baseConfig, languageMode) {
        createLocalizedContext(baseContext, baseConfig, languageMode)
    }
    val targetLayoutDirection = when (languageMode) {
        "ar" -> LayoutDirection.Rtl
        "en", "es", "zh", "pt" -> LayoutDirection.Ltr
        else -> LocalLayoutDirection.current
    }

    val effectiveLang = when (languageMode) {
        "ar", "en", "es", "zh", "pt" -> languageMode
        else -> Locale.getDefault().language.lowercase()
    }
    val typography = remember(effectiveLang) {
        saiTypography(if (effectiveLang == "ar") CairoFontFamily else PlusJakartaFontFamily)
    }

    CompositionLocalProvider(
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalResources provides localizedContext.resources,
        LocalLayoutDirection provides targetLayoutDirection
    ) {
        MaterialTheme(
            colorScheme = if (useDark) SAIDarkColorScheme else SAILightColorScheme,
            typography = typography,
            content = content
        )
    }
}

private fun createLocalizedContext(
    context: Context,
    baseConfig: Configuration,
    languageMode: String
): Context {
    if (languageMode !in setOf("ar", "en", "es", "zh", "pt")) return context
    val locale = Locale.forLanguageTag(languageMode)
    val config = Configuration(baseConfig).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return context.createConfigurationContext(config)
}

@Composable
fun SAIRoot(
    authState: AuthUiState,
    onGoogleSignIn: () -> Unit,
    onRetryRefresh: () -> Unit,
    onSignOut: () -> Unit,
    chatViewModel: ChatViewModel? = null,
    languageMode: String = "system",
    onDeleteAccount: ((onResult: (Result<Unit>) -> Unit) -> Unit)? = null
) {
    AnimatedContent(
        targetState = authState.sessionState,
        contentKey = { it::class },
        transitionSpec = {
            (fadeIn(tween(240)) + scaleIn(initialScale = 0.985f, animationSpec = tween(260)))
                .togetherWith(fadeOut(tween(180)))
        },
        label = "sai_root_session"
    ) { session ->
        when (session) {
            is AuthSessionState.Initializing -> AuthLoadingScreen()
            is AuthSessionState.Authenticated -> SAIAuthenticatedApp(
                authenticatedUser = session,
                onSignOut = onSignOut,
                languageMode = languageMode,
                onDeleteAccount = onDeleteAccount,
                providedChatViewModel = chatViewModel
            )
            is AuthSessionState.Unauthenticated,
            is AuthSessionState.RefreshError -> LoginScreen(
                uiState = authState,
                onGoogleSignIn = onGoogleSignIn,
                onRetryRefresh = onRetryRefresh
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SAIAuthenticatedApp(
    authenticatedUser: AuthSessionState.Authenticated,
    onSignOut: () -> Unit,
    languageMode: String = "system",
    onDeleteAccount: ((onResult: (Result<Unit>) -> Unit) -> Unit)? = null,
    providedChatViewModel: ChatViewModel? = null
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var showSettings by remember { mutableStateOf(false) }
    var showCapabilitiesSheet by remember { mutableStateOf(false) }
    val chatViewModel: ChatViewModel = providedChatViewModel ?: viewModel()
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val effectiveVoiceLanguageHint = remember(languageMode) {
        when (languageMode) {
            "ar", "en", "es", "zh", "pt" -> languageMode
            else -> Locale.getDefault().language.takeIf { it.isNotBlank() }?.substringBefore('-')?.lowercase()
        }
    }

    if (drawerState.isOpen) {
        BackHandler { scope.launch { drawerState.close() } }
    } else if (showSettings) {
        BackHandler { showSettings = false }
    }

    if (showCapabilitiesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCapabilitiesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("chat_capabilities_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.chat_capabilities_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.chat_capabilities_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.chat_tool_create_image), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(stringResource(R.string.chat_tool_create_image_desc)) },
                    leadingContent = { Icon(Icons.Default.Palette, contentDescription = null, tint = ElectricBluePalette.ElectricBlue) }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.chat_tool_understand_photo), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(stringResource(R.string.chat_tool_understand_photo_desc)) },
                    leadingContent = { Icon(Icons.Default.Image, contentDescription = null, tint = ElectricBluePalette.ElectricBlue) }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.chat_tool_attach_file), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(stringResource(R.string.chat_tool_attach_file_desc)) },
                    leadingContent = { Icon(Icons.Default.Folder, contentDescription = null, tint = ElectricBluePalette.ElectricBlue) }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.chat_tool_web_search), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(stringResource(R.string.chat_capability_web_search_desc)) },
                    leadingContent = { Icon(Icons.Default.Language, contentDescription = null, tint = ElectricBluePalette.ElectricBlue) }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.chat_voice_record), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(stringResource(R.string.chat_capability_voice_desc)) },
                    leadingContent = { Icon(Icons.Default.Mic, contentDescription = null, tint = ElectricBluePalette.ElectricBlue) }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showCapabilitiesSheet = false
                            chatViewModel.startNewChat()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_new_chat))
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showCapabilitiesSheet = false
                            showSettings = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_settings))
                    }
                }
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showSettings,
        drawerContent = {
            SAIDrawerContent(
                user = authenticatedUser,
                savedConversations = chatState.savedConversations,
                activeConversationId = chatState.activeConversationId,
                onSelectChat = {
                    showSettings = false
                    scope.launch { drawerState.close() }
                },
                onNewChat = {
                    showSettings = false
                    chatViewModel.startNewChat()
                    scope.launch { drawerState.close() }
                },
                onOpenConversation = { id ->
                    showSettings = false
                    chatViewModel.openConversation(id)
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = { id ->
                    chatViewModel.deleteConversation(id)
                },
                onOpenSettings = {
                    showSettings = true
                    scope.launch { drawerState.close() }
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    onSignOut()
                }
            )
        }
    ) {
        AnimatedContent(
            targetState = showSettings,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(tween(200)) { -it / 5 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { -it / 3 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(180)))
                }
            },
            label = "auth_screen_switch"
        ) { inSettings ->
            if (inSettings) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("authenticated_app"),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        SettingsScreen(
                            onBack = { showSettings = false },
                            userDisplayName = authenticatedUser.displayName,
                            userEmail = authenticatedUser.email,
                            onClearChat = { chatViewModel.clearAllHistory() },
                            onDeleteAccount = onDeleteAccount?.let { deleteFn ->
                                { onResult ->
                                    deleteFn { result ->
                                        if (result.isSuccess) {
                                            chatViewModel.clearAllHistory()
                                        }
                                        onResult(result)
                                    }
                                }
                            }
                        )
                    }
                }
            } else {
                Scaffold(
                    modifier = Modifier.testTag("authenticated_app"),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.systemBars.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    ),
                    topBar = {
                        CenterAlignedTopAppBar(
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            title = {
                                val badgeInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier.testTag("chat_model_badge")
                                ) {
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showCapabilitiesSheet = true
                                        },
                                        interactionSource = badgeInteraction,
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            ElectricBluePalette.ElectricBlue.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .interactivePressScale(badgeInteraction)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(ElectricBluePalette.adaptiveAccent())
                                            )
                                            Text(
                                                text = stringResource(R.string.chat_model_badge),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        scope.launch {
                                            if (drawerState.isOpen) drawerState.close() else drawerState.open()
                                        }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("account_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = stringResource(R.string.action_account)
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        chatViewModel.startNewChat()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("new_chat_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddComment,
                                        contentDescription = stringResource(R.string.action_new_chat)
                                    )
                                }
                            }
                        )
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        ChatScreen(
                            uiState = chatState,
                            onSend = chatViewModel::send,
                            onRetry = chatViewModel::retryLastMessage,
                            onDismissError = chatViewModel::dismissError,
                            onSendWithImage = chatViewModel::sendWithImage,
                            onAddAttachments = chatViewModel::addAttachments,
                            onAddDocuments = chatViewModel::addDocumentAttachments,
                            onRetryAttachment = chatViewModel::retryAttachment,
                            onRemoveAttachment = chatViewModel::removeAttachment,
                            onSendSmart = chatViewModel::sendSmart,
                            onSendWithModes = chatViewModel::sendSmartWithOptions,
                            onCancelGeneration = chatViewModel::cancelGeneration,
                            onRegenerateResponse = chatViewModel::regenerateResponse,
                            onReportMessage = chatViewModel::reportAiMessage,
                            onSelectImageForEdit = chatViewModel::selectImageForEdit,
                            onClearReferenceImage = chatViewModel::clearActiveReferenceImage,
                            onStartVoiceRecording = chatViewModel::startVoiceRecording,
                            onStopAndTranscribeVoice = { chatViewModel.stopAndTranscribeVoice(effectiveVoiceLanguageHint) },
                            onCancelVoiceRecording = chatViewModel::cancelVoiceRecording,
                            onVoicePermissionDenied = chatViewModel::onVoicePermissionDenied,
                            onConsumeTranscript = chatViewModel::consumeTranscriptEvent,
                            onRequestCodeEdit = chatViewModel::requestCodeModification,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SAIDrawerContent(
    user: AuthSessionState.Authenticated,
    savedConversations: List<SavedConversation>,
    activeConversationId: String,
    onSelectChat: () -> Unit,
    onNewChat: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var pendingDeleteConversationId by remember { mutableStateOf<String?>(null) }

    val filteredConversations = remember(savedConversations, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            savedConversations
        } else {
            savedConversations.filter { conv ->
                conv.title.contains(q, ignoreCase = true) ||
                    conv.messages.any { it.text.contains(q, ignoreCase = true) }
            }
        }
    }

    pendingDeleteConversationId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteConversationId = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.drawer_delete_chat_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.drawer_delete_chat_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteConversationId = null
                        onDeleteConversation(targetId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_delete_chat_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteConversationId = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("confirm_delete_chat_dialog")
        )
    }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .width(304.dp)
            .testTag("account_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(ElectricBluePalette.CyanGlow, ElectricBluePalette.DeepBlue)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("drawer_saved_chats_list"),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item(key = "nav_new_chat") {
                    DrawerMenuRow(
                        label = stringResource(R.string.action_new_chat),
                        icon = Icons.Default.AddComment,
                        selected = false,
                        onClick = onNewChat,
                        modifier = Modifier.testTag("drawer_new_chat")
                    )
                }

                item(key = "nav_chat_tab") {
                    DrawerMenuRow(
                        label = stringResource(R.string.tab_chat),
                        icon = Icons.AutoMirrored.Filled.Chat,
                        selected = true,
                        onClick = onSelectChat,
                        modifier = Modifier.testTag("nav_chat")
                    )
                }

                item(key = "nav_divider") {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }

                if (savedConversations.isNotEmpty()) {
                    item(key = "drawer_search") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.drawer_search_chats_placeholder),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_dismiss),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .testTag("drawer_search_input")
                        )
                    }
                }

                item(key = "header_chats") {
                    Text(
                        text = stringResource(R.string.drawer_saved_chats),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (savedConversations.isEmpty()) {
                    item(key = "empty_saved") {
                        Text(
                            text = stringResource(R.string.drawer_no_saved_chats),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else if (filteredConversations.isEmpty()) {
                    item(key = "empty_search") {
                        Text(
                            text = stringResource(R.string.drawer_no_search_results),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("drawer_no_search_results")
                        )
                    }
                } else {
                    items(filteredConversations, key = { "chat_${it.id}" }) { conversation ->
                        DrawerSavedChatRow(
                            conversation = conversation,
                            isSelected = conversation.id == activeConversationId,
                            onOpen = { onOpenConversation(conversation.id) },
                            onDelete = { pendingDeleteConversationId = conversation.id }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ElectricBluePalette.ElectricBlue.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = ElectricBluePalette.ElectricBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        user.displayName?.takeIf { it.isNotBlank() }?.let { name ->
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        user.email?.takeIf { it.isNotBlank() }?.let { email ->
                            Text(
                                text = email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("account_email")
                            )
                        }
                    }
                }

                DrawerMenuRow(
                    label = stringResource(R.string.action_settings),
                    icon = Icons.Default.Settings,
                    selected = false,
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("open_settings_button")
                )

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        }
    }
}

@Composable
private fun DrawerMenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            ElectricBluePalette.ElectricBlue.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(180),
        label = "drawer_row_bg"
    )
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .interactivePressScale(interactionSource, pressedScale = 0.985f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) ElectricBluePalette.ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DrawerSavedChatRow(
    conversation: SavedConversation,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) {
            ElectricBluePalette.ElectricBlue.copy(alpha = 0.14f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(180),
        label = "saved_chat_row_bg"
    )
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onOpen()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .interactivePressScale(interactionSource, pressedScale = 0.985f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ChatBubbleOutline,
                contentDescription = null,
                tint = if (isSelected) ElectricBluePalette.ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = conversation.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDelete()
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.drawer_delete_chat),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

