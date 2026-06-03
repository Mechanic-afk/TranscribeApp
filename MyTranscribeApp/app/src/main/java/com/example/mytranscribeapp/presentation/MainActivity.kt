package com.example.mytranscribeapp.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.mytranscribeapp.presentation.components.MiniPlayer
import com.example.mytranscribeapp.presentation.navigation.Screen
import com.example.mytranscribeapp.presentation.screens.editor.EditorScreen
import com.example.mytranscribeapp.presentation.screens.home.HomeScreen
import com.example.mytranscribeapp.presentation.screens.player.PlayerScreen
import com.example.mytranscribeapp.presentation.screens.player.PlayerViewModel
import com.example.mytranscribeapp.presentation.ui.theme.MyTranscribeAppTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyTranscribeAppTheme {
                MainScreen()
            }
        }
    }
}

@Composable
private fun MainScreen() {
    val navController = rememberNavController()
    val sharedPlayerViewModel: SharedPlayerViewModel = hiltViewModel()
    val sharedPlayerState by sharedPlayerViewModel.state.collectAsStateWithLifecycle()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val snackbarHostState = remember { SnackbarHostState() }

    // DismissError вызываем до showSnackbar иначе snackbar покажется повторно при возврате на экран.
    LaunchedEffect(sharedPlayerState.error) {
        sharedPlayerState.error?.let { error ->
            sharedPlayerViewModel.processCommand(SharedPlayerCommand.DismissError)
            snackbarHostState.showSnackbar(
                message = error,
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                // Мини плеер прячем на экранах где уже виден полный блок управления.
                val hideMiniPlayer = currentRoute == Screen.Player.route ||
                    currentRoute == Screen.Editor.route
                if (!hideMiniPlayer && sharedPlayerState.currentTrack != null) {
                    MiniPlayer(
                        state = sharedPlayerState,
                        onCommand = sharedPlayerViewModel::processCommand,
                        onClick = {
                            navController.navigateToTab(Screen.Player.route)
                        },
                    )
                }

                NavigationBar {
                    Screen.bottomBarScreens.forEach { screen ->
                        NavigationBarItem(
                            icon = {
                                Icon(
                                    imageVector = screen.icon,
                                    contentDescription = screen.title,
                                )
                            },
                            label = { Text(screen.title) },
                            selected = currentRoute == screen.route,
                            onClick = {
                                navController.navigateToTab(screen.route)
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onPlayTrack = { command ->
                        sharedPlayerViewModel.processCommand(command)
                    },
                    onNavigateToPlayer = {
                        navController.navigateToTab(Screen.Player.route)
                    },
                    snackbarHostState = snackbarHostState,
                )
            }
            composable(Screen.Player.route) {
                val playerViewModel: PlayerViewModel = hiltViewModel()
                val screenState by playerViewModel.state.collectAsStateWithLifecycle()
                PlayerScreen(
                    sharedState = sharedPlayerState,
                    screenState = screenState,
                    onSharedCommand = sharedPlayerViewModel::processCommand,
                    onScreenCommand = playerViewModel::processCommand,
                )
            }
            composable(Screen.Editor.route) {
                EditorScreen(
                    sharedState = sharedPlayerState,
                    onSharedCommand = sharedPlayerViewModel::processCommand,
                    snackbarHostState = snackbarHostState,
                )
            }
        }
    }
}

private fun androidx.navigation.NavController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
