package com.krono.browser.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun KronoPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(KronoRadii.Pill))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = KronoType.MonoData.copy(fontSize = 11.sp),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun KronoQuickTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    activeColor: Color = KronoColors.ChronoAmber,
    activeBg: Color = KronoColors.ChronoAmberDim,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) activeBg else KronoColors.SurfaceElevated
    val border = if (active) activeColor.copy(alpha = 0.55f) else KronoColors.Hairline
    val iconColor = if (active) activeColor else KronoColors.InkPrimary
    val textColor = if (active) activeColor else KronoColors.InkPrimary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(KronoRadii.Squircle))
            .background(bg)
            .border(BorderStroke(1.dp, border), RoundedCornerShape(KronoRadii.Squircle))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun KronoActionChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    activeAccent: Color = KronoColors.ChronoAmber,
    activeBg: Color = KronoColors.ChronoAmberDim,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (active) activeBg else KronoColors.SurfaceElevated
    val border = if (active) activeAccent.copy(alpha = 0.5f) else KronoColors.Hairline
    val fg = if (active) activeAccent else KronoColors.InkSecondary

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(KronoRadii.Pill))
            .background(bg)
            .border(BorderStroke(1.dp, border), RoundedCornerShape(KronoRadii.Pill))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) activeAccent else KronoColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun KronoSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = KronoColors.InkPrimary,
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = KronoType.MonoData.copy(fontSize = 11.sp),
                color = KronoColors.InkSecondary,
            )
        }
    }
}

@Composable
fun KronoSheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(KronoRadii.Pill))
                .background(KronoColors.SurfacePressed),
        )
    }
}
