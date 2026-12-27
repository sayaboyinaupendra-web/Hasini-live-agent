package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight, GPU-friendly frosted glass UI primitives for Hasini.
 *
 * Uses translucent layered gradients + crisp 1.dp diagonal specular rim borders
 * (zero real-time `Modifier.blur()`, so scrolling stays locked at 60-120fps on OPPO ColorOS).
 */
@Composable
fun rememberGlassRimBrush(
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryAccent: Color = MaterialTheme.colorScheme.secondary,
    strong: Boolean = false
): Brush = remember(accentColor, secondaryAccent, strong) {
    Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (strong) 0.42f else 0.30f),
            accentColor.copy(alpha = if (strong) 0.42f else 0.22f),
            secondaryAccent.copy(alpha = if (strong) 0.28f else 0.14f),
            Color.White.copy(alpha = 0.08f)
        )
    )
}

@Composable
fun rememberGlassFillBrush(
    tintColor: Color = Color.White,
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary
): Brush = remember(tintColor, selected, accentColor) {
    if (selected) {
        Brush.verticalGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.28f),
                accentColor.copy(alpha = 0.14f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                tintColor.copy(alpha = 0.12f),
                tintColor.copy(alpha = 0.04f)
            )
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryAccent: Color = MaterialTheme.colorScheme.secondary,
    borderWidth: Dp = 1.dp,
    strongHighlight: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "glass_card_scale"
    )
    val fillBrush = rememberGlassFillBrush(accentColor = accentColor)
    val rimBrush = rememberGlassRimBrush(
        accentColor = accentColor,
        secondaryAccent = secondaryAccent,
        strong = strongHighlight
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .let { base ->
                if (onClick != null) {
                    base
                        .clip(shape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onClick()
                            }
                        )
                } else {
                    base
                }
            },
        shape = shape,
        color = Color(0xFF0E1629).copy(alpha = 0.62f),
        border = BorderStroke(borderWidth, rimBrush)
    ) {
        Column(
            modifier = Modifier
                .background(fillBrush)
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryAccent: Color = MaterialTheme.colorScheme.secondary,
    contentColor: Color = Color.White,
    filled: Boolean = false,
    shape: Shape = RoundedCornerShape(16.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "glass_button_scale"
    )
    val alpha = if (enabled) 1f else 0.45f
    val fillBrush = remember(filled, accentColor, secondaryAccent) {
        if (filled) {
            Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.92f),
                    secondaryAccent.copy(alpha = 0.78f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.14f),
                    Color.White.copy(alpha = 0.05f)
                )
            )
        }
    }
    val rimBrush = rememberGlassRimBrush(
        accentColor = accentColor,
        secondaryAccent = secondaryAccent,
        strong = filled
    )

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            },
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, rimBrush),
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier
                    .background(fillBrush)
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    tint: Color = Color.White,
    selected: Boolean = false,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    shape: Shape = CircleShape
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.93f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "glass_icon_btn_scale"
    )
    val fillBrush = rememberGlassFillBrush(selected = selected, accentColor = accentColor)
    val rimBrush = rememberGlassRimBrush(
        accentColor = accentColor,
        strong = selected
    )

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size.coerceAtLeast(48.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            },
        shape = shape,
        color = Color(0xFF0E1629).copy(alpha = if (selected) 0.80f else 0.56f),
        border = BorderStroke(1.dp, rimBrush),
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource
    ) {
        Box(
            modifier = Modifier.background(fillBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    count: Int? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "glass_chip_scale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
        label = "glass_chip_text"
    )
    val fillBrush = rememberGlassFillBrush(selected = selected, accentColor = accentColor)
    val rimBrush = rememberGlassRimBrush(
        accentColor = accentColor,
        strong = selected
    )

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFF0D1528).copy(alpha = if (selected) 0.78f else 0.45f),
        border = BorderStroke(if (selected) 1.2.dp else 1.dp, rimBrush),
        onClick = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .background(fillBrush)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) accentColor else contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (count != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) accentColor else Color.White.copy(alpha = 0.55f),
                    maxLines = 1
                )
            }
        }
    }
}
