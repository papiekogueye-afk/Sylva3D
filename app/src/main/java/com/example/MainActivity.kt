package com.example

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.EndGameOverlay
import com.example.game.ForestGlView
import com.example.game.GameHudOverlay
import com.example.game.GamePhase
import com.example.game.GameViewModel
import com.example.game.MainMenuOverlay
import com.example.game.PauseOverlay
import com.example.game.WeaponType
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val gameViewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        // Immersive sticky fullscreen for uninterrupted edge-to-edge FPS gameplay
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            MyApplicationTheme {
                val snapshot by gameViewModel.hudState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current

                val glView = remember { ForestGlView(context, gameViewModel.world) }

                DisposableEffect(lifecycleOwner, glView) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> glView.onResume()
                            Lifecycle.Event.ON_PAUSE -> {
                                glView.onPause()
                                gameViewModel.pauseGame()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // Proper BackHandler for secondary game screens
                BackHandler(enabled = snapshot.phase == GamePhase.PLAYING) {
                    gameViewModel.pauseGame()
                }
                BackHandler(enabled = snapshot.phase == GamePhase.PAUSED) {
                    gameViewModel.resumeGame()
                }
                BackHandler(enabled = snapshot.phase == GamePhase.VICTORY || snapshot.phase == GamePhase.GAME_OVER) {
                    gameViewModel.returnToMenu()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Live hardware-accelerated 3D forest world underneath everything
                    AndroidView(
                        factory = { glView },
                        modifier = Modifier.fillMaxSize()
                    )

                    when (snapshot.phase) {
                        GamePhase.MENU -> MainMenuOverlay(
                            bestScore = snapshot.bestScore,
                            soundEnabled = snapshot.soundEnabled,
                            onPlay = { gameViewModel.startGame(endless = false) },
                            onToggleSound = gameViewModel::toggleSound
                        )
                        GamePhase.PLAYING -> GameHudOverlay(
                            snapshot = snapshot,
                            viewModel = gameViewModel
                        )
                        GamePhase.PAUSED -> PauseOverlay(
                            snapshot = snapshot,
                            onResume = gameViewModel::resumeGame,
                            onRestart = { gameViewModel.startGame(endless = snapshot.endlessMode) },
                            onMenu = gameViewModel::returnToMenu
                        )
                        GamePhase.VICTORY -> EndGameOverlay(
                            snapshot = snapshot,
                            victory = true,
                            onRestart = { gameViewModel.startGame(endless = false) },
                            onContinueEndless = gameViewModel::continueEndless,
                            onMenu = gameViewModel::returnToMenu
                        )
                        GamePhase.GAME_OVER -> EndGameOverlay(
                            snapshot = snapshot,
                            victory = false,
                            onRestart = { gameViewModel.startGame(endless = snapshot.endlessMode) },
                            onContinueEndless = gameViewModel::continueEndless,
                            onMenu = gameViewModel::returnToMenu
                        )
                    }
                }
            }
        }
    }

    // Bonus hardware keyboard support (WASD / ZQSD / Arrows / Space / R / F / G / 1 / 2)
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (gameViewModel.world.phase == GamePhase.PLAYING) {
            when (keyCode) {
                KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_DPAD_UP -> {
                    gameViewModel.setMoveForward(true); return true
                }
                KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    gameViewModel.setMoveBackward(true); return true
                }
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_Q -> {
                    gameViewModel.setMoveLeft(true); return true
                }
                KeyEvent.KEYCODE_D -> {
                    gameViewModel.setMoveRight(true); return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    gameViewModel.setTurnLeft(true); return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    gameViewModel.setTurnRight(true); return true
                }
                KeyEvent.KEYCODE_SPACE -> {
                    gameViewModel.triggerJump(); return true
                }
                KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                    gameViewModel.triggerDash(); return true
                }
                KeyEvent.KEYCODE_R -> {
                    gameViewModel.triggerReload(); return true
                }
                KeyEvent.KEYCODE_G -> {
                    gameViewModel.triggerGrenade(); return true
                }
                KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_ENTER -> {
                    gameViewModel.setFiring(true); return true
                }
                KeyEvent.KEYCODE_1 -> {
                    gameViewModel.selectWeapon(WeaponType.RIFLE); return true
                }
                KeyEvent.KEYCODE_2 -> {
                    gameViewModel.selectWeapon(WeaponType.SHOTGUN); return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_DPAD_UP -> {
                gameViewModel.setMoveForward(false); return true
            }
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> {
                gameViewModel.setMoveBackward(false); return true
            }
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_Q -> {
                gameViewModel.setMoveLeft(false); return true
            }
            KeyEvent.KEYCODE_D -> {
                gameViewModel.setMoveRight(false); return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                gameViewModel.setTurnLeft(false); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                gameViewModel.setTurnRight(false); return true
            }
            KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_ENTER -> {
                gameViewModel.setFiring(false); return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }
}
