package io.github.m4hdisa.bridge.ui

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Android TV support in the same APK and the same package as the phone build, so a TV and a
 * phone run one app and configs/settings carry over an update on either. The manifest adds the
 * leanback launcher and a TV banner; here is what the screen needs: knowing it is a TV, and a
 * focus ring the remote's D-pad can be followed by.
 */
fun Context.isTelevision(): Boolean {
    val uiMode = getSystemService(UiModeManager::class.java)
    return uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}

@Composable
fun rememberIsTv(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.isTelevision() }
}

/**
 * The indication every clickable/selectable/toggleable gets (provided as LocalIndication in
 * MainActivity): on a TV the focused thing gets a bright ring and a light fill, so D-pad
 * navigation is visible from the sofa; a press gets a soft wash everywhere. On a phone there
 * is no ring, which keeps the touch design as it was.
 */
class TvFocusIndication(private val tv: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        TvFocusNode(interactionSource, tv)

    override fun equals(other: Any?): Boolean = other is TvFocusIndication && other.tv == tv
    override fun hashCode(): Int = tv.hashCode()
}

private class TvFocusNode(
    private val interactionSource: InteractionSource,
    private val tv: Boolean,
) : Modifier.Node(), DrawModifierNode {
    private var focused by mutableStateOf(false)
    private var pressed by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                }
                // focused/pressed are snapshot state read in draw(), so changing them redraws.
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!focused && !pressed) return
        // Round things (the connect key, icon buttons) get a round ring; wide rows and
        // cards get the cards' corner. The ring sits just inside the bounds so a clip
        // around the clickable cannot cut it off.
        val radius = if (size.width <= size.height * 1.3f) size.minDimension / 2f else 12.dp.toPx()
        val corner = CornerRadius(radius, radius)
        if (pressed) {
            drawRoundRect(Color.White.copy(alpha = 0.08f), cornerRadius = corner)
        }
        if (tv && focused) {
            drawRoundRect(Bridge.brand.copy(alpha = 0.14f), cornerRadius = corner)
            val stroke = 3.dp.toPx()
            drawRoundRect(
                color = Bridge.brand,
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius((radius - stroke / 2f).coerceAtLeast(0f), (radius - stroke / 2f).coerceAtLeast(0f)),
                style = Stroke(stroke),
            )
        }
    }
}
