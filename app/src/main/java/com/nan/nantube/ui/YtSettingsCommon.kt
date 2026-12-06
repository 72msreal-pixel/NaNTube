package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

internal val YtText @Composable @ReadOnlyComposable get() = NanColors.Solid
internal val YtDivider @Composable @ReadOnlyComposable get() = NanColors.Text.copy(alpha = 0.12f)
internal val YtBlue @Composable @ReadOnlyComposable get() = NanColors.Blue

internal val YtBackArrow: ImageVector by lazy {
    ImageVector.Builder("YtBack", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(21.2f, 11f)
            horizontalLineTo(6.83f)
            lineTo(12.42f, 5.41f)
            lineTo(11f, 4f)
            lineTo(3f, 12f)
            lineTo(11f, 20f)
            lineTo(12.42f, 18.59f)
            lineTo(6.83f, 13f)
            horizontalLineTo(21.2f)
            close()
        }
    }.build()
}

@Composable
internal fun YtSettingsTopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(48.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(YtBackArrow, null, Modifier.size(24.dp), tint = YtText)
        }
        Spacer(Modifier.width(20.dp))
        Text(title, fontSize = 19.5.sp, color = YtText)
    }
}

@Composable
internal fun YtRowTitle(text: String) = Text(text, fontSize = 15.sp, lineHeight = 18.75.sp, color = NanColors.Text)

@Composable
internal fun YtRowSub(text: String) =
    Text(text, fontSize = 13.5.sp, lineHeight = 17.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(top = 2.dp))

@Composable
internal fun YtSectionHeader(text: String) {
    Text(
        text,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = YtText,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 7.dp)
    )
}

@Composable
internal fun YtSectionDivider() = HorizontalDivider(thickness = Dp.Hairline, color = YtDivider)

@Composable
internal fun YtClickRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 17.5.dp)) {
        YtRowTitle(title)
        if (subtitle != null) YtRowSub(subtitle)
    }
}

@Composable
internal fun YtSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit = { onCheckedChange(!checked) }
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 24.dp, top = 17.5.dp, bottom = 17.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            YtRowTitle(title)
            if (subtitle != null) YtRowSub(subtitle)
        }
        Spacer(Modifier.width(16.dp))
        NanSwitch(checked, onCheckedChange)
    }
}

@Composable
internal fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 15.sp, color = NanColors.Text, modifier = Modifier.weight(1f))
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = YtBlue, unselectedColor = NanColors.TextSecondary)
        )
    }
}

@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    label: (T) -> String,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().background(NanColors.Popup, RoundedCornerShape(28.dp)).padding(top = 24.dp, bottom = 8.dp)) {
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = YtText,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
            )
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                options.forEach { option -> ChoiceRow(label(option), option == selected) { onSelect(option) } }
            }
            Row(Modifier.fillMaxWidth().padding(end = 16.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    tr(TextKey.Cancel),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = YtBlue,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 12.dp)
                )
            }
        }
    }
}
