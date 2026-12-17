package com.codex.weightliftingtracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codex.weightliftingtracker.domain.model.ChartPoint

@Composable
fun LineChartCard(
    title: String,
    data: List<ChartPoint>,
    modifier: Modifier = Modifier,
) {
    ChartCard(title = title, data = data, modifier = modifier) {
        SimpleLineChart(data = data)
    }
}

@Composable
fun BarChartCard(
    title: String,
    data: List<ChartPoint>,
    modifier: Modifier = Modifier,
) {
    ChartCard(title = title, data = data, modifier = modifier) {
        SimpleBarChart(data = data)
    }
}

@Composable
private fun ChartCard(
    title: String,
    data: List<ChartPoint>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (data.isNotEmpty()) {
                val number = java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
                val latest = number.format(data.last().value)
                val peak = number.format(data.maxOf { it.value })
                Text("Latest $latest  •  Peak $peak", style = MaterialTheme.typography.bodyMedium)
            }
            content()
        }
    }
}

@Composable
private fun SimpleLineChart(data: List<ChartPoint>) {
    if (data.isEmpty()) {
        Text(text = "Not enough data yet.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    val maxValue = data.maxOf { it.value }.coerceAtLeast(1f)
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp).padding(4.dp),
        ) {
            val xStep = if (data.size == 1) size.width else size.width / (data.size - 1)
            val path = Path()
            data.forEachIndexed { index, point ->
                val x = if (data.size == 1) size.width / 2 else index * xStep
                val y = size.height - (point.value / maxValue) * size.height
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(
                    color = primary,
                    radius = 7f,
                    center = Offset(x, y),
                )
            }
            drawPath(
                path = path,
                color = primary,
                style = Stroke(width = 6f, cap = StrokeCap.Round),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = data.first().label, style = MaterialTheme.typography.labelSmall)
            if (data.size > 1) Text(text = data.last().label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SimpleBarChart(data: List<ChartPoint>) {
    if (data.isEmpty()) {
        Text(text = "Not enough data yet.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    val maxValue = data.maxOf { it.value }.coerceAtLeast(1f)
    val secondary = MaterialTheme.colorScheme.secondary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp).padding(4.dp),
        ) {
            val slot = size.width / data.size
            val barWidth = minOf(48.dp.toPx(), slot * 0.78f)
            data.forEachIndexed { index, point ->
                val left = index * slot + (slot - barWidth) / 2
                val barHeight = (point.value / maxValue) * size.height
                drawRoundRect(
                    color = secondary,
                    topLeft = Offset(left, size.height - barHeight),
                    size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(14f, 14f),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = data.first().label, style = MaterialTheme.typography.labelSmall)
            if (data.size > 1) Text(text = data.last().label, style = MaterialTheme.typography.labelSmall)
        }
    }
}
