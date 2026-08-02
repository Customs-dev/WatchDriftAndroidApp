package com.watchdrift.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watchdrift.R
import com.watchdrift.domain.MeasurementRecord
import com.watchdrift.ui.theme.extended
import kotlin.math.abs
import kotlin.math.max
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    measurements: List<MeasurementRecord>,
    onClearAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = stringResource(R.string.history_title), style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.history_subtitle))

        if (measurements.isEmpty()) {
            Text(text = stringResource(R.string.history_empty))
        } else {
            MiniTrendCard(measurements = measurements)

            OutlinedButton(
                onClick = onClearAll,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.history_clear_all))
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(measurements, key = { it.id }) { record ->
                    MeasurementCard(record = record)
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun MiniTrendCard(measurements: List<MeasurementRecord>) {
    val ranges = listOf(7, 14, 30)
    var selectedRange by remember { mutableIntStateOf(7) }
    val recent = measurements.take(selectedRange)
    val chronological = recent.reversed()
    val maxAbsolute = max(1, recent.maxOf { abs(it.deltaSeconds) })
    val averageAbsolute = recent.map { abs(it.deltaSeconds) }.average()
    val latest = recent.firstOrNull()
    val slope = calculateLinearSlope(chronological.map { abs(it.deltaSeconds).toDouble() })
    val trendState = when {
        slope <= -0.12 -> TrendState.IMPROVING
        slope >= 0.12 -> TrendState.WORSENING
        else -> TrendState.STABLE
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.history_trend_title, selectedRange),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ranges.forEachIndexed { index, range ->
                    SegmentedButton(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = ranges.size),
                        label = { Text(text = range.toString()) }
                    )
                }
            }

            TrendBadge(state = trendState)

            Text(
                text = stringResource(
                    R.string.history_trend_summary,
                    recent.size,
                    "%.1f".format(Locale.getDefault(), averageAbsolute),
                    latest?.deltaSeconds ?: 0,
                    latest?.direction ?: stringResource(R.string.history_trend_unknown)
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                chronological.forEach { record ->
                    val ratio = abs(record.deltaSeconds).toFloat() / maxAbsolute.toFloat()
                    val height = (18 + (ratio * 54)).dp
                    val color = when {
                        record.deltaSeconds > 0 -> MaterialTheme.extended.negative
                        record.deltaSeconds < 0 -> MaterialTheme.extended.positive
                        else -> MaterialTheme.extended.neutral
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .height(height)
                                .background(color)
                        )
                        Text(
                            text = if (record.deltaSeconds > 0) "+${record.deltaSeconds}" else record.deltaSeconds.toString(),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.history_trend_legend),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun TrendBadge(state: TrendState) {
    val (label, color) = when (state) {
        TrendState.IMPROVING -> stringResource(R.string.history_trend_badge_improving) to MaterialTheme.extended.positive
        TrendState.WORSENING -> stringResource(R.string.history_trend_badge_worsening) to MaterialTheme.extended.negative
        TrendState.STABLE -> stringResource(R.string.history_trend_badge_stable) to MaterialTheme.extended.neutral
    }

    Surface(
        color = color.copy(alpha = 0.16f),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private enum class TrendState {
    IMPROVING,
    WORSENING,
    STABLE
}

private fun calculateLinearSlope(values: List<Double>): Double {
    if (values.size < 2) {
        return 0.0
    }

    val n = values.size.toDouble()
    val xMean = (values.indices.sum().toDouble()) / n
    val yMean = values.sum() / n

    var numerator = 0.0
    var denominator = 0.0

    values.forEachIndexed { index, value ->
        val x = index.toDouble() - xMean
        val y = value - yMean
        numerator += x * y
        denominator += x * x
    }

    if (denominator == 0.0) {
        return 0.0
    }

    return numerator / denominator
}

@Composable
private fun MeasurementCard(record: MeasurementRecord) {
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${if (record.deltaSeconds > 0) "+" else ""}${record.deltaSeconds} s (${record.direction})",
                style = MaterialTheme.typography.titleMedium
            )
            Text(text = "Hodinky: ${record.watchTime} | Referenční: ${record.referenceTime}")
            Text(text = "Uloženo: ${formatter.format(Date(record.createdAtEpochMillis))}")
            record.capturePrimaryTimestampMillis?.let {
                Text(text = "Capture timestamp (ms): $it")
            }
            record.captureFilePath?.let {
                Text(text = "Soubor: $it")
            }
        }
    }
}
