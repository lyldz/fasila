package com.lyldz.fasila.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.ui.theme.LocalFasilaColors

enum class MainTab(val labelRes: Int) {
    TIMER(R.string.nav_timer),
    HISTORY(R.string.nav_history),
    SETTINGS(R.string.nav_settings)
}

@Composable
fun FasilaBottomBar(
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFasilaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        HorizontalDivider(color = colors.track, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val tint = if (selected) colors.copper else colors.mutedText
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(tab) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TabIcon(tab = tab, tint = tint, selected = selected)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = tint
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, tint: Color, selected: Boolean) {
    val strokeW = if (selected) 2.3f else 1.8f
    Canvas(modifier = Modifier.size(20.dp)) {
        val sw = strokeW * density
        val w = size.width
        val h = size.height
        when (tab) {
            MainTab.TIMER -> {
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = 275f,
                    useCenter = false,
                    topLeft = Offset(sw, sw),
                    size = Size(w - sw * 2, h - sw * 2),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.5f, h * 0.5f),
                    end = Offset(w * 0.5f, h * 0.25f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.5f, h * 0.5f),
                    end = Offset(w * 0.72f, h * 0.5f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
            MainTab.HISTORY -> {
                val barW = sw * 1.15f
                drawLine(
                    color = tint,
                    start = Offset(w * 0.22f, h * 0.82f),
                    end = Offset(w * 0.22f, h * 0.48f),
                    strokeWidth = barW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.82f),
                    end = Offset(w * 0.50f, h * 0.20f),
                    strokeWidth = barW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.78f, h * 0.82f),
                    end = Offset(w * 0.78f, h * 0.36f),
                    strokeWidth = barW,
                    cap = StrokeCap.Round
                )
            }
            MainTab.SETTINGS -> {
                val r = w * 0.26f
                drawCircle(
                    color = tint,
                    radius = r,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = sw)
                )
                val stepAngles = listOf(0.0, 60.0, 120.0, 180.0, 240.0, 300.0)
                stepAngles.forEach { deg ->
                    val rad = Math.toRadians(deg)
                    val inner = r * 1.18f
                    val outer = r * 1.65f
                    drawLine(
                        color = tint,
                        start = Offset(
                            (w * 0.5f + kotlin.math.cos(rad) * inner).toFloat(),
                            (h * 0.5f + kotlin.math.sin(rad) * inner).toFloat()
                        ),
                        end = Offset(
                            (w * 0.5f + kotlin.math.cos(rad) * outer).toFloat(),
                            (h * 0.5f + kotlin.math.sin(rad) * outer).toFloat()
                        ),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
