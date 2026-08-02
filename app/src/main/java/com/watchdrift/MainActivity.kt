package com.watchdrift

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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
import com.watchdrift.integration.NotificationHelper
import com.watchdrift.ui.CaptureScreen
import com.watchdrift.ui.HistoryScreen
import com.watchdrift.ui.ResultScreen
import com.watchdrift.ui.SendScreen
import com.watchdrift.ui.theme.WatchDriftTheme

class MainActivity : ComponentActivity() {
    private val captureSessionViewModel: CaptureSessionViewModel by viewModels()
    private val measurementHistoryViewModel: MeasurementHistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent {
            WatchDriftTheme {
                WatchDriftApp(
                    lastCaptureMetadata = captureSessionViewModel.lastCaptureMetadata,
                    onCaptureSaved = captureSessionViewModel::saveCapture,
                    onCaptureCleared = captureSessionViewModel::clearCapture,
                    measurements = measurementHistoryViewModel.measurements,
                    onMeasurementsCleared = measurementHistoryViewModel::clearAll,
                    sendViewModel = measurementHistoryViewModel
                )
            }
        }
    }
}

private data class TabDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
    @DrawableRes val iconRes: Int
)

@Composable
private fun WatchDriftApp(
    lastCaptureMetadata: CaptureMetadata?,
    onCaptureSaved: (CaptureMetadata) -> Unit,
    onCaptureCleared: () -> Unit,
    measurements: List<MeasurementRecord>,
    onMeasurementsCleared: () -> Unit,
    sendViewModel: MeasurementHistoryViewModel
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val tabs = listOf(
        TabDestination(route = "capture", labelRes = R.string.tab_capture, descRes = R.string.tab_capture_desc, iconRes = R.drawable.ic_tab_capture),
        TabDestination(route = "send", labelRes = R.string.tab_send, descRes = R.string.tab_send_desc, iconRes = R.drawable.ic_tab_send),
        TabDestination(route = "result", labelRes = R.string.tab_result, descRes = R.string.tab_result_desc, iconRes = R.drawable.ic_tab_result),
        TabDestination(route = "history", labelRes = R.string.tab_history, descRes = R.string.tab_history_desc, iconRes = R.drawable.ic_tab_history)
    )

    // Finalni stav odeslani zobrazime jako snackbar (behem odesilani jej ukazuje SendScreen).
    LaunchedEffect(sendViewModel.sendStatus, sendViewModel.isSending) {
        val status = sendViewModel.sendStatus
        if (!sendViewModel.isSending && !status.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = status,
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            StepProgressBar(
                tabs = tabs,
                currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route,
                onTabClick = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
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
                    onCaptureCleared = onCaptureCleared,
                    onNavigateToSend = {
                        navController.navigate("send") {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable("send") {
                SendScreen(
                    lastCaptureMetadata = lastCaptureMetadata,
                    viewModel = sendViewModel
                )
            }
            composable("result") {
                ResultScreen(
                    lastCaptureMetadata = lastCaptureMetadata,
                    initialRawText = sendViewModel.rawApiResponse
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

@Composable
private fun StepProgressBar(
    tabs: List<TabDestination>,
    currentRoute: String?,
    onTabClick: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(12.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Progress indicator line
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isCompleted = tabs.indexOfFirst { it.route == currentRoute }.let { currentIdx ->
                        currentIdx >= 0 && idx < currentIdx
                    }
                    val isCurrent = tab.route == currentRoute
                    val lineColor by animateColorAsState(
                        targetValue = if (isCompleted || isCurrent)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.surfaceVariant,
                        label = "stepLineColor"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(lineColor)
                    )

                    if (idx < tabs.size - 1) {
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(2.dp)
                        )
                    }
                }
            }

            // Step buttons
            val currentIndex = tabs.indexOfFirst { it.route == currentRoute }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { idx, tab ->
                    StepButton(
                        tab = tab,
                        isActive = tab.route == currentRoute,
                        isCompleted = currentIndex >= 0 && idx < currentIndex,
                        onClick = { onTabClick(tab.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StepButton(
    tab: TabDestination,
    isActive: Boolean,
    isCompleted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (isActive)
            MaterialTheme.colorScheme.primaryContainer
        else
            MaterialTheme.colorScheme.surface,
        label = "stepContainerColor"
    )
    val circleColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.primary
            isCompleted -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        label = "stepCircleColor"
    )
    val circleContentColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.onPrimary
            isCompleted -> MaterialTheme.colorScheme.onSecondary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "stepCircleContentColor"
    )

    Card(
        modifier = modifier.clip(MaterialTheme.shapes.medium),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = if (isActive)
                MaterialTheme.colorScheme.onPrimaryContainer
            else
                MaterialTheme.colorScheme.onSurface
        ),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .scale(if (isActive) 1.08f else 1f)
                    .clip(CircleShape)
                    .background(circleColor),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                if (isCompleted && !isActive) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = circleContentColor,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        painter = painterResource(tab.iconRes),
                        contentDescription = stringResource(tab.labelRes),
                        tint = circleContentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = stringResource(tab.labelRes),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = stringResource(tab.descRes),
                fontSize = 9.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
