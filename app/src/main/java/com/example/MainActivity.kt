package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.ChatViewModel
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UpdateScreen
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

            LaunchedEffect(intent) {
                chatViewModel.handleIncomingShareIntent(intent)
            }

            MidoTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = if (hasCompletedOnboarding) ROUTE_CHAT else ROUTE_ONBOARDING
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
                            onNavigateToUpdates = {
                                navController.navigate(ROUTE_UPDATES) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                    composable(ROUTE_UPDATES) {
                        UpdateScreen(
                            viewModel = chatViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_MEMORY) {
                        MemoryScreen(
                            viewModel = chatViewModel,
                            onBack = { navController.popBackStack() }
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
