package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JakartaFontFamily
import com.example.ui.theme.LocalNamazPalette

data class PrayerRowItem(
    val label: String,
    val time: String
)

@Composable
fun PrayerCard(
    title: String,
    primaryLabel: String,
    primaryTime: String,
    rows: List<PrayerRowItem>,
    isActive: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNamazPalette.current
    val bgColor by animateColorAsState(
        targetValue = if (isActive) palette.activeCard else palette.card,
        animationSpec = tween(durationMillis = 280),
        label = "card_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isActive) palette.onActiveCard else palette.inkPrimary,
        animationSpec = tween(durationMillis = 280),
        label = "card_fg"
    )
    val secondaryColor by animateColorAsState(
        targetValue = if (isActive) palette.onActiveCard.copy(alpha = 0.92f) else palette.inkSecondary,
        animationSpec = tween(durationMillis = 280),
        label = "card_sec"
    )
    val dividerColor by animateColorAsState(
        targetValue = if (isActive) palette.activeDivider else palette.divider,
        animationSpec = tween(durationMillis = 280),
        label = "card_div"
    )
    val headerDividerColor by animateColorAsState(
        targetValue = if (isActive) palette.onActiveCard.copy(alpha = 0.65f) else palette.inkPrimary.copy(alpha = 0.72f),
        animationSpec = tween(durationMillis = 280),
        label = "card_hdiv"
    )

    Surface(
        modifier = modifier
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(4.dp),
        color = bgColor,
        tonalElevation = if (isActive) 2.dp else 0.dp,
        shadowElevation = if (isActive) 3.dp else 0.5.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top prayer title + Start / Khutba large time
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = title,
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 21.sp,
                            lineHeight = 24.sp,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = primaryLabel,
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            color = secondaryColor,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = primaryTime,
                        fontFamily = JakartaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 25.sp,
                        lineHeight = 28.sp,
                        letterSpacing = (-0.5).sp,
                        color = contentColor,
                        maxLines = 1,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = 6.dp),
                    thickness = 0.9.dp,
                    color = headerDividerColor
                )
            }

            // Sub-rows (Jamaat, Qaza, Ishraaq, Chaasht, etc.)
            rows.forEachIndexed { index, row ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.label,
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        )
                        Text(
                            text = row.time,
                            fontFamily = JakartaFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            color = contentColor,
                            maxLines = 1,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    if (index < rows.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = dividerColor
                        )
                    }
                }
            }
        }
    }
}
