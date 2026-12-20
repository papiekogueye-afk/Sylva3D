package com.example.game

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class GameViewModel : ViewModel() {
    val soundEngine = SoundEngine()
    val world = GameWorld(soundEngine)

    private val _hudState = MutableStateFlow(HudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    init {
        world.onSnapshot = { snap ->
            _hudState.value = snap
        }
        world.emitSnapshot()
    }

    fun startGame(endless: Boolean = false) = world.startNewGame(endless)
    fun continueEndless() = world.continueEndless()
    fun pauseGame() = world.pauseGame()
    fun resumeGame() = world.resumeGame()
    fun returnToMenu() = world.returnToMenu()
    fun toggleSound() = world.toggleSound()

    fun setMoveForward(held: Boolean) { world.moveForward = held }
    fun setMoveBackward(held: Boolean) { world.moveBackward = held }
    fun setMoveLeft(held: Boolean) { world.moveLeft = held }
    fun setMoveRight(held: Boolean) { world.moveRight = held }
    fun setTurnLeft(held: Boolean) { world.turnLeft = held }
    fun setTurnRight(held: Boolean) { world.turnRight = held }
    fun setFiring(held: Boolean) { world.firingHeld = held }

    fun triggerJump() = world.triggerJump()
    fun triggerDash() = world.triggerDash()
    fun triggerReload() = world.triggerReload()
    fun triggerGrenade() = world.triggerGrenade()
    fun selectWeapon(weapon: WeaponType) = world.selectWeapon(weapon)

    fun addLookDelta(dxPixels: Float, dyPixels: Float) {
        val sens = 0.0046f
        world.addLookDelta(dxPixels * sens, dyPixels * sens)
    }

    override fun onCleared() {
        super.onCleared()
        world.onSnapshot = null
        soundEngine.release()
    }
}
