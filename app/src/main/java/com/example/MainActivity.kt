package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.authStateFlow
import com.example.data.cloud.UserKeysRepository
import com.example.data.local.SecurePreferences
import com.example.data.model.AppThemeMode
import com.example.data.update.UpdateManager
import com.example.data.update.UpdateUiState
import com.example.ui.ChatViewModel
import com.example.ui.components.rememberReduceMotion
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UpdateScreen
import com.example.ui.screens.VaultPassphraseDialog
import com.example.ui.screens.WelcomeHelloOverlay
import com.example.ui.theme.MidoTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_CHAT = "chat"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_MEMORY = "memory"
private const val ROUTE_UPDATES = "updates"

class MainActivity : ComponentActivity() {
    private var viewModelRef: ChatViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        // Records the installed version only. Keys and the passphrase survive
        // updates, so nobody enters anything again after one.
        val localKeysClearedForUpdate = SecurePreferences(applicationContext)
            .checkAndHandleAppUpdate(UpdateManager(applicationContext).getCurrentVersionCode())

        setContent {
            val auth = remember { Firebase.auth }
            val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            val themePrefs = remember { SecurePreferences(applicationContext) }
            val themeMode by themePrefs.themeMode.collectAsStateWithLifecycle()
            val accentColor by themePrefs.accentColor.collectAsStateWithLifecycle()
            val fontScale by themePrefs.fontScale.collectAsStateWithLifecycle()
            val reduceMotion = rememberReduceMotion()

            var showWelcomeOverlay by rememberSaveable { mutableStateOf(true) }
            var autoSignInAttempted by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(themeMode) {
                if (themeMode == AppThemeMode.LIGHT) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                }
            }

            // Silent auto sign-in on startup (separate CredentialManager request with GetGoogleIdOption)
            LaunchedEffect(Unit) {
                if (!autoSignInAttempted && auth.currentUser == null) {
                    autoSignInAttempted = true
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {},
                        onUnauthenticated = {}
                    )
                }
            }

            MidoTheme(
                themeMode = themeMode,
                accentColor = accentColor,
                fontScale = fontScale
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val signedInUser = currentUser
                    if (signedInUser == null) {
                        viewModelRef = null
                        AuthScreen(
                            onAuthSuccess = {},
                            updateRefreshedNotice = localKeysClearedForUpdate
                        )
                    } else {
                        val uid = signedInUser.uid
                        key(uid) {
                            val chatViewModel: ChatViewModel = viewModel(
                                key = uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY]) {
                                            "APPLICATION_KEY missing from CreationExtras"
                                        }
                                        val db = FirebaseFirestore.getInstance(
                                            app.getString(R.string.firestore_database_id)
                                        )
                                        ChatViewModel(
                                            application = app,
                                            userKeysRepository = UserKeysRepository(db),
                                            currentUserId = uid,
                                            userEmail = signedInUser.email,
                                            userDisplayName = signedInUser.displayName,
                                            localKeysClearedForUpdate = localKeysClearedForUpdate
                                        )
                                    }
                                }
                            )
                            viewModelRef = chatViewModel

                            LaunchedEffect(intent) {
                                chatViewModel.handleIncomingShareIntent(intent)
                            }

                            AuthenticatedAppContent(
                                chatViewModel = chatViewModel,
                                showWelcomeOverlay = showWelcomeOverlay
                            )
                        }
                    }

                    if (showWelcomeOverlay) {
                        WelcomeHelloOverlay(
                            reduceMotion = reduceMotion,
                            onDismiss = { showWelcomeOverlay = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModelRef?.handleIncomingShareIntent(intent)
    }
}

@Composable
private fun AuthenticatedAppContent(
    chatViewModel: ChatViewModel,
    showWelcomeOverlay: Boolean
) {
    val hasCompletedOnboarding by chatViewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
    val vaultPrompt by chatViewModel.vaultPrompt.collectAsStateWithLifecycle()
    val accountCheckPending by chatViewModel.accountCheckPending.collectAsStateWithLifecycle()
    val updateState by chatViewModel.updateState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    var autoPresentedUpdateVersion by remember { mutableIntStateOf(-1) }


    // First setup on this phone waits for one cloud check. Without it a
    // reinstall flashed the key wizard before the unlock dialog arrived,
    // and someone who already entered their keys once was asked again.
    // A phone that's already set up never waits here, online or not.
    if (!hasCompletedOnboarding && (accountCheckPending || vaultPrompt != null)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                if (vaultPrompt == null) CircularProgressIndicator()
                Text("نشوفو حسابك... إذا مفاتيحك محفوظة، ما تعاودش تدخلها.")
            }
        }
        vaultPrompt?.let { prompt ->
            VaultPassphraseDialog(
                prompt = prompt,
                onSubmit = { chatViewModel.submitVaultPassphrase(it) },
                onSkip = { chatViewModel.skipVaultPrompt() },
                onForgot = { chatViewModel.resetVaultAfterForgottenPassphrase() }
            )
        }
        return
    }
    // Read after the account check, so restored keys land in the chat.
    val startDestination = if (hasCompletedOnboarding) ROUTE_CHAT else ROUTE_ONBOARDING

    // Automatically show UpdateScreen only when a truly newer version is available
    LaunchedEffect(updateState, showWelcomeOverlay, hasCompletedOnboarding) {
        if (showWelcomeOverlay) return@LaunchedEffect
        val available = updateState as? UpdateUiState.UpdateAvailable ?: return@LaunchedEffect
        val currentCode = chatViewModel.updateManager.getCurrentVersionCode()
        if (available.info.versionCode <= currentCode) return@LaunchedEffect
        if (!available.info.mandatory && !hasCompletedOnboarding) return@LaunchedEffect
        if (!available.info.mandatory && chatViewModel.updateManager.isVersionDismissed(available.info.versionCode)) {
            return@LaunchedEffect
        }
        if (available.info.mandatory || available.info.versionCode != autoPresentedUpdateVersion) {
            autoPresentedUpdateVersion = available.info.versionCode
            navController.navigate(ROUTE_UPDATES) {
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(ROUTE_ONBOARDING) {
            OnboardingScreen(
                viewModel = chatViewModel,
                onCompleteOnboarding = {
                    navController.navigate(ROUTE_CHAT) {
                        popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                    }
                }
            )
        }
        composable(ROUTE_CHAT) {
            ChatScreen(
                viewModel = chatViewModel,
                onNavigateToMemory = {
                    navController.navigate(ROUTE_MEMORY) {
                        launchSingleTop = true
                    }
                },
                onNavigateToSettings = {
                    navController.navigate(ROUTE_SETTINGS) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                viewModel = chatViewModel,
                onBack = { navController.popBackStack() },
                onOpenUpdates = {
                    navController.navigate(ROUTE_UPDATES) {
                        launchSingleTop = true
                    }
                },
                onOpenMemory = {
                    navController.navigate(ROUTE_MEMORY) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(ROUTE_MEMORY) {
            MemoryScreen(
                viewModel = chatViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(ROUTE_UPDATES) {
            UpdateScreen(
                viewModel = chatViewModel,
                onDismiss = { navController.popBackStack() }
            )
        }
    }
    vaultPrompt?.let { prompt ->
        VaultPassphraseDialog(
            prompt = prompt,
            onSubmit = { chatViewModel.submitVaultPassphrase(it) },
            onSkip = { chatViewModel.skipVaultPrompt() },
            onForgot = { chatViewModel.resetVaultAfterForgottenPassphrase() }
        )
    }
}
