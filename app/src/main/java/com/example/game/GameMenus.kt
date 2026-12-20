package com.example.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberSolar
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ForestBorder
import com.example.ui.theme.ForestGlass
import com.example.ui.theme.ForestGlassStrong
import com.example.ui.theme.ForestVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MainMenuOverlay(
    bestScore: Int,
    soundEnabled: Boolean,
    onPlay: () -> Unit,
    onToggleSound: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isPortrait = maxWidth < maxHeight

        // Full-bleed generated hero key art behind menu!
        Image(
            painter = painterResource(id = R.drawable.img_forest_hero_1797772281602),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Adaptive gradient scrim (bottom-up in portrait, left-to-right in landscape)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isPortrait) {
                        Brush.verticalGradient(
                            colors = listOf(
                                ForestVoid.copy(alpha = 0.25f),
                                ForestVoid.copy(alpha = 0.55f),
                                ForestVoid.copy(alpha = 0.94f)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                ForestVoid.copy(alpha = 0.90f),
                                ForestVoid.copy(alpha = 0.56f),
                                ForestVoid.copy(alpha = 0.14f)
                            )
                        )
                    }
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 22.dp)
        ) {
            IconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(ForestGlass)
                    .border(1.dp, ForestBorder, CircleShape)
                    .testTag("menu_sound_toggle")
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.btn_sound),
                    tint = if (soundEnabled) EmeraldAccent else TextSecondary
                )
            }

            if (isPortrait) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "FPS 3D • FORÊT & BOSS",
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberSolar
                    )
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.displayLarge,
                        fontSize = 54.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.menu_subtitle),
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldAccent
                    )
                    if (bestScore > 0) {
                        BestScoreBadge(bestScore)
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = Color(0xFF031F11)
                        ),
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .height(60.dp)
                            .testTag("btn_play")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_play),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ForestGlassStrong)
                            .border(1.dp, ForestBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlHintItem(Icons.Filled.Gamepad, stringResource(R.string.controls_hint_move))
                            ControlHintItem(Icons.Filled.TouchApp, stringResource(R.string.controls_hint_aim))
                        }
                        ControlHintItem(Icons.Filled.GpsFixed, stringResource(R.string.controls_hint_fire))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .widthIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "FPS 3D • FORÊT & BOSS",
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberSolar
                    )
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.displayLarge,
                        fontSize = 52.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.menu_subtitle),
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldAccent
                    )
                    if (bestScore > 0) {
                        BestScoreBadge(bestScore)
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = Color(0xFF031F11)
                        ),
                        modifier = Modifier
                            .height(56.dp)
                            .width(210.dp)
                            .testTag("btn_play")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_play),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForestGlassStrong)
                        .border(1.dp, ForestBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ControlHintItem(Icons.Filled.Gamepad, stringResource(R.string.controls_hint_move))
                    ControlHintItem(Icons.Filled.TouchApp, stringResource(R.string.controls_hint_aim))
                    ControlHintItem(Icons.Filled.GpsFixed, stringResource(R.string.controls_hint_fire))
                }
            }
        }
    }
}

@Composable
private fun BestScoreBadge(bestScore: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ForestGlass)
            .border(1.dp, AmberSolar.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.EmojiEvents,
            contentDescription = null,
            tint = AmberSolar,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "${stringResource(R.string.stat_best)} : $bestScore",
            style = MaterialTheme.typography.labelLarge,
            color = AmberSolar
        )
    }
}

@Composable
private fun ControlHintItem(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = EmeraldAccent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary
        )
    }
}

@Composable
fun PauseOverlay(
    snapshot: HudSnapshot,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ForestVoid.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 300.dp, max = 380.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(ForestGlassStrong)
                .border(1.5.dp, ForestBorder, RoundedCornerShape(20.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.pause_title),
                style = MaterialTheme.typography.headlineLarge,
                color = EmeraldAccent
            )
            StatsSummaryRow(snapshot)
            Button(
                onClick = onResume,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color(0xFF042213)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_resume")
            ) {
                Text(stringResource(R.string.btn_resume), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onRestart,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_pause_restart")
            ) {
                Text(stringResource(R.string.btn_restart), style = MaterialTheme.typography.labelLarge, color = AmberSolar)
            }
            OutlinedButton(
                onClick = onMenu,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_pause_menu")
            ) {
                Text(stringResource(R.string.btn_menu), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            }
        }
    }
}

@Composable
fun EndGameOverlay(
    snapshot: HudSnapshot,
    victory: Boolean,
    onRestart: () -> Unit,
    onContinueEndless: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (victory) EmeraldAccent else CrimsonDanger
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ForestVoid.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 320.dp, max = 420.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(ForestGlassStrong)
                .border(2.dp, accent, RoundedCornerShape(22.dp))
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(if (victory) R.string.victory_title else R.string.gameover_title),
                style = MaterialTheme.typography.headlineLarge,
                color = accent
            )
            Text(
                text = stringResource(if (victory) R.string.victory_subtitle else R.string.gameover_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary
            )
            Spacer(Modifier.height(2.dp))
            StatsSummaryRow(snapshot)
            Spacer(Modifier.height(4.dp))
            if (victory) {
                Button(
                    onClick = onContinueEndless,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberSolar, contentColor = Color(0xFF2B1C00)),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_endless")
                ) {
                    Text(stringResource(R.string.btn_endless), style = MaterialTheme.typography.labelLarge)
                }
            }
            Button(
                onClick = onRestart,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = Color(0xFF042213)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_restart")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.btn_restart), style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onMenu,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_menu")
            ) {
                Text(stringResource(R.string.btn_menu), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun StatsSummaryRow(snapshot: HudSnapshot) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        StatBox(stringResource(R.string.stat_score), "${snapshot.score}", AmberSolar)
        StatBox(stringResource(R.string.stat_kills), "${snapshot.kills}", EmeraldAccent)
        StatBox(stringResource(R.string.stat_wave), "${snapshot.wave}", TextPrimary)
        StatBox(stringResource(R.string.stat_best), "${snapshot.bestScore}", AmberSolar)
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
}
