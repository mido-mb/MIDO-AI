package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.model.AppThemeMode
import com.example.data.update.UpdateUiState
import com.example.ui.ChatViewModel
import com.example.ui.components.rememberReduceMotion
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UpdateScreen
import com.example.ui.screens.WelcomeHelloOverlay
import com.example.ui.theme.MidoTheme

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
        setContent {
            val chatViewModel: ChatViewModel = viewModel()
            viewModelRef = chatViewModel
            val hasCompletedOnboarding by chatViewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
            val updateState by chatViewModel.updateState.collectAsStateWithLifecycle()
            val themeMode by chatViewModel.securePreferences.themeMode.collectAsStateWithLifecycle()
            val accentColor by chatViewModel.securePreferences.accentColor.collectAsStateWithLifecycle()
            val fontScale by chatViewModel.securePreferences.fontScale.collectAsStateWithLifecycle()
            val reduceMotion = rememberReduceMotion()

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

            var showWelcomeOverlay by rememberSaveable { mutableStateOf(true) }
            var autoPresentedUpdateVersion by remember { mutableIntStateOf(-1) }
            val startDestination = remember {
                if (hasCompletedOnboarding) ROUTE_CHAT else ROUTE_ONBOARDING
            }

            LaunchedEffect(intent) {
                chatViewModel.handleIncomingShareIntent(intent)
            }

            MidoTheme(
                themeMode = themeMode,
                accentColor = accentColor,
                fontScale = fontScale
            ) {
                val navController = rememberNavController()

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

                Box(modifier = Modifier.fillMaxSize()) {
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
