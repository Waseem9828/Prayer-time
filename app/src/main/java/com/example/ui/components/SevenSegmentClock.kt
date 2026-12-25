package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.LocalNamazPalette

/**
 * Crisp 7-segment LED digital clock matching the classic mosque board clock aesthetic.
 */
@Composable
fun SevenSegmentClock(
    hours: String,
    minutes: String,
    seconds: String,
    amPm: String?,
    colonVisible: Boolean,
    modifier: Modifier = Modifier,
    digitHeight: Dp = 36.dp
) {
    val palette = LocalNamazPalette.current
    val digitWidth = digitHeight * 0.56f
    val colonWidth = digitHeight * 0.22f
    val spacing = digitHeight * 0.1f

    val spokenTime = buildString {
        append("$hours:$minutes:$seconds")
        if (!amPm.isNullOrEmpty()) append(" $amPm")
    }

    Row(
        modifier = modifier.semantics { contentDescription = "Current time $spokenTime" },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        hours.forEach { ch ->
            SevenSegmentDigit(
                char = ch,
                activeColor = palette.clockActive,
                ghostColor = palette.clockGhost,
                modifier = Modifier
                    .width(digitWidth)
                    .height(digitHeight)
            )
        }
        SevenSegmentColon(
            visible = colonVisible,
            activeColor = palette.clockActive,
            ghostColor = palette.clockGhost,
            modifier = Modifier
                .width(colonWidth)
                .height(digitHeight)
        )
        minutes.forEach { ch ->
            SevenSegmentDigit(
                char = ch,
                activeColor = palette.clockActive,
                ghostColor = palette.clockGhost,
                modifier = Modifier
                    .width(digitWidth)
                    .height(digitHeight)
            )
        }
        SevenSegmentColon(
            visible = colonVisible,
            activeColor = palette.clockActive,
            ghostColor = palette.clockGhost,
            modifier = Modifier
                .width(colonWidth)
                .height(digitHeight)
        )
        seconds.forEach { ch ->
            SevenSegmentDigit(
                char = ch,
                activeColor = palette.clockActive,
                ghostColor = palette.clockGhost,
                modifier = Modifier
                    .width(digitWidth)
                    .height(digitHeight)
            )
        }
        if (!amPm.isNullOrEmpty()) {
            Text(
                text = amPm,
                fontFamily = JakartaFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = palette.inkPrimary,
                modifier = Modifier.padding(start = 2.dp, bottom = 0.dp)
            )
        }
    }
}

private val SEGMENT_MAP = mapOf(
    // a, b, c, d, e, f, g
    '0' to booleanArrayOf(true, true, true, true, true, true, false),
    '1' to booleanArrayOf(false, true, true, false, false, false, false),
    '2' to booleanArrayOf(true, true, false, true, true, false, true),
    '3' to booleanArrayOf(true, true, true, true, false, false, true),
    '4' to booleanArrayOf(false, true, true, false, false, true, true),
    '5' to booleanArrayOf(true, false, true, true, false, true, true),
    '6' to booleanArrayOf(true, false, true, true, true, true, true),
    '7' to booleanArrayOf(true, true, true, false, false, false, false),
    '8' to booleanArrayOf(true, true, true, true, true, true, true),
    '9' to booleanArrayOf(true, true, true, true, false, true, true),
    '-' to booleanArrayOf(false, false, false, false, false, false, true)
)

@Composable
private fun SevenSegmentDigit(
    char: Char,
    activeColor: Color,
    ghostColor: Color,
    modifier: Modifier = Modifier
) {
    val active = SEGMENT_MAP[char] ?: BooleanArray(7)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val t = (w * 0.2f).coerceAtLeast(3f) // segment thickness
        val g = t * 0.28f // gap between segments
        val midY = h / 2f

        // Segment A (top horizontal)
        drawHorizontalSegment(
            left = g,
            right = w - g,
            top = 0f,
            thickness = t,
            color = if (active[0]) activeColor else ghostColor
        )
        // Segment B (top-right vertical)
        drawVerticalSegment(
            x = w - t,
            top = g,
            bottom = midY - g * 0.6f,
            thickness = t,
            color = if (active[1]) activeColor else ghostColor
        )
        // Segment C (bottom-right vertical)
        drawVerticalSegment(
            x = w - t,
            top = midY + g * 0.6f,
            bottom = h - g,
            thickness = t,
            color = if (active[2]) activeColor else ghostColor
        )
        // Segment D (bottom horizontal)
        drawHorizontalSegment(
            left = g,
            right = w - g,
            top = h - t,
            thickness = t,
            color = if (active[3]) activeColor else ghostColor
        )
        // Segment E (bottom-left vertical)
        drawVerticalSegment(
            x = 0f,
            top = midY + g * 0.6f,
            bottom = h - g,
            thickness = t,
            color = if (active[4]) activeColor else ghostColor
        )
        // Segment F (top-left vertical)
        drawVerticalSegment(
            x = 0f,
            top = g,
            bottom = midY - g * 0.6f,
            thickness = t,
            color = if (active[5]) activeColor else ghostColor
        )
        // Segment G (middle horizontal)
        drawHorizontalSegment(
            left = g,
            right = w - g,
            top = midY - t / 2f,
            thickness = t,
            color = if (active[6]) activeColor else ghostColor
        )
    }
}

private fun DrawScope.drawHorizontalSegment(
    left: Float,
    right: Float,
    top: Float,
    thickness: Float,
    color: Color
) {
    val bev = thickness / 2f
    val path = Path().apply {
        moveTo(left, top + bev)
        lineTo(left + bev, top)
        lineTo(right - bev, top)
        lineTo(right, top + bev)
        lineTo(right - bev, top + thickness)
        lineTo(left + bev, top + thickness)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawVerticalSegment(
    x: Float,
    top: Float,
    bottom: Float,
    thickness: Float,
    color: Color
) {
    val bev = thickness / 2f
    val path = Path().apply {
        moveTo(x + bev, top)
        lineTo(x + thickness, top + bev)
        lineTo(x + thickness, bottom - bev)
        lineTo(x + bev, bottom)
        lineTo(x, bottom - bev)
        lineTo(x, top + bev)
        close()
    }
    drawPath(path, color = color)
}

@Composable
private fun SevenSegmentColon(
    visible: Boolean,
    activeColor: Color,
    ghostColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = (size.width * 0.34f).coerceAtLeast(2.2f)
        val cx = size.width / 2f
        val color = if (visible) activeColor else ghostColor
        drawCircle(color = color, radius = radius, center = Offset(cx, size.height * 0.3f))
        drawCircle(color = color, radius = radius, center = Offset(cx, size.height * 0.7f))
    }
}
