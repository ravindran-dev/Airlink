package com.android.airlink.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme

fun fileIcon(name: String): ImageVector = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg", "avif", "dng" -> AirLinkIcons.Image
    "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "ts" -> AirLinkIcons.Video
    "mp3", "m4a", "wav", "ogg", "opus", "flac", "aac", "amr" -> AirLinkIcons.Music
    "zip", "rar", "7z", "tar", "gz", "tgz", "xz", "bz2" -> AirLinkIcons.Archive
    "apk", "apks", "xapk" -> AirLinkIcons.Android
    else -> AirLinkIcons.Document
}

@Composable
fun FileRow(
    name: String,
    detail: String,
    modifier: Modifier = Modifier,
    minHeight: Dp = 56.dp,
    icon: ImageVector = fileIcon(name),
    /** Replaces [icon]. */
    leading: (@Composable () -> Unit)? = null,
    detailIcon: ImageVector? = null,
    detailColor: androidx.compose.ui.graphics.Color = AirLinkTheme.colors.textSecondary,
    end: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) leading() else Icon(icon, contentDescription = null, tint = AirLinkTheme.colors.textSecondary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            MiddleEllipsisText(name, AirLinkTheme.type.bodyLarge.copy(fontWeight = FontWeight.Medium))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (detailIcon != null) {
                    Icon(detailIcon, contentDescription = null, tint = detailColor, modifier = Modifier.size(16.dp))
                }
                Text(
                    detail,
                    style = AirLinkTheme.type.bodyMedium,
                    color = detailColor,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
        end()
    }
}

@Composable
fun SentMark(text: String) {
    val colors = AirLinkTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(AirLinkIcons.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(22.dp))
        Text(text, style = AirLinkTheme.type.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.success)
    }
}

@Composable
fun SelectionMark(selected: Boolean) {
    val colors = AirLinkTheme.colors
    if (selected) {
        Box(Modifier.size(26.dp).background(colors.text, CircleShape), contentAlignment = Alignment.Center) {
            Icon(AirLinkIcons.Check, contentDescription = null, tint = colors.background, modifier = Modifier.size(20.dp))
        }
    } else {
        Box(Modifier.size(26.dp).border(2.dp, colors.outline, CircleShape))
    }
}

/** A red line such as "Not finished", with an icon so it doesn't rely on colour. */
@Composable
fun ErrorLabel(text: String, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(AirLinkIcons.Error, contentDescription = null, tint = colors.error, modifier = Modifier.size(22.dp))
        Text(text, style = AirLinkTheme.type.titleSmall, color = colors.error)
    }
}
