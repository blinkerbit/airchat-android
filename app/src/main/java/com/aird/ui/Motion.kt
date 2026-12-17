package com.aird.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aird.designsystem.haptics.LocalAirdHaptics
import com.aird.designsystem.motion.AirdMotion

val LocalAirdReducedMotion get() = com.aird.designsystem.motion.LocalReducedMotion

@Composable
fun pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !LocalAirdReducedMotion.current) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 1500f),
        label = "press",
    )
    return Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun PressIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalAirdHaptics.current
    IconButton(
        onClick = {
            haptics.lightTick()
            onClick()
        },
        modifier = modifier.then(pressScale(interaction)),
        enabled = enabled,
        interactionSource = interaction,
        content = content,
    )
}

@Composable
fun enterRiseModifier(id: String, enter: Boolean): Modifier {
    val reduced = LocalAirdReducedMotion.current
    val play = remember(id) { enter && !reduced }
    val rise = with(LocalDensity.current) { 8.dp.toPx() }
    var target by remember(id) { mutableFloatStateOf(if (play) 0f else 1f) }
    LaunchedEffect(id) { target = 1f }
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "messageEnter",
    )
    if (!play) return Modifier
    return Modifier.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * rise
    }
}

@Composable
fun airdEnter(): EnterTransition = airdEnter(LocalAirdReducedMotion.current)

fun airdEnter(reduced: Boolean): EnterTransition = AirdMotion.push(reduced)

@Composable
fun airdExit(): ExitTransition = airdExit(LocalAirdReducedMotion.current)

fun airdExit(reduced: Boolean): ExitTransition = AirdMotion.popExit(reduced)

@Composable
fun airdReveal(): EnterTransition = airdReveal(LocalAirdReducedMotion.current)

fun airdReveal(reduced: Boolean): EnterTransition = AirdMotion.reveal(reduced)

@Composable
fun airdHide(): ExitTransition = airdHide(LocalAirdReducedMotion.current)

fun airdHide(reduced: Boolean): ExitTransition = AirdMotion.hide(reduced)

@Composable
fun airdInset(depth: Int): Dp {
    val target = 16.dp * depth
    if (LocalAirdReducedMotion.current) return target
    val inset by androidx.compose.animation.core.animateDpAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "indent",
    )
    return inset
}
