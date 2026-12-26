package com.android.airlink.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme

/** Title row of a full screen. Without [onBack] the title starts at the screen margin. */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (onBack != null) 8.dp else 24.dp, end = 12.dp)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) IconAction(AirLinkIcons.ArrowBack, "Back", onBack)
        Text(
            title,
            style = AirLinkTheme.type.titleLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (onBack != null) 4.dp else 0.dp)
                .semantics { heading() }
        )
        actions()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = AirLinkTheme.type.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = AirLinkTheme.colors.textSecondary,
        modifier = modifier.semantics { heading() }
    )
}

@Composable
fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AirLinkTheme.colors
    val shape = CircleShape
    // The chip is 36 high; the area around it is part of the touch target.
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = AirLinkTheme.type.titleSmall,
            color = if (selected) colors.background else colors.text,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(shape)
                .background(if (selected) colors.text else Color.Transparent)
                .then(if (selected) Modifier else Modifier.border(1.5.dp, colors.outline, shape))
                .padding(horizontal = 16.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun <T> SegmentedControl(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceHigh)
            .padding(4.dp)
            .selectableGroup()
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isSelected) colors.text else Color.Transparent)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = AirLinkTheme.type.titleSmall,
                    color = if (isSelected) colors.background else colors.text,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun RadioRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AirLinkTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 24.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .border(2.5.dp, if (selected) colors.text else colors.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Box(Modifier.size(12.dp).background(colors.text, CircleShape))
        }
        TitleAndSubtitle(title, subtitle, Modifier.weight(1f))
    }
}

/** A row with an icon, two lines of text and something at the end. Used for settings and access. */
@Composable
fun InfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    iconTint: Color = AirLinkTheme.colors.textSecondary,
    subtitleContent: (@Composable () -> Unit)? = null,
    end: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        if (subtitleContent != null) {
            Column(Modifier.weight(1f)) {
                Text(title, style = AirLinkTheme.type.bodyLarge, fontWeight = FontWeight.Medium)
                subtitleContent()
            }
        } else {
            TitleAndSubtitle(title, subtitle, Modifier.weight(1f))
        }
        end()
    }
}

@Composable
private fun TitleAndSubtitle(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = AirLinkTheme.type.bodyLarge, fontWeight = FontWeight.Medium)
        if (subtitle != null) {
            Text(subtitle, style = AirLinkTheme.type.bodyMedium, color = AirLinkTheme.colors.textSecondary)
        }
    }
}

/** A large name on a line that turns into the link while it is being edited. */
@Composable
fun NameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        Text("Name", style = AirLinkTheme.type.bodyMedium, color = colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = AirLinkTheme.type.headlineSmall.copy(color = colors.text),
            cursorBrush = SolidColor(colors.linkText),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { onDone() },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Phone name" }
                .padding(vertical = 10.dp)
        )
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(
                    if (focused) Brush.horizontalGradient(colors.linkColors) else SolidColor(colors.linkTrack),
                    CircleShape
                )
        )
    }
}

/** Icon, headline and explanation for a screen with nothing else to show. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(40.dp))
        Text(
            title,
            style = AirLinkTheme.type.headlineSmall,
            modifier = Modifier.padding(top = 14.dp).semantics { heading() }
        )
        Text(body, style = AirLinkTheme.type.bodyLarge, color = colors.textSecondary)
    }
}
