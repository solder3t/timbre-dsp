package com.timbre.dsp.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timbre.dsp.R
import com.timbre.dsp.model.EQBand
import com.timbre.dsp.model.FilterType
import com.timbre.dsp.model.TargetCurve
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow

@Composable
fun EQCurveVisualizer(
    bands: List<EQBand>,
    preampGain: Float = 0f,
    targetCurve: TargetCurve = TargetCurve.NONE,
    fftMagnitudes: FloatArray? = null,
    peakLevels: Pair<Float, Float>? = null,
    hasVisualizerPermission: Boolean = true,
    onRequestVisualizerPermission: (() -> Unit)? = null,
    onBandGainChange: (index: Int, gain: Float) -> Unit,
    onBandTap: ((EQBand) -> Unit)? = null,
    onTargetCurveChange: ((TargetCurve) -> Unit)? = null,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val targetCurveColor = Color(0xFFFFB74D)

    val minFreq = 20f
    val maxFreq = 20000f
    val minDb = -15f
    val maxDb = 15f

    val logMinFreq = remember { log10(minFreq) }
    val logMaxFreq = remember { log10(maxFreq) }
    var targetMenuExpanded by remember { mutableStateOf(false) }
    var activeDragBandIndex by remember { mutableStateOf<Int?>(null) }

    val labelPaint = remember(onSurfaceVariant) {
        Paint().apply {
            isAntiAlias = true
            color = onSurfaceVariant.copy(alpha = 0.65f).toArgb()
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (onTargetCurveChange != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = primaryColor,
                        modifier = Modifier
                            .width(14.dp)
                            .height(4.dp)
                    ) {}
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.visualizer_current_eq),
                        style = MaterialTheme.typography.labelSmall
                    )

                    if (targetCurve != TargetCurve.NONE) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = targetCurveColor,
                            modifier = Modifier
                                .width(14.dp)
                                .height(3.dp)
                        ) {}
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.visualizer_target_curve_label, targetCurve.displayName),
                            style = MaterialTheme.typography.labelSmall,
                            color = targetCurveColor,
                            maxLines = 1
                        )
                    }
                }

                Box {
                    OutlinedButton(
                        onClick = { targetMenuExpanded = true },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (targetCurve == TargetCurve.NONE) {
                                stringResource(R.string.visualizer_target_curve)
                            } else {
                                targetCurve.displayName.substringBefore(" (")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }

                    DropdownMenu(
                        expanded = targetMenuExpanded,
                        onDismissRequest = { targetMenuExpanded = false }
                    ) {
                        TargetCurve.entries.forEach { curve ->
                            DropdownMenuItem(
                                text = { Text(curve.displayName) },
                                onClick = {
                                    onTargetCurveChange(curve)
                                    targetMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp)
                .padding(vertical = 4.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (isInteractive && bands.isNotEmpty()) {
                            Modifier
                                .pointerInput(bands) {
                                    detectTapGestures { offset ->
                                        val width = size.width
                                        if (width > 0) {
                                            val logFreq = logMinFreq + (offset.x / width) * (logMaxFreq - logMinFreq)
                                            val closest = bands.minByOrNull {
                                                abs(log10(it.frequency.coerceIn(minFreq, maxFreq)) - logFreq)
                                            }
                                            if (closest != null) {
                                                onBandTap?.invoke(closest)
                                            }
                                        }
                                    }
                                }
                                .pointerInput(bands) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val width = size.width
                                            if (width > 0) {
                                                val logFreq = logMinFreq + (offset.x / width) * (logMaxFreq - logMinFreq)
                                                val closest = bands.minByOrNull {
                                                    abs(log10(it.frequency.coerceIn(minFreq, maxFreq)) - logFreq)
                                                }
                                                activeDragBandIndex = closest?.index
                                            }
                                        },
                                        onDragEnd = { activeDragBandIndex = null },
                                        onDragCancel = { activeDragBandIndex = null }
                                    ) { change, _ ->
                                        change.consume()
                                        val x = change.position.x
                                        val y = change.position.y
                                        val width = size.width
                                        val height = size.height

                                        if (width > 0 && height > 0) {
                                            val targetIdx = activeDragBandIndex ?: run {
                                                val logFreq = logMinFreq + (x / width) * (logMaxFreq - logMinFreq)
                                                bands.minByOrNull {
                                                    abs(log10(it.frequency.coerceIn(minFreq, maxFreq)) - logFreq)
                                                }?.index
                                            }
                                            if (targetIdx != null) {
                                                val normY = (y / height).coerceIn(0f, 1f)
                                                val gain = maxDb - normY * (maxDb - minDb)
                                                val snapped = ((gain.coerceIn(minDb, maxDb)) * 2f).toInt() / 2f
                                                onBandGainChange(targetIdx, snapped)
                                            }
                                        }
                                    }
                                }
                        } else Modifier
                    )
            ) {
                val width = size.width
                val height = size.height
                val bottomLabelPad = 18.dp.toPx()
                val plotHeight = (height - bottomLabelPad).coerceAtLeast(40f)

                fun freqToX(f: Float): Float {
                    val logF = log10(f.coerceIn(minFreq, maxFreq))
                    return ((logF - logMinFreq) / (logMaxFreq - logMinFreq)) * width
                }

                fun dbToY(db: Float): Float {
                    val clamped = db.coerceIn(minDb, maxDb)
                    return plotHeight - ((clamped - minDb) / (maxDb - minDb)) * plotHeight
                }

                // 1. Grid Lines (dB)
                val dbSteps = listOf(-10f, -5f, 0f, 5f, 10f)
                for (db in dbSteps) {
                    val y = dbToY(db)
                    val isZero = db == 0f
                    drawLine(
                        color = if (isZero) onSurfaceVariant.copy(alpha = 0.35f) else onSurfaceVariant.copy(alpha = 0.12f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = if (isZero) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }

                // dB Labels on Left
                drawContext.canvas.nativeCanvas.apply {
                    drawText("+10", 6f, dbToY(10f) - 6f, labelPaint)
                    drawText("0 dB", 6f, dbToY(0f) - 6f, labelPaint)
                    drawText("-10", 6f, dbToY(-10f) - 6f, labelPaint)
                }

                // Frequency grid markers + labels
                val freqMarkers = listOf(50f to "50", 100f to "100", 500f to "500", 1000f to "1k", 5000f to "5k", 10000f to "10k")
                for ((f, label) in freqMarkers) {
                    val x = freqToX(f)
                    drawLine(
                        color = onSurfaceVariant.copy(alpha = 0.10f),
                        start = Offset(x, 0f),
                        end = Offset(x, plotHeight),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        (x - 14f).coerceIn(4f, width - 36f),
                        height - 4f,
                        labelPaint
                    )
                }

                // 2. Live FFT Spectrum Bars
                if (fftMagnitudes != null && fftMagnitudes.isNotEmpty()) {
                    val numBars = fftMagnitudes.size
                    val barWidth = (width / numBars) * 0.72f
                    val barSpacing = (width / numBars) * 0.28f

                    for (i in 0 until numBars) {
                        val mag = fftMagnitudes[i].coerceIn(0f, 1f)
                        val barH = mag * plotHeight * 0.78f
                        val bx = i * (barWidth + barSpacing) + barSpacing / 2f
                        val by = plotHeight - barH

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    tertiaryColor.copy(alpha = 0.50f),
                                    secondaryColor.copy(alpha = 0.14f)
                                ),
                                startY = by,
                                endY = plotHeight
                            ),
                            topLeft = Offset(bx, by),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                }

                // 3. Target Curve Reference Line (Dashed)
                if (targetCurve != TargetCurve.NONE) {
                    val targetPath = Path()
                    val numPoints = 120
                    var firstTargetPoint = true

                    for (i in 0..numPoints) {
                        val normX = i / numPoints.toFloat()
                        val logF = logMinFreq + normX * (logMaxFreq - logMinFreq)
                        val f = 10f.pow(logF)

                        val targetGain = calculateTargetCurveGain(targetCurve, f)
                        val x = normX * width
                        val y = dbToY(targetGain)

                        if (firstTargetPoint) {
                            targetPath.moveTo(x, y)
                            firstTargetPoint = false
                        } else {
                            targetPath.lineTo(x, y)
                        }
                    }

                    drawPath(
                        path = targetPath,
                        color = targetCurveColor.copy(alpha = 0.85f),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                        )
                    )
                }

                // 4. Combined Frequency Response Curve (centered at band gains so nodes match curve)
                val path = Path()
                val fillPath = Path()
                val numPoints = 140
                val zeroY = dbToY(0f)
                var firstPoint = true

                for (i in 0..numPoints) {
                    val normX = i / numPoints.toFloat()
                    val logF = logMinFreq + normX * (logMaxFreq - logMinFreq)
                    val f = 10f.pow(logF)

                    var totalGainDb = 0f
                    for (band in bands) {
                        if (!band.enabled || band.gain == 0f) continue
                        val f0 = band.frequency.coerceAtLeast(10f)
                        val q = band.q.coerceAtLeast(0.1f)
                        val octaves = ln(f / f0) / ln(2.0f)

                        val response = when (band.type) {
                            FilterType.PEAK -> band.gain / (1.0f + (octaves * q).pow(2))
                            FilterType.LOW_SHELF -> if (f <= f0) band.gain else band.gain / (1.0f + (octaves * q).pow(2))
                            FilterType.HIGH_SHELF -> if (f >= f0) band.gain else band.gain / (1.0f + (octaves * q).pow(2))
                            FilterType.LOW_PASS -> if (f > f0) -24f * log2(f / f0) else 0f
                            FilterType.HIGH_PASS -> if (f < f0) -24f * log2(f0 / f) else 0f
                            FilterType.NOTCH -> if (abs(f - f0) < f0 / (2 * q)) -24f else 0f
                            FilterType.BAND_PASS -> band.gain / (1.0f + (octaves * q).pow(2))
                        }
                        totalGainDb += response
                    }

                    val x = normX * width
                    val y = dbToY(totalGainDb)

                    if (firstPoint) {
                        path.moveTo(x, y)
                        fillPath.moveTo(x, zeroY)
                        fillPath.lineTo(x, y)
                        firstPoint = false
                    } else {
                        path.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }

                fillPath.lineTo(width, zeroY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.36f),
                            primaryContainer.copy(alpha = 0.04f)
                        ),
                        startY = 0f,
                        endY = plotHeight
                    )
                )

                drawPath(
                    path = path,
                    color = primaryColor,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // 5. Band Control Nodes
                for (band in bands) {
                    val x = freqToX(band.frequency)
                    val y = dbToY(band.gain)
                    val isDraggingThis = activeDragBandIndex == band.index

                    drawCircle(
                        color = primaryColor.copy(alpha = if (isDraggingThis) 0.40f else 0.22f),
                        radius = if (isDraggingThis) 13.dp.toPx() else 8.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = if (band.enabled) primaryColor else onSurfaceVariant,
                        radius = if (isDraggingThis) 6.5.dp.toPx() else 4.5.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = surfaceColor,
                        radius = if (isDraggingThis) 2.5.dp.toPx() else 1.8.dp.toPx(),
                        center = Offset(x, y)
                    )
                }
            }

            // Live Drag Tooltip Badge
            val draggingBand = activeDragBandIndex?.let { idx -> bands.find { it.index == idx } }
            androidx.compose.animation.AnimatedVisibility(
                visible = draggingBand != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                if (draggingBand != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        tonalElevation = 4.dp
                    ) {
                        val freqLabel = if (draggingBand.frequency >= 1000f) {
                            String.format(Locale.US, "%.1f kHz", draggingBand.frequency / 1000f)
                        } else {
                            "${draggingBand.frequency.toInt()} Hz"
                        }
                        val sign = if (draggingBand.gain > 0f) "+" else ""
                        Text(
                            text = "$freqLabel • $sign${String.format(Locale.US, "%.1f", draggingBand.gain)} dB",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Stereo Peak VU Meter Bar OR Visualizer Permission Prompt
        if (!hasVisualizerPermission && onRequestVisualizerPermission != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.visualizer_drag_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onRequestVisualizerPermission,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.visualizer_enable_prompt),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        } else if (peakLevels != null) {
            val (levelL, levelR) = peakLevels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "L",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.width(14.dp)
                )
                VuMeter(level = levelL, modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "R",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.width(14.dp)
                )
                VuMeter(level = levelR, modifier = Modifier.weight(1f))
            }
        }

        if (preampGain != 0f) {
            Text(
                text = "Preamp headroom offset: ${if (preampGain > 0) "+" else ""}${String.format(Locale.US, "%.1f", preampGain)} dB",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

private fun calculateTargetCurveGain(target: TargetCurve, freq: Float): Float {
    return when (target) {
        TargetCurve.HARMAN_OVER_EAR -> {
            val bass = if (freq < 200f) 5.5f * (1f - freq / 200f).pow(1.5f) else 0f
            val earGain = 8.5f * exp(-0.5f * (log10(freq / 3000f) / 0.25f).pow(2))
            val treble = if (freq > 10000f) -4.0f * (freq - 10000f) / 10000f else 0f
            (bass + earGain + treble).coerceIn(-15f, 15f)
        }
        TargetCurve.HARMAN_IN_EAR -> {
            val bass = if (freq < 200f) 9.0f * (1f - freq / 200f).pow(1.5f) else 0f
            val earGain = 10.5f * exp(-0.5f * (log10(freq / 2800f) / 0.22f).pow(2))
            val treble = if (freq > 10000f) -3.0f * (freq - 10000f) / 10000f else 0f
            (bass + earGain + treble).coerceIn(-15f, 15f)
        }
        TargetCurve.IEF_NEUTRAL -> {
            7.5f * exp(-0.5f * (log10(freq / 3000f) / 0.28f).pow(2))
        }
        TargetCurve.DIFFUSE_FIELD -> {
            11.0f * exp(-0.5f * (log10(freq / 3000f) / 0.25f).pow(2)) - 2.0f
        }
        TargetCurve.FREE_FIELD -> {
            13.0f * exp(-0.5f * (log10(freq / 2800f) / 0.22f).pow(2)) - 3.0f
        }
        TargetCurve.NONE -> 0f
    }
}

@Composable
private fun VuMeter(level: Float, modifier: Modifier = Modifier) {
    val clamped = level.coerceIn(0f, 1.2f)
    val isClipping = clamped >= 1.0f
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error

    Surface(
        modifier = modifier.height(7.dp),
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val fillWidth = size.width * clamped.coerceAtMost(1f)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.7f),
                            if (isClipping) error else primary
                        )
                    ),
                    size = Size(fillWidth, size.height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
    }
}
