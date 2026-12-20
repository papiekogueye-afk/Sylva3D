package com.example.game

import androidx.compose.runtime.Immutable

enum class GamePhase {
    MENU,
    PLAYING,
    PAUSED,
    VICTORY,
    GAME_OVER
}

enum class WeaponType(
    val displayName: String,
    val maxAmmo: Int,
    val fireInterval: Float,
    val damage: Float,
    val pellets: Int,
    val spreadRad: Float,
    val reloadDuration: Float,
    val range: Float
) {
    RIFLE(
        displayName = "FUSIL",
        maxAmmo = 30,
        fireInterval = 0.115f,
        damage = 24f,
        pellets = 1,
        spreadRad = 0.012f,
        reloadDuration = 1.25f,
        range = 68f
    ),
    SHOTGUN(
        displayName = "POMPE",
        maxAmmo = 8,
        fireInterval = 0.62f,
        damage = 19f,
        pellets = 6,
        spreadRad = 0.075f,
        reloadDuration = 1.55f,
        range = 28f
    )
}

enum class EnemyType(
    val label: String,
    val maxHp: Float,
    val speed: Float,
    val radius: Float,
    val height: Float,
    val scoreValue: Int,
    val attackDamage: Float,
    val attackRange: Float,
    val attackCooldown: Float
) {
    SCOUT(
        label = "Éclaireur",
        maxHp = 75f,
        speed = 5.4f,
        radius = 0.62f,
        height = 1.75f,
        scoreValue = 120,
        attackDamage = 8f,
        attackRange = 22f,
        attackCooldown = 2.0f
    ),
    STALKER(
        label = "Rôdeur",
        maxHp = 135f,
        speed = 6.9f,
        radius = 0.72f,
        height = 1.95f,
        scoreValue = 220,
        attackDamage = 13f,
        attackRange = 3.1f,
        attackCooldown = 1.15f
    ),
    BRUTE(
        label = "Colosse",
        maxHp = 310f,
        speed = 3.4f,
        radius = 1.05f,
        height = 2.95f,
        scoreValue = 400,
        attackDamage = 20f,
        attackRange = 4.0f,
        attackCooldown = 1.65f
    ),
    BOSS(
        label = "GARDIEN SYLVESTRE",
        maxHp = 1600f,
        speed = 3.0f,
        radius = 1.85f,
        height = 5.5f,
        scoreValue = 2500,
        attackDamage = 22f,
        attackRange = 36f,
        attackCooldown = 2.1f
    )
}

enum class PickupType {
    HEALTH,
    AMMO
}

@Immutable
data class RadarBlip(
    val relX: Float, // normalized -1..1 relative to player facing up
    val relY: Float,
    val kind: Int // 0=enemy, 1=boss, 2=health, 3=ammo
)

@Immutable
data class ProjectedEnemyBar(
    val id: Int,
    val screenX: Float, // 0..1
    val screenY: Float, // 0..1
    val hpFraction: Float,
    val isBoss: Boolean,
    val distance: Float
)

@Immutable
data class DamageNumber(
    val id: Int,
    val screenX: Float,
    val screenY: Float,
    val value: Int,
    val isCrit: Boolean,
    val alpha: Float
)

@Immutable
data class HudSnapshot(
    val phase: GamePhase = GamePhase.MENU,
    val hp: Float = 100f,
    val maxHp: Float = 100f,
    val ammo: Int = 30,
    val maxAmmo: Int = 30,
    val reserveAmmo: Int = 180,
    val reloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val weapon: WeaponType = WeaponType.RIFLE,
    val grenades: Int = 3,
    val grenadeCooldown: Float = 0f,
    val dashCooldown: Float = 0f,
    val wave: Int = 1,
    val maxStoryWaves: Int = 3,
    val endlessMode: Boolean = false,
    val enemiesRemaining: Int = 0,
    val score: Int = 0,
    val bestScore: Int = 0,
    val kills: Int = 0,
    val combo: Int = 0,
    val bossActive: Boolean = false,
    val bossHp: Float = 0f,
    val bossMaxHp: Float = 1600f,
    val bossPhase: Int = 1,
    val bossName: String = "GARDIEN SYLVESTRE",
    val waveBannerText: String? = null,
    val waveBannerAlpha: Float = 0f,
    val hitMarkerAlpha: Float = 0f,
    val hitMarkerCrit: Boolean = false,
    val hitMarkerKill: Boolean = false,
    val damageFlashAlpha: Float = 0f,
    val pickupFlashColor: Int = 0, // 0=none, 1=green, 2=amber
    val pickupFlashAlpha: Float = 0f,
    val crosshairSpread: Float = 0f,
    val targetLocked: Boolean = false,
    val targetWeakspot: Boolean = false,
    val soundEnabled: Boolean = true,
    val movingForward: Boolean = false,
    val movingBackward: Boolean = false,
    val movingLeft: Boolean = false,
    val movingRight: Boolean = false,
    val radarBlips: List<RadarBlip> = emptyList(),
    val enemyBars: List<ProjectedEnemyBar> = emptyList(),
    val damageNumbers: List<DamageNumber> = emptyList()
)

// --- Internal mutable simulation entities ---

data class TreeProp(
    val x: Float,
    val z: Float,
    val trunkRadius: Float,
    val height: Float,
    val foliageRadius: Float,
    val shadeVariant: Int,
    val yaw: Float
)

data class RockProp(
    val x: Float,
    val z: Float,
    val radius: Float,
    val height: Float,
    val yaw: Float
)

data class PillarProp(
    val x: Float,
    val z: Float,
    val radius: Float,
    val height: Float
)

data class Firefly(
    var x: Float,
    var y: Float,
    var z: Float,
    val baseY: Float,
    val phase: Float,
    val speed: Float,
    val radius: Float
)

class EnemyEntity(
    val id: Int,
    val type: EnemyType,
    var x: Float,
    var z: Float,
    var yaw: Float,
    var hp: Float = type.maxHp,
    val maxHp: Float = type.maxHp,
    var attackTimer: Float = 0.8f,
    var hitFlash: Float = 0f,
    var animPhase: Float = 0f,
    var strafeDir: Float = 1f,
    var strafeSwitchTimer: Float = 2f,
    var deathTimer: Float = 0f,
    var alive: Boolean = true,
    var bossSpecialTimer: Float = 5.5f,
    var bossPhase: Int = 1,
    var bossSlamWindup: Float = 0f,
    var summonedPhase2: Boolean = false,
    var summonedPhase3: Boolean = false
)

class ProjectileEntity(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    val fromPlayer: Boolean,
    val isGrenade: Boolean,
    val damage: Float,
    var life: Float,
    val radius: Float
)

class TracerEntity(
    val x1: Float,
    val y1: Float,
    val z1: Float,
    val x2: Float,
    val y2: Float,
    val z2: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    var life: Float,
    val maxLife: Float
)

class ParticleEntity(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    var size: Float,
    var life: Float,
    val maxLife: Float,
    val gravity: Float
)

class ShockwaveEntity(
    val x: Float,
    val z: Float,
    var radius: Float,
    val maxRadius: Float,
    val expandSpeed: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    var hitPlayer: Boolean = false,
    val damage: Float = 20f
)

class PickupEntity(
    val id: Int,
    val type: PickupType,
    val x: Float,
    val z: Float,
    var life: Float = 24f,
    var phase: Float = 0f
)

class WorldDamageText(
    val id: Int,
    var x: Float,
    var y: Float,
    var z: Float,
    val value: Int,
    val isCrit: Boolean,
    var life: Float,
    val maxLife: Float
)
