package com.watchdrift

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.annotation.StringRes
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.res.stringResource
import com.watchdrift.domain.CaptureMetadata
import com.watchdrift.domain.DriftResult
import com.watchdrift.domain.MeasurementRecord
import com.watchdrift.ui.CaptureScreen
import com.watchdrift.ui.HistoryScreen
import com.watchdrift.ui.ResultScreen
import com.watchdrift.ui.SendScreen

class MainActivity : ComponentActivity() {
    private val captureSessionViewModel: CaptureSessionViewModel by viewModels()
    private val measurementHistoryViewModel: MeasurementHistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WatchDriftApp(
                lastCaptureMetadata = captureSessionViewModel.lastCaptureMetadata,
                onCaptureSaved = captureSessionViewModel::saveCapture,
                onCaptureCleared = captureSessionViewModel::clearCapture,
                measurements = measurementHistoryViewModel.measurements,
                onMeasurementAdded = measurementHistoryViewModel::addMeasurement,
                onMeasurementsCleared = measurementHistoryViewModel::clearAll
            )
        }
    }
}

private data class TabDestination(
    val route: String,
    @StringRes val labelRes: Int
)

@Composable
private fun WatchDriftApp(
    lastCaptureMetadata: CaptureMetadata?,
    onCaptureSaved: (CaptureMetadata) -> Unit,
    onCaptureCleared: () -> Unit,
    measurements: List<MeasurementRecord>,
    onMeasurementAdded: (DriftResult, String, CaptureMetadata?) -> Unit,
    onMeasurementsCleared: () -> Unit
) {
    val navController = rememberNavController()
    val tabs = listOf(
        TabDestination(route = "capture", labelRes = R.string.tab_capture),
        TabDestination(route = "send", labelRes = R.string.tab_send),
        TabDestination(route = "result", labelRes = R.string.tab_result),
        TabDestination(route = "history", labelRes = R.string.tab_history)
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination

                tabs.forEach { tab ->
                    val isSelected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        label = { Text(stringResource(tab.labelRes)) },
                        icon = { Text(if (isSelected) "●" else "○") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "capture",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("capture") {
                CaptureScreen(
                    lastCaptureMetadata = lastCaptureMetadata,
                    onCaptureSaved = onCaptureSaved,
                    onCaptureCleared = onCaptureCleared
                )
            }
            composable("send") {
                SendScreen(lastCaptureMetadata = lastCaptureMetadata)
            }
            composable("result") {
                ResultScreen(
                    lastCaptureMetadata = lastCaptureMetadata,
                    onMeasurementAdded = onMeasurementAdded
                )
            }
            composable("history") {
                HistoryScreen(
                    measurements = measurements,
                    onClearAll = onMeasurementsCleared
                )
            }
        }
    }
}
