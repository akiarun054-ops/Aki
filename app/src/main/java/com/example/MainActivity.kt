package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.model.EditToolMode
import com.example.ui.screens.ExportStudioScreen
import com.example.ui.screens.GenerateStudioScreen
import com.example.ui.screens.SettingsVaultScreen
import com.example.ui.screens.StudioHubScreen
import com.example.ui.screens.TimelineEditorScreen
import com.example.ui.theme.CineForgeTheme
import com.example.viewmodel.CineForgeViewModel

const val ROUTE_STUDIO = "studio_hub"
const val ROUTE_GENERATE = "generate_studio"
const val ROUTE_EDITOR = "timeline_editor"
const val ROUTE_EXPORT = "export_studio"
const val ROUTE_SETTINGS = "settings_vault"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val CineForgeDestinations = listOf(
    NavDestination(ROUTE_STUDIO, "Studio", Icons.Filled.MovieCreation, Icons.Outlined.MovieCreation),
    NavDestination(ROUTE_GENERATE, "Generate", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavDestination(ROUTE_EDITOR, "Editor", Icons.Filled.Tune, Icons.Outlined.Tune),
    NavDestination(ROUTE_EXPORT, "Export", Icons.Filled.MovieFilter, Icons.Outlined.MovieFilter),
    NavDestination(ROUTE_SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {
    private val viewModel: CineForgeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModel Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            CineForgeTheme {
                CineForgeApp(viewModel = viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.markCleanShutdown()
    }
}

@Composable
fun CineForgeApp(viewModel: CineForgeViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_STUDIO
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || currentRoute != ROUTE_EDITOR) {
                    return@onPreviewKeyEvent false
                }
                when {
                    event.isCtrlPressed && event.isShiftPressed && event.key == Key.Z -> {
                        viewModel.redo(); true
                    }
                    event.isCtrlPressed && event.key == Key.Z -> {
                        viewModel.undo(); true
                    }
                    event.key == Key.Spacebar -> {
                        viewModel.togglePlayPause(); true
                    }
                    event.key == Key.J -> {
                        viewModel.shuttleSpeed(-2f); true
                    }
                    event.key == Key.K -> {
                        viewModel.pausePlayback(); true
                    }
                    event.key == Key.L -> {
                        viewModel.shuttleSpeed(2f); true
                    }
                    event.key == Key.C -> {
                        viewModel.setActiveTool(EditToolMode.SPLIT); viewModel.splitSelectedAtPlayhead(); true
                    }
                    event.key == Key.V -> {
                        viewModel.setActiveTool(EditToolMode.SELECT); true
                    }
                    event.key == Key.X -> {
                        viewModel.rippleDeleteSelected(); true
                    }
                    else -> false
                }
            }
    ) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        CineForgeDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        CineForgeDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioHubScreen(
                                viewModel = viewModel,
                                onOpenEditor = { navigateTopLevel(ROUTE_EDITOR) },
                                onOpenGenerator = { navigateTopLevel(ROUTE_GENERATE) }
                            )
                        }
                        composable(ROUTE_GENERATE) {
                            GenerateStudioScreen(
                                viewModel = viewModel,
                                onOpenVaultSettings = { navigateTopLevel(ROUTE_SETTINGS) },
                                onInsertedToTimeline = { navigateTopLevel(ROUTE_EDITOR) }
                            )
                        }
                        composable(ROUTE_EDITOR) {
                            TimelineEditorScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_EXPORT) {
                            ExportStudioScreen(viewModel = viewModel)
                        }
                        composable(ROUTE_SETTINGS) {
                            SettingsVaultScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }
}
