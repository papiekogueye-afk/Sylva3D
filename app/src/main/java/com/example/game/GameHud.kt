package com.example.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberSolar
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.ForestGlass
import com.example.ui.theme.ForestGlassStrong
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun GameHudOverlay(
    snapshot: HudSnapshot,
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {

        // 1. Damage vignette & Pickup edge glow (full bleed)
        if (snapshot.damageFlashAlpha > 0.01f || (snapshot.hp / snapshot.maxHp) < 0.28f) {
            val lowHpAlpha = if (snapshot.hp / snapshot.maxHp < 0.28f) 0.24f else 0f
            val alpha = maxOf(snapshot.damageFlashAlpha * 0.55f, lowHpAlpha)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, CrimsonDanger.copy(alpha = alpha)),
                            radius = 950f
                        )
                    )
            )
        }
        if (snapshot.pickupFlashAlpha > 0.01f) {
            val col = if (snapshot.pickupFlashColor == 1) EmeraldAccent else AmberSolar
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, col.copy(alpha = snapshot.pickupFlashAlpha * 0.34f)),
                            radius = 1000f
                        )
                    )
            )
        }

        // 2. Projected 3D Enemy Health Bars & Damage Numbers
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()

            for (bar in snapshot.enemyBars) {
                val px = (bar.screenX * wPx - 28f).roundToInt()
                val py = (bar.screenY * hPx - 12f).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(px, py) }
                        .width(42.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(3.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bar.hpFraction)
                            .height(5.dp)
                            .background(if (bar.hpFraction > 0.45f) AmberSolar else CrimsonDanger)
                    )
                }
            }

            for (dn in snapshot.damageNumbers) {
                val px = (dn.screenX * wPx - 18f).roundToInt()
                val py = (dn.screenY * hPx - 18f).roundToInt()
                Text(
                    text = if (dn.isCrit) "${dn.value}!" else "${dn.value}",
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = if (dn.isCrit) 16.sp else 12.sp,
                    color = if (dn.isCrit) AmberSolar else Color.White,
                    modifier = Modifier
                        .offset { IntOffset(px, py) }
                        .alpha(dn.alpha)
                )
            }
        }

        // 3. Aim / Look transparent touch layer (behind HUD controls!)
        AimLookLayer(onLookDelta = viewModel::addLookDelta)

        // 4. Dynamic FPS Crosshair & Hit Marker
        CrosshairReticle(
            spread = snapshot.crosshairSpread,
            targetLocked = snapshot.targetLocked,
            targetWeakspot = snapshot.targetWeakspot,
            hitMarkerAlpha = snapshot.hitMarkerAlpha,
            hitMarkerCrit = snapshot.hitMarkerCrit,
            hitMarkerKill = snapshot.hitMarkerKill,
            modifier = Modifier.align(Alignment.Center)
        )

        // 5. Wave Announcement Banner
        AnimatedVisibility(
            visible = snapshot.waveBannerAlpha > 0.05f && snapshot.waveBannerText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-88).dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForestGlassStrong)
                    .border(1.5.dp, if (snapshot.bossActive) CrimsonDanger else EmeraldAccent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 22.dp, vertical = 10.dp)
            ) {
                Text(
                    text = snapshot.waveBannerText.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (snapshot.bossActive) CrimsonDanger else EmeraldAccent
                )
            }
        }

        // 6. Adaptive Safe-Area HUD (seamless on BOTH Portrait & Landscape!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val isCompactPortrait = maxWidth < 580.dp

            if (isCompactPortrait) {
                // --- PORTRAIT TOP: Clean stacked 2-row header ---
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            MiniRadar(blips = snapshot.radarBlips, modifier = Modifier.size(62.dp))
                            HpAndScoreBlock(snapshot = snapshot, barWidth = 102.dp)
                        }
                        TopRightActions(
                            soundEnabled = snapshot.soundEnabled,
                            onToggleSound = viewModel::toggleSound,
                            onPause = viewModel::pauseGame
                        )
                    }
                    WaveAndBossBlock(snapshot = snapshot, bossBarWidth = 240.dp)
                }

                // --- PORTRAIT BOTTOM: Weapon Bar cleanly ABOVE D-Pad & Combat Cluster ---
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WeaponAmmoBar(
                        snapshot = snapshot,
                        onSelectWeapon = viewModel::selectWeapon
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        MovementControlsPad(
                            forwardActive = snapshot.movingForward,
                            backwardActive = snapshot.movingBackward,
                            leftActive = snapshot.movingLeft,
                            rightActive = snapshot.movingRight,
                            onForward = viewModel::setMoveForward,
                            onBackward = viewModel::setMoveBackward,
                            onLeft = viewModel::setMoveLeft,
                            onRight = viewModel::setMoveRight,
                            onTurnLeft = viewModel::setTurnLeft,
                            onTurnRight = viewModel::setTurnRight,
                            compact = true
                        )
                        CombatControlsCluster(
                            snapshot = snapshot,
                            onFiring = viewModel::setFiring,
                            onJump = viewModel::triggerJump,
                            onDash = viewModel::triggerDash,
                            onReload = viewModel::triggerReload,
                            onGrenade = viewModel::triggerGrenade,
                            compact = true
                        )
                    }
                }
            } else {
                // --- LANDSCAPE: Spacious single-row Top & Bottom ---
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        MiniRadar(blips = snapshot.radarBlips, modifier = Modifier.size(68.dp))
                        HpAndScoreBlock(snapshot = snapshot, barWidth = 116.dp)
                    }
                    WaveAndBossBlock(snapshot = snapshot, bossBarWidth = 230.dp)
                    TopRightActions(
                        soundEnabled = snapshot.soundEnabled,
                        onToggleSound = viewModel::toggleSound,
                        onPause = viewModel::pauseGame
                    )
                }

                MovementControlsPad(
                    forwardActive = snapshot.movingForward,
                    backwardActive = snapshot.movingBackward,
                    leftActive = snapshot.movingLeft,
                    rightActive = snapshot.movingRight,
                    onForward = viewModel::setMoveForward,
                    onBackward = viewModel::setMoveBackward,
                    onLeft = viewModel::setMoveLeft,
                    onRight = viewModel::setMoveRight,
                    onTurnLeft = viewModel::setTurnLeft,
                    onTurnRight = viewModel::setTurnRight,
                    modifier = Modifier.align(Alignment.BottomStart)
                )

                WeaponAmmoBar(
                    snapshot = snapshot,
                    onSelectWeapon = viewModel::selectWeapon,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                )

                CombatControlsCluster(
                    snapshot = snapshot,
                    onFiring = viewModel::setFiring,
                    onJump = viewModel::triggerJump,
                    onDash = viewModel::triggerDash,
                    onReload = viewModel::triggerReload,
                    onGrenade = viewModel::triggerGrenade,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }
}

@Composable
private fun HpAndScoreBlock(snapshot: HudSnapshot, barWidth: androidx.compose.ui.unit.Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val hpFrac = (snapshot.hp / snapshot.maxHp).coerceIn(0f, 1f)
        val hpColor = when {
            hpFrac > 0.5f -> EmeraldAccent
            hpFrac > 0.25f -> AmberSolar
            else -> CrimsonDanger
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(ForestGlass)
                .border(1.dp, hpColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hud_hp),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "${snapshot.hp.roundToInt()}/${snapshot.maxHp.roundToInt()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = hpColor
                    )
                }
                Box(
                    modifier = Modifier
                        .width(barWidth)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(hpFrac)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(hpColor)
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${stringResource(R.string.hud_score)} ${snapshot.score}",
                style = MaterialTheme.typography.labelMedium,
                color = AmberSolar,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForestGlass)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            if (snapshot.combo >= 2) {
                Text(
                    text = "x${snapshot.combo}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CrimsonDanger.copy(alpha = 0.85f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun WaveAndBossBlock(snapshot: HudSnapshot, bossBarWidth: androidx.compose.ui.unit.Dp) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(ForestGlass)
                .border(1.dp, ForestBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val waveText = if (snapshot.endlessMode) {
                "${stringResource(R.string.hud_wave)} ${snapshot.wave}"
            } else {
                "${stringResource(R.string.hud_wave)} ${snapshot.wave}/${snapshot.maxStoryWaves}"
            }
            Text(
                text = waveText,
                style = MaterialTheme.typography.labelLarge,
                color = EmeraldAccent
            )
            Text(
                text = "${stringResource(R.string.hud_enemies)}: ${snapshot.enemiesRemaining}",
                style = MaterialTheme.typography.labelLarge,
                color = if (snapshot.enemiesRemaining <= 2) AmberSolar else TextPrimary
            )
        }

        if (snapshot.bossActive) {
            val bossFrac = (snapshot.bossHp / snapshot.bossMaxHp).coerceIn(0f, 1f)
            val bossCol = when (snapshot.bossPhase) {
                3 -> CrimsonDanger
                2 -> AmberSolar
                else -> EmeraldAccent
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForestGlassStrong)
                    .border(1.5.dp, bossCol.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = bossCol,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${snapshot.bossName}  •  P${snapshot.bossPhase}",
                        style = MaterialTheme.typography.labelMedium,
                        color = bossCol
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(bossBarWidth)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bossFrac)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(bossCol, bossCol.copy(alpha = 0.72f))
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun TopRightActions(
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    onPause: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onToggleSound,
            modifier = Modifier
                .clip(CircleShape)
                .background(ForestGlass)
                .border(1.dp, ForestBorder, CircleShape)
                .testTag("btn_sound_toggle")
        ) {
            Icon(
                imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = stringResource(R.string.btn_sound),
                tint = if (soundEnabled) EmeraldAccent else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(
            onClick = onPause,
            modifier = Modifier
                .clip(CircleShape)
                .background(ForestGlass)
                .border(1.dp, ForestBorder, CircleShape)
                .testTag("btn_pause")
        ) {
            Icon(
                imageVector = Icons.Filled.Pause,
                contentDescription = stringResource(R.string.btn_pause),
                tint = TextPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun WeaponAmmoBar(
    snapshot: HudSnapshot,
    onSelectWeapon: (WeaponType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (snapshot.reloading) {
            Text(
                text = stringResource(R.string.hud_reloading),
                style = MaterialTheme.typography.labelMedium,
                color = AmberSolar
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(ForestGlassStrong)
                .border(1.dp, ForestBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WeaponChip(
                label = stringResource(R.string.ctrl_weapon_rifle),
                selected = snapshot.weapon == WeaponType.RIFLE,
                testTag = "btn_weapon_rifle",
                onClick = { onSelectWeapon(WeaponType.RIFLE) }
            )
            WeaponChip(
                label = stringResource(R.string.ctrl_weapon_shotgun),
                selected = snapshot.weapon == WeaponType.SHOTGUN,
                testTag = "btn_weapon_shotgun",
                onClick = { onSelectWeapon(WeaponType.SHOTGUN) }
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${snapshot.ammo}",
                style = MaterialTheme.typography.titleLarge,
                color = if (snapshot.ammo <= 4) CrimsonDanger else AmberSolar
            )
            Text(
                text = "/ ${snapshot.reserveAmmo}",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun WeaponChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) EmeraldAccent.copy(alpha = 0.25f) else Color.Transparent)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) EmeraldAccent else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) EmeraldAccent else TextSecondary
        )
    }
}

@Composable
private fun CrosshairReticle(
    spread: Float,
    targetLocked: Boolean,
    targetWeakspot: Boolean,
    hitMarkerAlpha: Float,
    hitMarkerCrit: Boolean,
    hitMarkerKill: Boolean,
    modifier: Modifier = Modifier
) {
    val color = when {
        targetWeakspot -> AmberSolar
        targetLocked -> CrimsonDanger
        else -> EmeraldAccent
    }
    Canvas(modifier = modifier.size(64.dp)) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val gap = (7f + spread * 12f).dp.toPx() * 0.45f
        val len = 8.dp.toPx()
        val stroke = 2.dp.toPx()

        drawLine(color, Offset(cx - gap - len, cy), Offset(cx - gap, cy), stroke, StrokeCap.Round)
        drawLine(color, Offset(cx + gap, cy), Offset(cx + gap + len, cy), stroke, StrokeCap.Round)
        drawLine(color, Offset(cx, cy - gap - len), Offset(cx, cy - gap), stroke, StrokeCap.Round)
        drawLine(color, Offset(cx, cy + gap), Offset(cx, cy + gap + len), stroke, StrokeCap.Round)
        drawCircle(color = color, radius = 2.dp.toPx(), center = Offset(cx, cy))

        if (hitMarkerAlpha > 0.02f) {
            val hColor = when {
                hitMarkerKill -> CrimsonDanger
                hitMarkerCrit -> AmberSolar
                else -> Color.White
            }.copy(alpha = hitMarkerAlpha)
            val d1 = 4.dp.toPx()
            val d2 = 11.dp.toPx()
            val hs = 2.3.dp.toPx()
            drawLine(hColor, Offset(cx - d2, cy - d2), Offset(cx - d1, cy - d1), hs, StrokeCap.Round)
            drawLine(hColor, Offset(cx + d1, cy - d1), Offset(cx + d2, cy - d2), hs, StrokeCap.Round)
            drawLine(hColor, Offset(cx - d2, cy + d2), Offset(cx - d1, cy + d1), hs, StrokeCap.Round)
            drawLine(hColor, Offset(cx + d1, cy + d1), Offset(cx + d2, cy + d2), hs, StrokeCap.Round)
        }
    }
}

@Composable
private fun MiniRadar(blips: List<RadarBlip>, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(ForestGlassStrong)
            .border(1.5.dp, EmeraldAccent.copy(alpha = 0.65f), CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = size.minDimension * 0.48f

            drawCircle(EmeraldAccent.copy(alpha = 0.16f), r * 0.55f, Offset(cx, cy), style = Stroke(1.dp.toPx()))
            val cone = Path().apply {
                moveTo(cx, cy)
                lineTo(cx - r * 0.52f, cy - r * 0.85f)
                lineTo(cx + r * 0.52f, cy - r * 0.85f)
                close()
            }
            drawPath(cone, color = EmeraldAccent.copy(alpha = 0.12f))

            for (b in blips) {
                val bx = cx + b.relX * r
                val by = cy + b.relY * r
                when (b.kind) {
                    1 -> drawCircle(CrimsonDanger, 5.dp.toPx(), Offset(bx, by))
                    0 -> drawCircle(CrimsonDanger.copy(alpha = 0.92f), 2.8.dp.toPx(), Offset(bx, by))
                    2 -> drawCircle(EmeraldAccent, 2.5.dp.toPx(), Offset(bx, by))
                    3 -> drawCircle(AmberSolar, 2.5.dp.toPx(), Offset(bx, by))
                }
            }

            val tri = Path().apply {
                moveTo(cx, cy - 4.5.dp.toPx())
                lineTo(cx - 3.5.dp.toPx(), cy + 3.5.dp.toPx())
                lineTo(cx + 3.5.dp.toPx(), cy + 3.5.dp.toPx())
                close()
            }
            drawPath(tri, Color.White)
        }
    }
}
