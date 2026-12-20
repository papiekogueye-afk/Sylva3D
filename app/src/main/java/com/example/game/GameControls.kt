package com.example.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberSolar
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanTech
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ForestGlass
import com.example.ui.theme.ForestGlassStrong
import com.example.ui.theme.TextPrimary

/**
 * Full-screen transparent aim drag zone sitting behind HUD buttons.
 * Supports smooth drag aiming with any finger not occupied by a control button.
 */
@Composable
fun AimLookLayer(
    onLookDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    val pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        if (delta.x != 0f || delta.y != 0f) {
                            onLookDelta(delta.x, delta.y)
                            change.consume()
                        }
                    }
                }
            }
    )
}

/**
 * Ergonomic, unmistakable directional movement D-Pad + quick turn buttons.
 */
@Composable
fun MovementControlsPad(
    forwardActive: Boolean,
    backwardActive: Boolean,
    leftActive: Boolean,
    rightActive: Boolean,
    onForward: (Boolean) -> Unit,
    onBackward: (Boolean) -> Unit,
    onLeft: (Boolean) -> Unit,
    onRight: (Boolean) -> Unit,
    onTurnLeft: (Boolean) -> Unit,
    onTurnRight: (Boolean) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val btnSize = if (compact) 48.dp else 56.dp
    val centerSize = if (compact) 44.dp else 48.dp
    val gap = if (compact) 3.dp else 4.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        // Optional button-turn row (super handy on emulator mouse!)
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HoldIconButton(
                icon = Icons.AutoMirrored.Filled.RotateLeft,
                contentDesc = stringResource(R.string.ctrl_turn_left),
                size = 48.dp,
                activeColor = CyanTech,
                testTag = "btn_turn_left",
                onHeldChange = onTurnLeft
            )
            HoldIconButton(
                icon = Icons.AutoMirrored.Filled.RotateRight,
                contentDesc = stringResource(R.string.ctrl_turn_right),
                size = 48.dp,
                activeColor = CyanTech,
                testTag = "btn_turn_right",
                onHeldChange = onTurnRight
            )
        }

        // Classic bright tactile Cross D-Pad
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            HoldDirectionButton(
                icon = Icons.Filled.KeyboardArrowUp,
                label = "AV.",
                contentDesc = stringResource(R.string.ctrl_move_up),
                externallyActive = forwardActive,
                size = btnSize,
                testTag = "btn_move_forward",
                onHeldChange = onForward
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoldDirectionButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    label = "G.",
                    contentDesc = stringResource(R.string.ctrl_move_left),
                    externallyActive = leftActive,
                    size = btnSize,
                    testTag = "btn_move_left",
                    onHeldChange = onLeft
                )
                Box(
                    modifier = Modifier
                        .size(centerSize)
                        .clip(CircleShape)
                        .background(ForestGlass.copy(alpha = 0.52f))
                        .border(1.dp, EmeraldAccent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "BOUGER",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = if (compact) 7.sp else 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldAccent.copy(alpha = 0.85f)
                    )
                }
                HoldDirectionButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    label = "D.",
                    contentDesc = stringResource(R.string.ctrl_move_right),
                    externallyActive = rightActive,
                    size = btnSize,
                    testTag = "btn_move_right",
                    onHeldChange = onRight
                )
            }
            HoldDirectionButton(
                icon = Icons.Filled.KeyboardArrowDown,
                label = "ARR.",
                contentDesc = stringResource(R.string.ctrl_move_down),
                externallyActive = backwardActive,
                size = btnSize,
                testTag = "btn_move_backward",
                onHeldChange = onBackward
            )
        }
    }
}

@Composable
private fun HoldDirectionButton(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    externallyActive: Boolean,
    size: Dp,
    testTag: String,
    onHeldChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val active = pressed || externallyActive
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                if (active) EmeraldAccent.copy(alpha = 0.36f)
                else ForestGlassStrong
            )
            .border(
                width = if (active) 2.dp else 1.4.dp,
                color = if (active) EmeraldAccent else EmeraldAccent.copy(alpha = 0.55f),
                shape = shape
            )
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onHeldChange(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        onHeldChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (active) Color.White else EmeraldAccent,
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 8.sp,
                color = if (active) Color.White else TextPrimary.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun HoldIconButton(
    icon: ImageVector,
    contentDesc: String,
    size: Dp,
    activeColor: Color,
    testTag: String,
    onHeldChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (pressed) activeColor.copy(alpha = 0.32f) else ForestGlass)
            .border(1.3.dp, if (pressed) activeColor else activeColor.copy(alpha = 0.55f), CircleShape)
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onHeldChange(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        onHeldChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (pressed) Color.White else activeColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Right-side FPS combat cluster: FIRE trigger, Jump, Dash, Reload, Grenade.
 */
@Composable
fun CombatControlsCluster(
    snapshot: HudSnapshot,
    onFiring: (Boolean) -> Unit,
    onJump: () -> Unit,
    onDash: () -> Unit,
    onReload: () -> Unit,
    onGrenade: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    var firePressed by remember { mutableStateOf(false) }
    val utilSize = if (compact) 48.dp else 54.dp
    val fireSize = if (compact) 76.dp else 86.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        // Upper tactical utility arc: Grenade + Reload
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TacticalCooldownButton(
                icon = Icons.Filled.LocalFireDepartment,
                label = "${snapshot.grenades}",
                contentDesc = stringResource(R.string.ctrl_grenade),
                accent = CrimsonDanger,
                buttonSize = utilSize,
                cooldownFraction = if (snapshot.grenades > 0) snapshot.grenadeCooldown else 1f,
                testTag = "btn_grenade",
                onClick = onGrenade
            )
            TacticalCooldownButton(
                icon = Icons.Filled.Refresh,
                label = stringResource(R.string.ctrl_reload),
                contentDesc = stringResource(R.string.ctrl_reload),
                accent = AmberSolar,
                buttonSize = utilSize,
                cooldownFraction = if (snapshot.reloading) 1f - snapshot.reloadProgress else 0f,
                testTag = "btn_reload",
                onClick = onReload
            )
        }

        // Bottom row: Jump + Dash + Big Glowing FIRE Trigger!
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TacticalCooldownButton(
                    icon = Icons.Filled.Bolt,
                    label = stringResource(R.string.ctrl_dash),
                    contentDesc = stringResource(R.string.ctrl_dash),
                    accent = CyanTech,
                    buttonSize = utilSize,
                    cooldownFraction = snapshot.dashCooldown,
                    testTag = "btn_dash",
                    onClick = onDash
                )
                TacticalCooldownButton(
                    icon = Icons.Filled.ArrowUpward,
                    label = stringResource(R.string.ctrl_jump),
                    contentDesc = stringResource(R.string.ctrl_jump),
                    accent = EmeraldAccent,
                    buttonSize = utilSize,
                    cooldownFraction = 0f,
                    testTag = "btn_jump",
                    onClick = onJump
                )
            }

            // Big iconic FPS FIRE button
            Box(
                modifier = Modifier
                    .size(fireSize)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (firePressed) {
                                listOf(AmberSolar.copy(alpha = 0.92f), CrimsonDanger.copy(alpha = 0.85f))
                            } else {
                                listOf(AmberSolar.copy(alpha = 0.42f), ForestGlassStrong)
                            }
                        )
                    )
                    .border(
                        width = if (firePressed) 3.dp else 2.2.dp,
                        color = if (firePressed) Color.White else AmberSolar,
                        shape = CircleShape
                    )
                    .testTag("btn_fire")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            firePressed = true
                            onFiring(true)
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                }
                            } finally {
                                firePressed = false
                                onFiring(false)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = stringResource(R.string.ctrl_fire),
                        tint = if (firePressed) Color.White else AmberSolar,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.ctrl_fire),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (firePressed) Color.White else TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TacticalCooldownButton(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    accent: Color,
    buttonSize: Dp,
    cooldownFraction: Float,
    testTag: String,
    onClick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val ready = cooldownFraction <= 0.01f

    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .background(if (pressed) accent.copy(alpha = 0.35f) else ForestGlassStrong)
            .border(1.5.dp, if (ready) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.25f), CircleShape)
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onClick()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (cooldownFraction > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = accent.copy(alpha = 0.8f),
                    startAngle = -90f,
                    sweepAngle = -360f * cooldownFraction,
                    useCenter = false,
                    topLeft = Offset.Zero,
                    size = Size(size.width, size.height),
                    style = stroke
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (ready) accent else accent.copy(alpha = 0.45f),
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = if (ready) TextPrimary else TextPrimary.copy(alpha = 0.5f)
            )
        }
    }
}
