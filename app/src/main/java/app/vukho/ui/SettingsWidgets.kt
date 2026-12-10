package app.vukho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.vukho.ui.theme.Ios
import app.vukho.ui.theme.Type

@Composable
fun SettingsGroup(
    title: String? = null,
    footer: String? = null,
    inset: Dp = 16.dp,
    card: Color = Ios.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (title != null) {
        TextBlock(
            title,
            Type.section,
            Modifier.padding(start = inset + 16.dp, end = inset + 8.dp, top = 22.dp, bottom = 7.dp),
        )
    } else {
        Spacer(Modifier.height(18.dp))
    }
    Column(
        Modifier
            .padding(horizontal = inset)
            .clip(RoundedCornerShape(12.dp))
            .background(card),
        content = content,
    )
    if (footer != null) {
        TextBlock(
            footer,
            Type.footer,
            Modifier.padding(start = inset + 16.dp, end = inset + 12.dp, top = 7.dp),
        )
    }
}

@Composable
fun Hairline(inset: Dp = 16.dp) {
    Box(
        Modifier
            .padding(start = inset)
            .fillMaxWidth()
            .height(0.6.dp)
            .background(Ios.separator),
    )
}

@Composable
fun SettingsRow(
    title: String,
    value: String? = null,
    subtitle: String? = null,
    icon: (@Composable () -> Unit)? = null,
    valueColor: Color = Ios.secondary,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val click = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = Color.White.copy(alpha = 0.08f)),
            onClick = onClick,
        )
    }
    Row(
        click
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            TextBlock(title, Type.body)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                TextBlock(subtitle, Type.footer)
            }
        }
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            TextBlock(value, Type.value.copy(color = valueColor))
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            GlyphMark(Glyph.ChevronDown, Ios.tertiary, Modifier.size(14.dp))
        }
    }
}

@Composable
fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = Ios.green,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFF39393D),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
fun IosSlider(value: Float, onValueChange: (Float) -> Unit) {
    Slider(
        value = value.coerceIn(0f, 1f),
        onValueChange = onValueChange,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Ios.blue,
            inactiveTrackColor = Color(0xFF3A3A3C),
        ),
    )
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Ios.fill)
            .padding(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) Color(0xFF636366) else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                TextBlock(label, Type.caption.copy(color = if (active) Ios.label else Ios.secondary))
            }
        }
    }
}

@Composable
fun TextBlock(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(text = text, style = style, modifier = modifier)
}

@Composable
fun SegmentBlock(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
}
