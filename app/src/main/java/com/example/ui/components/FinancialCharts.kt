package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CategorySalesMetric
import com.example.data.model.FinancialPeriodBucket
import com.example.data.model.PaymentCollectionMetric
import com.example.data.model.ProductCategory
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.JadeSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.util.FormatUtils
import kotlin.math.max

enum class ChartDisplayMetric(val label: String) {
    COMBINED("المبيعات والأرباح"),
    PROFIT_LINE("منحنى الأرباح"),
    REVENUE_BARS("حركة المبيعات")
}

@Composable
fun SalesAndProfitChart(
    buckets: List<FinancialPeriodBucket>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var displayMetric by remember { mutableStateOf(ChartDisplayMetric.COMBINED) }
    val safeSelectedIndex = selectedIndex.coerceIn(0, max(0, buckets.lastIndex))
    val activeBucket = buckets.getOrNull(safeSelectedIndex)

    val animProgress by animateFloatAsState(
        targetValue = if (buckets.isEmpty()) 0f else 1f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "chart_reveal"
    )

    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val selectionBgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    val revenueColor = EmeraldPrimary
    val profitColor = WarningAmber
    val lineColor = EmeraldDeep
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Chart Metric Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChartDisplayMetric.entries.forEach { metric ->
                val selected = displayMetric == metric
                FilterChip(
                    selected = selected,
                    onClick = { displayMetric = metric },
                    label = {
                        Text(
                            text = metric.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("chart_metric_${metric.name.lowercase()}")
                )
            }
        }

        // Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (displayMetric != ChartDisplayMetric.PROFIT_LINE) {
                LegendDot(color = revenueColor, label = "إجمالي المبيعات")
            }
            if (displayMetric != ChartDisplayMetric.REVENUE_BARS) {
                LegendDot(color = profitColor, label = "صافي الربح")
            }
            if (displayMetric == ChartDisplayMetric.COMBINED) {
                LegendDot(color = lineColor, label = "اتجاه الربح")
            }
        }

        if (buckets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "لا توجد بيانات مبيعات للرسم البياني بعد",
                    style = MaterialTheme.typography.bodyMedium,
                    color = labelColor
                )
            }
        } else {
            val maxValue = remember(buckets, displayMetric) {
                val rawMax = when (displayMetric) {
                    ChartDisplayMetric.COMBINED -> buckets.maxOfOrNull { max(it.revenue, it.profit) } ?: 0.0
                    ChartDisplayMetric.PROFIT_LINE -> buckets.maxOfOrNull { it.profit } ?: 0.0
                    ChartDisplayMetric.REVENUE_BARS -> buckets.maxOfOrNull { it.revenue } ?: 0.0
                }
                if (rawMax <= 0.0) 1000.0 else rawMax * 1.15
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
                    .pointerInput(buckets) {
                        detectTapGestures { offset ->
                            val leftMargin = 54.dp.toPx()
                            val chartWidth = (size.width - leftMargin - 8.dp.toPx()).coerceAtLeast(1f)
                            if (buckets.isNotEmpty() && offset.x >= leftMargin) {
                                val step = chartWidth / buckets.size
                                val tapped = ((offset.x - leftMargin) / step).toInt()
                                    .coerceIn(0, buckets.lastIndex)
                                onSelectIndex(tapped)
                            }
                        }
                    }
                    .testTag("sales_profit_chart_canvas")
            ) {
                val leftMargin = 54.dp.toPx()
                val topMargin = 14.dp.toPx()
                val bottomMargin = 32.dp.toPx()
                val rightMargin = 8.dp.toPx()

                val plotWidth = (size.width - leftMargin - rightMargin).coerceAtLeast(1f)
                val plotHeight = (size.height - topMargin - bottomMargin).coerceAtLeast(1f)
                val axisStyle = TextStyle(color = labelColor, fontSize = 10.sp)

                // Horizontal grid lines + Y-axis labels
                val gridSteps = 4
                for (step in 0..gridSteps) {
                    val ratio = step.toFloat() / gridSteps
                    val y = topMargin + plotHeight - (plotHeight * ratio)
                    drawLine(
                        color = gridColor,
                        start = Offset(leftMargin, y),
                        end = Offset(size.width - rightMargin, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (step == 0) null else PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                    val tickValue = maxValue * ratio
                    val formatted = compactAmount(tickValue)
                    val measured = textMeasurer.measure(formatted, style = axisStyle)
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = (leftMargin - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                            y = y - measured.size.height / 2f
                        )
                    )
                }

                val slotWidth = plotWidth / buckets.size
                val profitPoints = mutableListOf<Offset>()

                buckets.forEachIndexed { index, bucket ->
                    val slotLeft = leftMargin + index * slotWidth
                    val slotCenterX = slotLeft + slotWidth / 2f

                    if (index == safeSelectedIndex) {
                        drawRoundRect(
                            color = selectionBgColor,
                            topLeft = Offset(slotLeft + 3.dp.toPx(), topMargin - 4.dp.toPx()),
                            size = Size(slotWidth - 6.dp.toPx(), plotHeight + 8.dp.toPx()),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }

                    val revRatio = (bucket.revenue / maxValue).toFloat().coerceIn(0f, 1f) * animProgress
                    val profRatio = (bucket.profit / maxValue).toFloat().coerceIn(0f, 1f) * animProgress

                    val revHeight = plotHeight * revRatio
                    val profHeight = plotHeight * profRatio

                    when (displayMetric) {
                        ChartDisplayMetric.COMBINED -> {
                            val barWidth = (slotWidth * 0.28f).coerceIn(8.dp.toPx(), 18.dp.toPx())
                            val gap = 3.dp.toPx()

                            if (revHeight > 0f) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        listOf(EmeraldVibrant, revenueColor)
                                    ),
                                    topLeft = Offset(slotCenterX - barWidth - gap / 2f, topMargin + plotHeight - revHeight),
                                    size = Size(barWidth, revHeight),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                            if (profHeight > 0f) {
                                drawRoundRect(
                                    color = profitColor,
                                    topLeft = Offset(slotCenterX + gap / 2f, topMargin + plotHeight - profHeight),
                                    size = Size(barWidth, profHeight),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                            profitPoints += Offset(slotCenterX, topMargin + plotHeight - profHeight)
                        }

                        ChartDisplayMetric.REVENUE_BARS -> {
                            val barWidth = (slotWidth * 0.44f).coerceIn(12.dp.toPx(), 26.dp.toPx())
                            if (revHeight > 0f) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        listOf(EmeraldVibrant, revenueColor)
                                    ),
                                    topLeft = Offset(slotCenterX - barWidth / 2f, topMargin + plotHeight - revHeight),
                                    size = Size(barWidth, revHeight),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )
                            }
                        }

                        ChartDisplayMetric.PROFIT_LINE -> {
                            profitPoints += Offset(slotCenterX, topMargin + plotHeight - profHeight)
                        }
                    }

                    // Bottom label
                    val xLabelStyle = TextStyle(
                        color = if (index == safeSelectedIndex) EmeraldPrimary else labelColor,
                        fontSize = 10.sp,
                        fontWeight = if (index == safeSelectedIndex) FontWeight.Bold else FontWeight.Normal
                    )
                    val xMeasured = textMeasurer.measure(bucket.shortLabel, style = xLabelStyle)
                    drawText(
                        textLayoutResult = xMeasured,
                        topLeft = Offset(
                            x = (slotCenterX - xMeasured.size.width / 2f).coerceIn(0f, size.width - xMeasured.size.width),
                            y = topMargin + plotHeight + 8.dp.toPx()
                        )
                    )
                }

                // Draw Trend Line for Combined or Profit Line mode
                if (profitPoints.size >= 2 && displayMetric != ChartDisplayMetric.REVENUE_BARS) {
                    val linePath = Path().apply {
                        moveTo(profitPoints.first().x, profitPoints.first().y)
                        for (i in 1 until profitPoints.size) {
                            val prev = profitPoints[i - 1]
                            val curr = profitPoints[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }

                    if (displayMetric == ChartDisplayMetric.PROFIT_LINE) {
                        val areaPath = Path().apply {
                            addPath(linePath)
                            lineTo(profitPoints.last().x, topMargin + plotHeight)
                            lineTo(profitPoints.first().x, topMargin + plotHeight)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                listOf(
                                    profitColor.copy(alpha = 0.28f),
                                    profitColor.copy(alpha = 0.02f)
                                )
                            )
                        )
                    }

                    drawPath(
                        path = linePath,
                        color = if (displayMetric == ChartDisplayMetric.COMBINED) lineColor else profitColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    profitPoints.forEachIndexed { idx, pt ->
                        val isSelected = idx == safeSelectedIndex
                        val nodeColor = if (displayMetric == ChartDisplayMetric.COMBINED) lineColor else profitColor
                        drawCircle(
                            color = surfaceColor,
                            radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = nodeColor,
                            radius = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }
        }

        // Interactive Tooltip Card for selected period
        activeBucket?.let { bucket ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chart_selected_tooltip")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bucket.fullLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${bucket.salesCount} عملية • ${bucket.unitsSold} قطعة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "المبيعات",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatCurrency(bucket.revenue),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "التكلفة (جملة)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = FormatUtils.formatCurrency(bucket.cost),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "صافي الربح (${FormatUtils.formatPercent(bucket.marginPercent)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.formatCurrency(bucket.profit),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryBreakdownDonutChart(
    categories: List<CategorySalesMetric>,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember(categories) {
        mutableStateOf(categories.firstOrNull()?.category)
    }

    val palette = mapOf(
        ProductCategory.STATIONERY to EmeraldPrimary,
        ProductCategory.ELECTRONICS to WarningAmber,
        ProductCategory.TOYS to JadeSecondary
    )

    val animSweep by animateFloatAsState(
        targetValue = if (categories.isEmpty()) 0f else 1f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "donut_reveal"
    )

    if (categories.isEmpty()) {
        Text(
            text = "ستظهر نسبة مبيعات كل قسم هنا بعد تسجيل المبيعات.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp)
        )
        return
    }

    val activeMetric = categories.firstOrNull { it.category == selectedCategory } ?: categories.first()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(136.dp)) {
                val strokeWidth = 22.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                var startAngle = -90f

                categories.forEach { metric ->
                    val sweep = (metric.sharePercent.toFloat() / 100f) * 360f * animSweep
                    val sliceColor = palette[metric.category] ?: EmeraldVibrant
                    val isSelected = metric.category == activeMetric.category
                    drawArc(
                        color = if (isSelected) sliceColor else sliceColor.copy(alpha = 0.65f),
                        startAngle = startAngle,
                        sweepAngle = (sweep - 3f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(
                            width = if (isSelected) strokeWidth + 3.dp.toPx() else strokeWidth,
                            cap = StrokeCap.Butt
                        )
                    )
                    startAngle += sweep
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${FormatUtils.formatNumber(activeMetric.sharePercent)}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = activeMetric.category.arabicLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { metric ->
                val sliceColor = palette[metric.category] ?: EmeraldVibrant
                val isSelected = metric.category == activeMetric.category
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedCategory = metric.category }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(sliceColor)
                            )
                            Text(
                                text = metric.category.arabicLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = FormatUtils.formatCurrency(metric.profit),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DebtCollectionsBarList(
    collections: List<PaymentCollectionMetric>,
    modifier: Modifier = Modifier
) {
    if (collections.isEmpty()) {
        Text(
            text = "لم يتم تحصيل سدادات ديون بعد.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.fillMaxWidth()
        )
        return
    }

    val maxAmount = collections.maxOf { it.totalAmount }.coerceAtLeast(1.0)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        collections.forEach { item ->
            val progress = (item.totalAmount / maxAmount).toFloat().coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${item.method.arabicLabel} (${item.count} عملية)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = FormatUtils.formatCurrency(item.totalAmount),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = EmeraldPrimary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun compactAmount(value: Double): String {
    return when {
        value >= 1_000_000 -> "${String.format(java.util.Locale.US, "%.1f", value / 1_000_000)}M"
        value >= 1_000 -> "${String.format(java.util.Locale.US, "%.1f", value / 1_000)}K"
        else -> FormatUtils.formatNumber(value)
    }
}
