package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SubjectTypeInfo
import com.example.ui.theme.ClayTheme

@Composable
fun SubjectTypeBadge(
    subjectTypeInfo: SubjectTypeInfo,
    modifier: Modifier = Modifier,
    iconSize: Dp = 10.5.dp,
    fontSize: TextUnit = 9.5.sp,
    showLabel: Boolean = true
) {
    val clay = ClayTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(clay.badgeFill)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Icon(
            imageVector = subjectTypeInfo.icon,
            contentDescription = subjectTypeInfo.title,
            tint = subjectTypeInfo.primaryColor,
            modifier = Modifier.size(iconSize)
        )
        if (showLabel) {
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = subjectTypeInfo.shortBadge,
                color = clay.badgeText,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SubjectTypeDetailChip(
    subjectTypeInfo: SubjectTypeInfo,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(subjectTypeInfo.primaryColor.copy(alpha = if (clay.isDark) 0.18f else 0.13f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = subjectTypeInfo.icon,
            contentDescription = subjectTypeInfo.title,
            tint = subjectTypeInfo.primaryColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = subjectTypeInfo.title,
            color = clay.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
