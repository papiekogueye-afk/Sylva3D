package com.example.game

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure Kotlin 3D FPS forest simulation engine.
 * Safe to read/step from the GL thread while UI threads write atomic input flags.
 */
class GameWorld(private val soundEngine: SoundEngine) {

    val arenaRadius = 37f
    val clearingRadius = 11.5f
    val playerRadius = 0.65f
    val eyeHeight = 1.72f
    val maxStoryWaves = 3

    // --- Environment props (deterministic lush forest) ---
    val trees = mutableListOf<TreeProp>()
    val rocks = mutableListOf<RockProp>()
    val pillars = mutableListOf<PillarProp>()
    val fireflies = mutableListOf<Firefly>()

    // --- Dynamic entities ---
    val enemies = mutableListOf<EnemyEntity>()
    val projectiles = mutableListOf<ProjectileEntity>()
    val tracers = mutableListOf<TracerEntity>()
    val particles = mutableListOf<ParticleEntity>()
    val shockwaves = mutableListOf<ShockwaveEntity>()
    val pickups = mutableListOf<PickupEntity>()
    val damageTexts = mutableListOf<WorldDamageText>()

    private var nextEntityId = 1
    private val rng = Random(2026)

    // --- Player state ---
    @Volatile var phase: GamePhase = GamePhase.MENU
    var playerX = 0f
    var playerY = 0f
    var playerZ = 14f
    var playerVy = 0f
    var isGrounded = true
    var yaw = 0f // 0 looks toward -Z (center clearing!)
    var pitch = 0f
    var hp = 100f
    val maxHp = 100f

    var currentWeapon = WeaponType.RIFLE
    var ammoMap = mutableMapOf(
        WeaponType.RIFLE to WeaponType.RIFLE.maxAmmo,
        WeaponType.SHOTGUN to WeaponType.SHOTGUN.maxAmmo
    )
    var reserveMap = mutableMapOf(
        WeaponType.RIFLE to 180,
        WeaponType.SHOTGUN to 40
    )
    var fireCooldown = 0f
    var reloadTimer = 0f
    var isReloading = false
    var weaponRecoil = 0f
    var muzzleFlashTimer = 0f
    var weaponSwitchAnim = 0f
    var walkBobPhase = 0f
    var walkBobAmount = 0f

    var grenades = 3
    var grenadeCooldown = 0f
    var dashCooldown = 0f
    var dashTimer = 0f
    var dashDirX = 0f
    var dashDirZ = 0f

    // --- Wave / scoring ---
    var wave = 1
    var endlessMode = false
    var score = 0
    var bestScore = 0
    var kills = 0
    var combo = 0
    var comboTimer = 0f
    var waveClearDelay = 0f
    var waveBannerText: String? = null
    var waveBannerTimer = 0f
    var bossEnraged = false

    // --- Camera juice ---
    var screenShake = 0f
    var hitMarkerTimer = 0f
    var hitMarkerCrit = false
    var hitMarkerKill = false
    var damageFlashTimer = 0f
    var pickupFlashTimer = 0f
    var pickupFlashColor = 0
    var crosshairSpread = 0f
    var targetLocked = false
    var targetWeakspot = false
    var worldTime = 0f

    // --- Thread-safe input flags from Compose HUD / keyboard ---
    @Volatile var moveForward = false
    @Volatile var moveBackward = false
    @Volatile var moveLeft = false
    @Volatile var moveRight = false
    @Volatile var turnLeft = false
    @Volatile var turnRight = false
    @Volatile var firingHeld = false
    @Volatile private var pendingJump = false
    @Volatile private var pendingDash = false
    @Volatile private var pendingReload = false
    @Volatile private var pendingGrenade = false
    @Volatile private var pendingWeaponSwitch: WeaponType? = null
    @Volatile private var pendingYawDelta = 0f
    @Volatile private var pendingPitchDelta = 0f
    private val inputLock = Any()

    // Lock for renderer reading mutable lists safely
    val worldLock = Any()

    // Cached projected overlays written by GL renderer for HUD
    @Volatile var latestEnemyBars: List<ProjectedEnemyBar> = emptyList()
    @Volatile var latestDamageNumbers: List<DamageNumber> = emptyList()

    // Listener for UI updates
    private var snapshotAccum = 0f
    var onSnapshot: ((HudSnapshot) -> Unit)? = null

    init {
        generateForest()
    }

    fun addLookDelta(dYaw: Float, dPitch: Float) {
        synchronized(inputLock) {
            pendingYawDelta += dYaw
            pendingPitchDelta += dPitch
        }
    }

    fun triggerJump() { pendingJump = true }
    fun triggerDash() { pendingDash = true }
    fun triggerReload() { pendingReload = true }
    fun triggerGrenade() { pendingGrenade = true }
    fun selectWeapon(w: WeaponType) { pendingWeaponSwitch = w }

    fun clearInputs() {
        moveForward = false
        moveBackward = false
        moveLeft = false
        moveRight = false
        turnLeft = false
        turnRight = false
        firingHeld = false
    }

    private fun generateForest() {
        trees.clear()
        rocks.clear()
        pillars.clear()
        fireflies.clear()

        val mapRng = Random(4242)

        // Ancient stone monolith circle around the central boss clearing
        val pillarCount = 8
        val pillarRingR = 11.2f
        for (i in 0 until pillarCount) {
            val angle = (i.toFloat() / pillarCount) * (2f * PI.toFloat()) + 0.2f
            val px = cos(angle) * pillarRingR
            val pz = sin(angle) * pillarRingR
            // Leave clear sightline gap directly south toward player spawn
            if (pz > 8.5f && kotlin.math.abs(px) < 5f) continue
            pillars.add(
                PillarProp(
                    x = px,
                    z = pz,
                    radius = 0.78f,
                    height = if (i % 2 == 0) 4.4f else 3.2f
                )
            )
        }

        // Dense inner & mid-ground pine trees
        var attempts = 0
        while (trees.size < 68 && attempts < 1400) {
            attempts++
            val angle = mapRng.nextFloat() * (2f * PI.toFloat())
            val dist = clearingRadius + 2.5f + mapRng.nextFloat() * (arenaRadius - clearingRadius - 3.5f)
            val tx = cos(angle) * dist
            val tz = sin(angle) * dist
            // Keep clear path around initial player spawn (0, 14)
            if (hypot(tx - 0f, tz - 14f) < 4.5f) continue
            val minSpace = 3.9f
            var blocked = false
            for (t in trees) {
                if (hypot(tx - t.x, tz - t.z) < minSpace) {
                    blocked = true
                    break
                }
            }
            if (blocked) continue
            trees.add(
                TreeProp(
                    x = tx,
                    z = tz,
                    trunkRadius = 0.34f + mapRng.nextFloat() * 0.22f,
                    height = 8.2f + mapRng.nextFloat() * 6.8f,
                    foliageRadius = 2.0f + mapRng.nextFloat() * 1.15f,
                    shadeVariant = mapRng.nextInt(3),
                    yaw = mapRng.nextFloat() * 360f
                )
            )
        }

        // Outer scenic treeline ring (visual depth outside arena wall)
        for (i in 0 until 44) {
            val angle = (i.toFloat() / 44f) * (2f * PI.toFloat()) + (mapRng.nextFloat() - 0.5f) * 0.08f
            val dist = arenaRadius + 2.2f + mapRng.nextFloat() * 6.5f
            trees.add(
                TreeProp(
                    x = cos(angle) * dist,
                    z = sin(angle) * dist,
                    trunkRadius = 0.52f,
                    height = 13f + mapRng.nextFloat() * 8f,
                    foliageRadius = 3.1f + mapRng.nextFloat() * 1.3f,
                    shadeVariant = i % 3,
                    yaw = mapRng.nextFloat() * 360f
                )
            )
        }

        // Mossy forest boulders scattered as tactical cover
        var rockAttempts = 0
        while (rocks.size < 22 && rockAttempts < 400) {
            rockAttempts++
            val angle = mapRng.nextFloat() * (2f * PI.toFloat())
            val dist = 8.5f + mapRng.nextFloat() * (arenaRadius - 12f)
            val rx = cos(angle) * dist
            val rz = sin(angle) * dist
            if (hypot(rx - 0f, rz - 14f) < 4.5f) continue
            if (pillars.any { hypot(rx - it.x, rz - it.z) < 2.8f }) continue
            if (trees.any { hypot(rx - it.x, rz - it.z) < 2.6f }) continue
            if (rocks.any { hypot(rx - it.x, rz - it.z) < 3.2f }) continue
            rocks.add(
                RockProp(
                    x = rx,
                    z = rz,
                    radius = 0.9f + mapRng.nextFloat() * 0.75f,
                    height = 0.75f + mapRng.nextFloat() * 0.8f,
                    yaw = mapRng.nextFloat() * 360f
                )
            )
        }

        // Floating golden-green fireflies / pollen motes
        for (i in 0 until 45) {
            val angle = mapRng.nextFloat() * (2f * PI.toFloat())
            val dist = mapRng.nextFloat() * (arenaRadius - 3f)
            val y = 1.0f + mapRng.nextFloat() * 5.2f
            fireflies.add(
                Firefly(
                    x = cos(angle) * dist,
                    y = y,
                    z = sin(angle) * dist,
                    baseY = y,
                    phase = mapRng.nextFloat() * (2f * PI.toFloat()),
                    speed = 0.5f + mapRng.nextFloat() * 0.9f,
                    radius = 0.6f + mapRng.nextFloat() * 1.4f
                )
            )
        }
    }

    fun startNewGame(endless: Boolean = false) {
        synchronized(worldLock) {
            clearInputs()
            enemies.clear()
            projectiles.clear()
            tracers.clear()
            particles.clear()
            shockwaves.clear()
            pickups.clear()
            damageTexts.clear()
            latestEnemyBars = emptyList()
            latestDamageNumbers = emptyList()

            playerX = 0f
            playerY = 0f
            playerZ = 15.5f
            playerVy = 0f
            isGrounded = true
            yaw = 0f
            pitch = -0.02f
            hp = maxHp
            currentWeapon = WeaponType.RIFLE
            ammoMap[WeaponType.RIFLE] = WeaponType.RIFLE.maxAmmo
            ammoMap[WeaponType.SHOTGUN] = WeaponType.SHOTGUN.maxAmmo
            reserveMap[WeaponType.RIFLE] = 180
            reserveMap[WeaponType.SHOTGUN] = 40
            grenades = 3
            grenadeCooldown = 0f
            dashCooldown = 0f
            dashTimer = 0f
            isReloading = false
            reloadTimer = 0f
            fireCooldown = 0f
            weaponRecoil = 0f
            muzzleFlashTimer = 0f

            score = 0
            kills = 0
            combo = 0
            comboTimer = 0f
            wave = 1
            endlessMode = endless
            bossEnraged = false
            waveClearDelay = 0f
            hitMarkerTimer = 0f
            damageFlashTimer = 0f
            pickupFlashTimer = 0f
            screenShake = 0f

            phase = GamePhase.PLAYING
            spawnWave(1)
        }
        emitSnapshot()
    }

    fun continueEndless() {
        synchronized(worldLock) {
            endlessMode = true
            hp = (hp + 45f).coerceAtMost(maxHp)
            grenades = (grenades + 2).coerceAtMost(5)
            reserveMap[WeaponType.RIFLE] = (reserveMap[WeaponType.RIFLE] ?: 0) + 90
            reserveMap[WeaponType.SHOTGUN] = (reserveMap[WeaponType.SHOTGUN] ?: 0) + 20
            wave++
            bossEnraged = false
            phase = GamePhase.PLAYING
            spawnWave(wave)
        }
        emitSnapshot()
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
            clearInputs()
            emitSnapshot()
        }
    }

    fun resumeGame() {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
            emitSnapshot()
        }
    }

    fun returnToMenu() {
        synchronized(worldLock) {
            clearInputs()
            phase = GamePhase.MENU
            bossEnraged = false
            latestEnemyBars = emptyList()
            latestDamageNumbers = emptyList()
        }
        emitSnapshot()
    }

    fun toggleSound() {
        soundEngine.enabled = !soundEngine.enabled
        emitSnapshot()
    }

    private fun spawnWave(w: Int) {
        waveClearDelay = 0f
        when (w) {
            1 -> {
                showBanner("VAGUE 1 — LISIÈRE")
                soundEngine.playWaveHorn()
                repeat(5) { spawnEnemyInRing(EnemyType.SCOUT, 13f, 22f) }
                // Starter pickup near clearing
                spawnPickupAt(PickupType.AMMO, 3.8f, 9f)
            }
            2 -> {
                showBanner("VAGUE 2 — CŒUR SOMBRE")
                soundEngine.playWaveHorn()
                repeat(4) { spawnEnemyInRing(EnemyType.SCOUT, 14f, 24f) }
                repeat(3) { spawnEnemyInRing(EnemyType.STALKER, 16f, 25f) }
                spawnEnemyInRing(EnemyType.BRUTE, 14f, 20f)
                spawnPickupAt(PickupType.HEALTH, -4f, 5f)
                spawnPickupAt(PickupType.AMMO, 4f, -5f)
            }
            3 -> {
                showBanner("BOSS : GARDIEN SYLVESTRE")
                soundEngine.playBossRoar()
                spawnBoss(0f, -4f)
                repeat(2) { spawnEnemyInRing(EnemyType.SCOUT, 15f, 23f) }
                spawnPickupAt(PickupType.HEALTH, -6.5f, 6.5f)
                spawnPickupAt(PickupType.AMMO, 6.5f, 6.5f)
            }
            else -> {
                showBanner("VAGUE $w — ASSAUT INFINI")
                val hasBoss = (w % 3 == 0)
                if (hasBoss) {
                    soundEngine.playBossRoar()
                    spawnBoss(0f, -4f, hpMult = 1f + (w - 3) * 0.22f)
                } else {
                    soundEngine.playWaveHorn()
                }
                repeat(3 + w / 2) { spawnEnemyInRing(EnemyType.SCOUT, 14f, 25f) }
                repeat(2 + w / 3) { spawnEnemyInRing(EnemyType.STALKER, 15f, 25f) }
                repeat(1 + (w - 2) / 3) { spawnEnemyInRing(EnemyType.BRUTE, 15f, 23f) }
                spawnPickupAt(PickupType.HEALTH, 0f, 0f)
                spawnPickupAt(PickupType.AMMO, 6f, -6f)
            }
        }
    }

    private fun spawnEnemyInRing(type: EnemyType, minDist: Float, maxDist: Float) {
        var sx = 0f
        var sz = -10f
        for (i in 0 until 25) {
            val angle = rng.nextFloat() * (2f * PI.toFloat())
            val d = minDist + rng.nextFloat() * (maxDist - minDist)
            val cx = cos(angle) * d
            val cz = sin(angle) * d
            if (hypot(cx - playerX, cz - playerZ) < 10f) continue
            if (hypot(cx, cz) > arenaRadius - 2f) continue
            if (trees.any { hypot(cx - it.x, cz - it.z) < it.trunkRadius + type.radius + 0.5f }) continue
            sx = cx
            sz = cz
            break
        }
        val toPlayerYaw = atan2(playerX - sx, playerZ - sz)
        val e = EnemyEntity(
            id = nextEntityId++,
            type = type,
            x = sx,
            z = sz,
            yaw = toPlayerYaw,
            animPhase = rng.nextFloat() * 6.28f,
            strafeDir = if (rng.nextBoolean()) 1f else -1f
        )
        enemies.add(e)
        spawnBurst(sx, 1.0f, sz, 0.35f, 0.95f, 0.55f, 8, 3.2f)
    }

    private fun spawnBoss(x: Float, z: Float, hpMult: Float = 1f) {
        val bossHp = EnemyType.BOSS.maxHp * hpMult
        val boss = EnemyEntity(
            id = nextEntityId++,
            type = EnemyType.BOSS,
            x = x,
            z = z,
            yaw = atan2(playerX - x, playerZ - z),
            hp = bossHp,
            maxHp = bossHp,
            attackTimer = 1.6f,
            bossSpecialTimer = 4.6f
        )
        enemies.add(boss)
        shockwaves.add(ShockwaveEntity(x, z, 0.8f, 12f, 11f, 0.3f, 0.95f, 0.55f, hitPlayer = true, damage = 0f))
        spawnBurst(x, 2.2f, z, 0.35f, 1.0f, 0.6f, 24, 6.5f)
        screenShake = 0.45f
    }

    private fun showBanner(text: String) {
        waveBannerText = text
        waveBannerTimer = 2.6f
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        synchronized(worldLock) {
            worldTime += dt

            // Animate floating fireflies even on menu screen for scenic background
            for (f in fireflies) {
                f.y = f.baseY + sin(worldTime * f.speed + f.phase) * 0.65f
                f.x += cos(worldTime * 0.4f + f.phase) * dt * 0.35f
                f.z += sin(worldTime * 0.35f + f.phase) * dt * 0.35f
            }

            if (phase != GamePhase.PLAYING) {
                // Slow scenic camera orbit in menu
                if (phase == GamePhase.MENU) {
                    val angle = worldTime * 0.14f
                    playerX = sin(angle) * 16.5f
                    playerZ = cos(angle) * 16.5f
                    playerY = 0.8f
                    yaw = angle
                    pitch = -0.02f
                }
                return
            }

            updatePlayer(dt)
            updateAimTarget()
            updateWeapons(dt)
            updateEnemies(dt)
            updateProjectiles(dt)
            updateShockwaves(dt)
            updatePickups(dt)
            updateEffects(dt)
            updateWaveFlow(dt)
        }

        snapshotAccum += dt
        if (snapshotAccum >= 0.04f) {
            snapshotAccum = 0f
            emitSnapshot()
        }
    }

    private fun updatePlayer(dt: Float) {
        // Consume queued look deltas
        val dyaw: Float
        val dpitch: Float
        synchronized(inputLock) {
            dyaw = pendingYawDelta
            dpitch = pendingPitchDelta
            pendingYawDelta = 0f
            pendingPitchDelta = 0f
        }
        yaw -= dyaw
        pitch = (pitch - dpitch).coerceIn(-0.62f, 0.62f)

        // Button turning support
        val turnSpeed = 2.05f
        if (turnLeft) yaw += turnSpeed * dt
        if (turnRight) yaw -= turnSpeed * dt

        // Handle weapon switch
        val switchReq = pendingWeaponSwitch
        if (switchReq != null) {
            pendingWeaponSwitch = null
            if (switchReq != currentWeapon) {
                currentWeapon = switchReq
                isReloading = false
                reloadTimer = 0f
                weaponSwitchAnim = 1f
                soundEngine.playReload()
            }
        }

        // Compute movement vector from yaw (yaw=0 looks toward -Z)
        val fwdX = -sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)

        var wishX = 0f
        var wishZ = 0f
        if (moveForward) { wishX += fwdX; wishZ += fwdZ }
        if (moveBackward) { wishX -= fwdX; wishZ -= fwdZ }
        if (moveRight) { wishX += rightX; wishZ += rightZ }
        if (moveLeft) { wishX -= rightX; wishZ -= rightZ }

        val wishLen = hypot(wishX, wishZ)
        if (wishLen > 0.01f) {
            wishX /= wishLen
            wishZ /= wishLen
        }

        // Dash ability
        if (dashCooldown > 0f) dashCooldown = max(0f, dashCooldown - dt)
        if (pendingDash) {
            pendingDash = false
            if (dashCooldown <= 0f) {
                dashCooldown = 2.1f
                dashTimer = 0.22f
                if (wishLen > 0.01f) {
                    dashDirX = wishX
                    dashDirZ = wishZ
                } else {
                    dashDirX = fwdX
                    dashDirZ = fwdZ
                }
                soundEngine.playDash()
                screenShake = max(screenShake, 0.08f)
            }
        }

        val moveSpeed = 9.0f
        val vx: Float
        val vz: Float
        if (dashTimer > 0f) {
            dashTimer = max(0f, dashTimer - dt)
            vx = dashDirX * 23f
            vz = dashDirZ * 23f
        } else {
            vx = wishX * moveSpeed
            vz = wishZ * moveSpeed
        }

        playerX += vx * dt
        playerZ += vz * dt

        // Resolve arena & obstacle collisions
        resolveCircleCollisions(playerX, playerZ, playerRadius).let { (nx, nz) ->
            playerX = nx
            playerZ = nz
        }

        // Jump & gravity
        if (pendingJump) {
            pendingJump = false
            if (isGrounded) {
                playerVy = 8.4f
                isGrounded = false
                soundEngine.playJump()
            }
        }
        playerVy -= 21.5f * dt
        playerY += playerVy * dt
        if (playerY <= 0f) {
            playerY = 0f
            playerVy = 0f
            isGrounded = true
        }

        // Smooth weapon walk-bobbing
        val moving = wishLen > 0.01f && isGrounded && dashTimer <= 0f
        walkBobAmount = if (moving) {
            walkBobPhase += dt * 10.5f
            (walkBobAmount + dt * 6f).coerceAtMost(1f)
        } else {
            (walkBobAmount - dt * 5f).coerceAtLeast(0f)
        }
    }

    private fun resolveCircleCollisions(x: Float, z: Float, radius: Float): Pair<Float, Float> {
        var nx = x
        var nz = z

        // Keep inside forest valley ring
        val distFromCenter = hypot(nx, nz)
        val maxR = arenaRadius - radius - 0.5f
        if (distFromCenter > maxR && distFromCenter > 0.001f) {
            nx = (nx / distFromCenter) * maxR
            nz = (nz / distFromCenter) * maxR
        }

        // Pine trunks
        for (t in trees) {
            val minD = t.trunkRadius + radius
            val dx = nx - t.x
            val dz = nz - t.z
            val d2 = dx * dx + dz * dz
            if (d2 < minD * minD && d2 > 1e-6f) {
                val d = sqrt(d2)
                val push = minD - d
                nx += (dx / d) * push
                nz += (dz / d) * push
            }
        }

        // Boulders
        for (r in rocks) {
            val minD = r.radius * 0.92f + radius
            val dx = nx - r.x
            val dz = nz - r.z
            val d2 = dx * dx + dz * dz
            if (d2 < minD * minD && d2 > 1e-6f) {
                val d = sqrt(d2)
                val push = minD - d
                nx += (dx / d) * push
                nz += (dz / d) * push
            }
        }

        // Stone monolith pillars
        for (p in pillars) {
            val minD = p.radius + radius
            val dx = nx - p.x
            val dz = nz - p.z
            val d2 = dx * dx + dz * dz
            if (d2 < minD * minD && d2 > 1e-6f) {
                val d = sqrt(d2)
                val push = minD - d
                nx += (dx / d) * push
                nz += (dz / d) * push
            }
        }

        return nx to nz
    }

    private fun forwardVector(yAngle: Float = yaw, pAngle: Float = pitch): Triple<Float, Float, Float> {
        val cp = cos(pAngle)
        return Triple(
            -sin(yAngle) * cp,
            sin(pAngle),
            -cos(yAngle) * cp
        )
    }

    private fun updateAimTarget() {
        val (dx, dy, dz) = forwardVector()
        val ox = playerX
        val oy = playerY + eyeHeight
        val oz = playerZ
        var locked = false
        var weak = false
        var bestT = 65f

        for (e in enemies) {
            if (!e.alive) continue
            val t = rayHitsEnemy(ox, oy, oz, dx, dy, dz, e, bestT)
            if (t >= 0f) {
                bestT = t
                locked = true
                val hy = oy + dy * t
                weak = hy >= e.type.height * 0.65f || (e.type == EnemyType.BOSS && hy in 2.6f..4.2f)
            }
        }
        targetLocked = locked
        targetWeakspot = weak
    }

    private fun updateWeapons(dt: Float) {
        if (fireCooldown > 0f) fireCooldown = max(0f, fireCooldown - dt)
        if (grenadeCooldown > 0f) grenadeCooldown = max(0f, grenadeCooldown - dt)
        if (weaponRecoil > 0f) weaponRecoil = max(0f, weaponRecoil - dt * 5.8f)
        if (muzzleFlashTimer > 0f) muzzleFlashTimer = max(0f, muzzleFlashTimer - dt)
        if (weaponSwitchAnim > 0f) weaponSwitchAnim = max(0f, weaponSwitchAnim - dt * 4.5f)
        crosshairSpread = (crosshairSpread - dt * 3.5f).coerceAtLeast(0f)

        if (pendingReload) {
            pendingReload = false
            startReloadIfNeeded()
        }

        if (isReloading) {
            reloadTimer += dt
            if (reloadTimer >= currentWeapon.reloadDuration) {
                finishReload()
            }
        }

        if (pendingGrenade) {
            pendingGrenade = false
            throwGrenade()
        }

        if (firingHeld && !isReloading && fireCooldown <= 0f) {
            val ammo = ammoMap[currentWeapon] ?: 0
            if (ammo > 0) {
                fireCurrentWeapon()
            } else {
                startReloadIfNeeded()
            }
        }
    }

    private fun startReloadIfNeeded() {
        if (isReloading) return
        val cur = ammoMap[currentWeapon] ?: 0
        val res = reserveMap[currentWeapon] ?: 0
        if (cur < currentWeapon.maxAmmo && res > 0) {
            isReloading = true
            reloadTimer = 0f
            soundEngine.playReload()
        }
    }

    private fun finishReload() {
        isReloading = false
        reloadTimer = 0f
        val cur = ammoMap[currentWeapon] ?: 0
        val res = reserveMap[currentWeapon] ?: 0
        val needed = currentWeapon.maxAmmo - cur
        val load = min(needed, res)
        ammoMap[currentWeapon] = cur + load
        reserveMap[currentWeapon] = res - load
    }

    private fun fireCurrentWeapon() {
        val w = currentWeapon
        val cur = (ammoMap[w] ?: 0) - 1
        ammoMap[w] = cur.coerceAtLeast(0)
        fireCooldown = w.fireInterval
        weaponRecoil = if (w == WeaponType.SHOTGUN) 1.0f else 0.55f
        muzzleFlashTimer = 0.065f
        crosshairSpread = (crosshairSpread + if (w == WeaponType.SHOTGUN) 0.85f else 0.25f).coerceAtMost(1f)
        screenShake = max(screenShake, if (w == WeaponType.SHOTGUN) 0.22f else 0.07f)

        if (w == WeaponType.SHOTGUN) soundEngine.playShotgun() else soundEngine.playRifle()

        // Slight recoil upward kick
        pitch = (pitch + if (w == WeaponType.SHOTGUN) 0.028f else 0.009f).coerceIn(-0.62f, 0.62f)

        val ox = playerX
        val oy = playerY + eyeHeight
        val oz = playerZ
        val (baseDx, baseDy, baseDz) = forwardVector()
        val rightX = cos(yaw)
        val rightZ = -sin(yaw)

        // Visual tracer muzzle origin (slightly right & below eyes)
        val mx = ox + baseDx * 0.9f + rightX * 0.24f
        val my = oy + baseDy * 0.9f - 0.16f
        val mz = oz + baseDz * 0.9f + rightZ * 0.24f

        for (p in 0 until w.pellets) {
            val sx = (rng.nextFloat() - 0.5f) * 2f * w.spreadRad
            val sy = (rng.nextFloat() - 0.5f) * 2f * w.spreadRad
            val (dx, dy, dz) = forwardVector(yaw + sx, pitch + sy)
            val hitResult = raycastShot(ox, oy, oz, dx, dy, dz, w.range)

            val endX = ox + dx * hitResult.distance
            val endY = oy + dy * hitResult.distance
            val endZ = oz + dz * hitResult.distance

            tracers.add(
                TracerEntity(
                    mx, my, mz, endX, endY, endZ,
                    r = if (w == WeaponType.SHOTGUN) 1.0f else 0.45f,
                    g = if (w == WeaponType.SHOTGUN) 0.78f else 1.0f,
                    b = if (w == WeaponType.SHOTGUN) 0.30f else 0.68f,
                    life = 0.085f,
                    maxLife = 0.085f
                )
            )

            val enemy = hitResult.enemy
            if (enemy != null) {
                val isCrit = hitResult.isWeakspot
                val dmg = w.damage * (if (isCrit) 2.0f else 1.0f)
                damageEnemy(enemy, dmg, isCrit, endX, endY, endZ)
            } else if (hitResult.hitWorld) {
                spawnBurst(endX, endY, endZ, 0.85f, 0.72f, 0.42f, 4, 3.0f)
            }
        }

        // Auto reload when mag hits zero
        if (cur == 0 && (reserveMap[w] ?: 0) > 0) {
            startReloadIfNeeded()
        }
    }

    private fun throwGrenade() {
        if (grenades <= 0 || grenadeCooldown > 0f) return
        grenades--
        grenadeCooldown = 2.6f
        val (dx, dy, dz) = forwardVector()
        val ox = playerX + dx * 0.8f
        val oy = playerY + eyeHeight - 0.1f
        val oz = playerZ + dz * 0.8f
        projectiles.add(
            ProjectileEntity(
                x = ox, y = oy, z = oz,
                vx = dx * 18.5f,
                vy = dy * 18.5f + 5.8f,
                vz = dz * 18.5f,
                fromPlayer = true,
                isGrenade = true,
                damage = 220f,
                life = 1.65f,
                radius = 0.25f
            )
        )
        soundEngine.playDash()
    }

    private data class ShotHit(
        val distance: Float,
        val enemy: EnemyEntity?,
        val isWeakspot: Boolean,
        val hitWorld: Boolean
    )

    private fun raycastShot(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): ShotHit {
        var bestT = maxDist
        var hitEnemy: EnemyEntity? = null
        var weakspot = false
        var hitWorld = false

        // Ground intersection
        if (dy < -0.001f) {
            val tg = -oy / dy
            if (tg > 0.2f && tg < bestT) {
                bestT = tg
                hitWorld = true
            }
        }

        // Tree trunks
        for (tree in trees) {
            val t = rayHitsCylinder(ox, oy, oz, dx, dy, dz, tree.x, tree.z, tree.trunkRadius * 1.05f, tree.height, bestT)
            if (t >= 0f && t < bestT) {
                bestT = t
                hitWorld = true
            }
        }

        // Pillars
        for (p in pillars) {
            val t = rayHitsCylinder(ox, oy, oz, dx, dy, dz, p.x, p.z, p.radius, p.height, bestT)
            if (t >= 0f && t < bestT) {
                bestT = t
                hitWorld = true
            }
        }

        // Rocks
        for (r in rocks) {
            val t = rayHitsCylinder(ox, oy, oz, dx, dy, dz, r.x, r.z, r.radius, r.height, bestT)
            if (t >= 0f && t < bestT) {
                bestT = t
                hitWorld = true
            }
        }

        // Enemies (with forgiving mobile FPS hit radius)
        for (e in enemies) {
            if (!e.alive) continue
            val t = rayHitsEnemy(ox, oy, oz, dx, dy, dz, e, bestT)
            if (t >= 0f && t < bestT) {
                bestT = t
                hitEnemy = e
                hitWorld = false
                val hy = oy + dy * t
                weakspot = when (e.type) {
                    EnemyType.BOSS -> hy in 2.5f..4.5f
                    else -> hy >= e.type.height * 0.68f
                }
            }
        }

        return ShotHit(bestT, hitEnemy, weakspot, hitWorld)
    }

    private fun rayHitsEnemy(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, e: EnemyEntity, maxDist: Float): Float {
        return rayHitsCylinder(ox, oy, oz, dx, dy, dz, e.x, e.z, e.type.radius * 1.22f, e.type.height * 1.05f, maxDist)
    }

    private fun rayHitsCylinder(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        cx: Float, cz: Float,
        radius: Float, height: Float,
        maxDist: Float
    ): Float {
        val fx = ox - cx
        val fz = oz - cz
        val a = dx * dx + dz * dz
        if (a < 1e-6f) return -1f
        val b = 2f * (fx * dx + fz * dz)
        val c = fx * fx + fz * fz - radius * radius
        val disc = b * b - 4f * a * c
        if (disc < 0f) return -1f
        val sqrtDisc = sqrt(disc)
        val t0 = (-b - sqrtDisc) / (2f * a)
        val t1 = (-b + sqrtDisc) / (2f * a)
        val t = if (t0 > 0.1f) t0 else if (t1 > 0.1f) t1 else return -1f
        if (t > maxDist) return -1f
        val hy = oy + dy * t
        return if (hy in -0.2f..height) t else -1f
    }

    private fun damageEnemy(enemy: EnemyEntity, dmg: Float, isCrit: Boolean, hx: Float, hy: Float, hz: Float) {
        if (!enemy.alive) return
        enemy.hp -= dmg
        enemy.hitFlash = 1f
        hitMarkerTimer = 0.18f
        hitMarkerCrit = isCrit

        damageTexts.add(
            WorldDamageText(
                id = nextEntityId++,
                x = hx + (rng.nextFloat() - 0.5f) * 0.4f,
                y = hy + 0.3f,
                z = hz + (rng.nextFloat() - 0.5f) * 0.4f,
                value = dmg.toInt(),
                isCrit = isCrit,
                life = 0.72f,
                maxLife = 0.72f
            )
        )

        if (isCrit) {
            spawnBurst(hx, hy, hz, 1.0f, 0.85f, 0.25f, 10, 5.2f)
        } else {
            spawnBurst(hx, hy, hz, 1.0f, 0.38f, 0.22f, 6, 3.8f)
        }

        if (enemy.hp <= 0f) {
            enemy.hp = 0f
            enemy.alive = false
            enemy.deathTimer = 0.45f
            hitMarkerKill = true
            kills++
            combo++
            comboTimer = 4.2f
            val bonus = enemy.type.scoreValue + (combo - 1) * 25
            score += bonus
            if (score > bestScore) bestScore = score
            soundEngine.playHit(true)

            if (enemy.type == EnemyType.BOSS) {
                soundEngine.playExplosion()
                screenShake = 0.75f
                spawnBurst(enemy.x, 2.5f, enemy.z, 1.0f, 0.55f, 0.15f, 36, 9.5f)
                spawnBurst(enemy.x, 3.0f, enemy.z, 0.35f, 1.0f, 0.55f, 24, 7.5f)
                shockwaves.add(ShockwaveEntity(enemy.x, enemy.z, 1f, 22f, 18f, 1f, 0.6f, 0.2f, hitPlayer = true, damage = 0f))
            } else {
                spawnBurst(enemy.x, enemy.type.height * 0.55f, enemy.z, 1.0f, 0.45f, 0.18f, 16, 5.8f)
                // Generous loot drops
                val roll = rng.nextFloat()
                if (roll < 0.26f) {
                    spawnPickupAt(PickupType.HEALTH, enemy.x, enemy.z)
                } else if (roll < 0.55f) {
                    spawnPickupAt(PickupType.AMMO, enemy.x, enemy.z)
                }
            }
        } else {
            hitMarkerKill = false
            soundEngine.playHit(isCrit)
        }
    }

    private fun spawnPickupAt(type: PickupType, x: Float, z: Float) {
        pickups.add(PickupEntity(nextEntityId++, type, x, z, life = 28f, phase = rng.nextFloat() * 6.28f))
    }

    private fun updateEnemies(dt: Float) {
        var anyBossAlive = false
        var activeBossEnraged = false

        val it = enemies.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.hitFlash > 0f) e.hitFlash = max(0f, e.hitFlash - dt * 6.5f)
            if (!e.alive) {
                e.deathTimer -= dt
                if (e.deathTimer <= 0f) it.remove()
                continue
            }

            e.animPhase += dt * (if (e.type == EnemyType.BOSS) 3.2f else 6.8f)
            val dx = playerX - e.x
            val dz = playerZ - e.z
            val dist = hypot(dx, dz).coerceAtLeast(0.001f)
            val dirX = dx / dist
            val dirZ = dz / dist
            e.yaw = atan2(dx, dz)

            // Strafe switching
            e.strafeSwitchTimer -= dt
            if (e.strafeSwitchTimer <= 0f) {
                e.strafeSwitchTimer = 1.6f + rng.nextFloat() * 2.0f
                e.strafeDir = -e.strafeDir
            }

            if (e.type == EnemyType.BOSS) {
                anyBossAlive = true
                updateBossAI(e, dt, dx, dz, dist, dirX, dirZ)
                if (e.bossPhase == 3) activeBossEnraged = true
            } else {
                updateRegularEnemyAI(e, dt, dist, dirX, dirZ)
            }

            // Soft separation between enemies
            for (other in enemies) {
                if (other === e || !other.alive) continue
                val sx = e.x - other.x
                val sz = e.z - other.z
                val sd = hypot(sx, sz)
                val minD = e.type.radius + other.type.radius + 0.35f
                if (sd < minD && sd > 0.001f) {
                    val push = (minD - sd) * 3.5f * dt
                    e.x += (sx / sd) * push
                    e.z += (sz / sd) * push
                }
            }

            resolveCircleCollisions(e.x, e.z, e.type.radius).let { (nx, nz) ->
                e.x = nx
                e.z = nz
            }
        }
        bossEnraged = anyBossAlive && activeBossEnraged
    }

    private fun updateRegularEnemyAI(e: EnemyEntity, dt: Float, dist: Float, dirX: Float, dirZ: Float) {
        val desiredDist = when (e.type) {
            EnemyType.SCOUT -> 11.5f
            EnemyType.STALKER -> 2.1f
            EnemyType.BRUTE -> 2.8f
            EnemyType.BOSS -> 10f
        }
        var moveX = 0f
        var moveZ = 0f
        if (dist > desiredDist + 1.0f) {
            moveX += dirX
            moveZ += dirZ
        } else if (e.type == EnemyType.SCOUT && dist < desiredDist - 3.5f) {
            moveX -= dirX * 0.7f
            moveZ -= dirZ * 0.7f
        }

        // Flank/strafe
        val strafeWeight = when (e.type) {
            EnemyType.SCOUT -> 0.85f
            EnemyType.STALKER -> 0.55f
            else -> 0.25f
        }
        moveX += -dirZ * e.strafeDir * strafeWeight
        moveZ += dirX * e.strafeDir * strafeWeight

        val mLen = hypot(moveX, moveZ)
        if (mLen > 0.01f) {
            e.x += (moveX / mLen) * e.type.speed * dt
            e.z += (moveZ / mLen) * e.type.speed * dt
        }

        e.attackTimer -= dt
        if (e.attackTimer <= 0f && dist <= e.type.attackRange) {
            e.attackTimer = e.type.attackCooldown + rng.nextFloat() * 0.4f
            if (e.type == EnemyType.SCOUT) {
                spawnEnemyProjectile(e.x, 1.3f, e.z, playerX, playerY + eyeHeight - 0.2f, playerZ, 13.5f, e.type.attackDamage, 0.28f)
            } else {
                // Melee strike
                hurtPlayer(e.type.attackDamage)
            }
        }
    }

    private fun updateBossAI(e: EnemyEntity, dt: Float, dx: Float, dz: Float, dist: Float, dirX: Float, dirZ: Float) {
        val ratio = e.hp / e.maxHp
        val newPhase = when {
            ratio <= 0.35f -> 3
            ratio <= 0.70f -> 2
            else -> 1
        }
        if (newPhase != e.bossPhase) {
            e.bossPhase = newPhase
            soundEngine.playBossRoar()
            screenShake = 0.55f
            showBanner(if (newPhase == 2) "GARDIEN : PHASE 2 !" else "GARDIEN ENRAGÉ !")
            if (newPhase == 2 && !e.summonedPhase2) {
                e.summonedPhase2 = true
                spawnEnemyInRing(EnemyType.SCOUT, 12f, 18f)
                spawnEnemyInRing(EnemyType.SCOUT, 12f, 18f)
            }
            if (newPhase == 3 && !e.summonedPhase3) {
                e.summonedPhase3 = true
                spawnEnemyInRing(EnemyType.STALKER, 12f, 18f)
                spawnEnemyInRing(EnemyType.SCOUT, 12f, 18f)
                spawnPickupAt(PickupType.HEALTH, playerX * -0.5f, playerZ * -0.5f)
            }
        }

        val speedMult = when (e.bossPhase) {
            3 -> 1.48f
            2 -> 1.2f
            else -> 1.0f
        }

        // Boss stalks toward player while circling clearing
        if (e.bossSlamWindup > 0f) {
            e.bossSlamWindup -= dt
            if (e.bossSlamWindup <= 0f) {
                // Ground shockwave! Player can jump over it!
                soundEngine.playExplosion()
                screenShake = 0.5f
                shockwaves.add(
                    ShockwaveEntity(
                        e.x, e.z, 1.4f, 22f,
                        expandSpeed = if (e.bossPhase == 3) 14f else 11f,
                        r = if (e.bossPhase == 3) 1.0f else 0.3f,
                        g = if (e.bossPhase == 3) 0.25f else 0.95f,
                        b = if (e.bossPhase == 3) 0.15f else 0.55f,
                        damage = 22f
                    )
                )
            }
        } else {
            var moveX = if (dist > 8.5f) dirX else 0f
            var moveZ = if (dist > 8.5f) dirZ else 0f
            moveX += -dirZ * e.strafeDir * 0.45f
            moveZ += dirX * e.strafeDir * 0.45f
            val ml = hypot(moveX, moveZ)
            if (ml > 0.01f) {
                e.x += (moveX / ml) * e.type.speed * speedMult * dt
                e.z += (moveZ / ml) * e.type.speed * speedMult * dt
            }
        }

        // Primary plasma orb volley
        e.attackTimer -= dt
        if (e.attackTimer <= 0f) {
            e.attackTimer = when (e.bossPhase) {
                3 -> 1.45f
                2 -> 1.85f
                else -> 2.3f
            }
            val volley = if (e.bossPhase == 3) 3 else if (e.bossPhase == 2) 2 else 1
            for (v in 0 until volley) {
                val spread = (v - (volley - 1) * 0.5f) * 2.2f
                val perpX = -dirZ * spread
                val perpZ = dirX * spread
                spawnEnemyProjectile(
                    e.x, 3.2f, e.z,
                    playerX + perpX, playerY + eyeHeight - 0.2f, playerZ + perpZ,
                    speed = if (e.bossPhase == 3) 16.5f else 14f,
                    damage = if (e.bossPhase == 3) 16f else 13f,
                    radius = 0.48f
                )
            }
        }

        // Special shockwave slam
        e.bossSpecialTimer -= dt
        if (e.bossSpecialTimer <= 0f) {
            e.bossSpecialTimer = if (e.bossPhase == 3) 5.2f else 6.8f
            e.bossSlamWindup = 0.75f
            spawnBurst(e.x, 1.0f, e.z, 1.0f, 0.75f, 0.2f, 14, 4.5f)
        }

        // Close contact crush
        if (dist < e.type.radius + playerRadius + 0.9f && e.bossSlamWindup <= 0f) {
            hurtPlayer(16f * dt * 2.2f)
        }
    }

    private fun spawnEnemyProjectile(
        ox: Float, oy: Float, oz: Float,
        tx: Float, ty: Float, tz: Float,
        speed: Float, damage: Float, radius: Float
    ) {
        val dx = tx - ox
        val dy = ty - oy
        val dz = tz - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        projectiles.add(
            ProjectileEntity(
                ox, oy, oz,
                (dx / len) * speed,
                (dy / len) * speed,
                (dz / len) * speed,
                fromPlayer = false,
                isGrenade = false,
                damage = damage,
                life = 3.8f,
                radius = radius
            )
        )
        soundEngine.playEnemyShot()
    }

    private fun hurtPlayer(amount: Float) {
        if (phase != GamePhase.PLAYING || dashTimer > 0f) return
        hp = max(0f, hp - amount)
        damageFlashTimer = 0.36f
        screenShake = max(screenShake, 0.28f)
        soundEngine.playHurt()
        if (hp <= 0f) {
            phase = GamePhase.GAME_OVER
            if (score > bestScore) bestScore = score
            clearInputs()
            emitSnapshot()
        }
    }

    private fun updateProjectiles(dt: Float) {
        val it = projectiles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.isGrenade) {
                p.vy -= 18f * dt
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.z += p.vz * dt
                if (p.y <= 0.22f) {
                    p.y = 0.22f
                    p.vy = kotlin.math.abs(p.vy) * 0.36f
                    p.vx *= 0.65f
                    p.vz *= 0.65f
                }
                if (p.life <= 0f || enemies.any { it.alive && hypot(p.x - it.x, p.z - it.z) < it.type.radius + 0.8f && p.y < it.type.height }) {
                    explodeGrenade(p.x, p.y, p.z, p.damage)
                    it.remove()
                }
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.z += p.vz * dt
                // Hit ground or arena border
                if (p.life <= 0f || p.y <= 0.1f || hypot(p.x, p.z) > arenaRadius) {
                    spawnBurst(p.x, max(0.2f, p.y), p.z, 1.0f, 0.45f, 0.15f, 5, 3.0f)
                    it.remove()
                    continue
                }
                // Check tree/pillar cover!
                if (pillars.any { hypot(p.x - it.x, p.z - it.z) < it.radius + p.radius && p.y < it.height } ||
                    trees.any { hypot(p.x - it.x, p.z - it.z) < it.trunkRadius + p.radius && p.y < it.height }
                ) {
                    spawnBurst(p.x, p.y, p.z, 1.0f, 0.5f, 0.2f, 5, 2.8f)
                    it.remove()
                    continue
                }
                // Hit player
                val dToPlayer = hypot(p.x - playerX, p.z - playerZ)
                if (dToPlayer < playerRadius + p.radius && p.y in (playerY - 0.1f)..(playerY + eyeHeight + 0.5f)) {
                    hurtPlayer(p.damage)
                    it.remove()
                }
            }
        }
    }

    private fun explodeGrenade(x: Float, y: Float, z: Float, damage: Float) {
        soundEngine.playExplosion()
        screenShake = max(screenShake, 0.55f)
        spawnBurst(x, y + 0.5f, z, 1.0f, 0.58f, 0.12f, 28, 8.8f)
        spawnBurst(x, y + 0.8f, z, 1.0f, 0.92f, 0.45f, 14, 6.2f)
        shockwaves.add(ShockwaveEntity(x, z, 0.6f, 8.5f, 20f, 1.0f, 0.65f, 0.18f, hitPlayer = true, damage = 0f))
        val blastRadius = 7.8f
        for (e in enemies) {
            if (!e.alive) continue
            val d = hypot(e.x - x, e.z - z)
            if (d <= blastRadius + e.type.radius) {
                val falloff = (1f - d / (blastRadius + e.type.radius)).coerceIn(0.35f, 1f)
                damageEnemy(e, damage * falloff, falloff > 0.72f, e.x, e.type.height * 0.5f, e.z)
            }
        }
    }

    private fun updateShockwaves(dt: Float) {
        val it = shockwaves.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.radius += s.expandSpeed * dt
            if (!s.hitPlayer && s.damage > 0f) {
                val dp = hypot(playerX - s.x, playerZ - s.z)
                if (kotlin.math.abs(dp - s.radius) < 1.05f && playerY < 0.78f) {
                    s.hitPlayer = true
                    hurtPlayer(s.damage)
                }
            }
            if (s.radius >= s.maxRadius) it.remove()
        }
    }

    private fun updatePickups(dt: Float) {
        val it = pickups.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            p.phase += dt * 3.1f
            if (p.life <= 0f) {
                it.remove()
                continue
            }
            if (hypot(playerX - p.x, playerZ - p.z) < 2.15f) {
                when (p.type) {
                    PickupType.HEALTH -> {
                        hp = (hp + 34f).coerceAtMost(maxHp)
                        pickupFlashColor = 1
                        spawnBurst(p.x, 0.8f, p.z, 0.3f, 1f, 0.55f, 10, 4f)
                    }
                    PickupType.AMMO -> {
                        reserveMap[WeaponType.RIFLE] = (reserveMap[WeaponType.RIFLE] ?: 0) + 60
                        reserveMap[WeaponType.SHOTGUN] = (reserveMap[WeaponType.SHOTGUN] ?: 0) + 12
                        grenades = (grenades + 1).coerceAtMost(5)
                        pickupFlashColor = 2
                        spawnBurst(p.x, 0.8f, p.z, 1f, 0.82f, 0.25f, 10, 4f)
                    }
                }
                pickupFlashTimer = 0.28f
                soundEngine.playPickup()
                it.remove()
            }
        }
    }

    private fun updateEffects(dt: Float) {
        if (screenShake > 0f) screenShake = max(0f, screenShake - dt * 2.2f)
        if (hitMarkerTimer > 0f) hitMarkerTimer = max(0f, hitMarkerTimer - dt)
        if (damageFlashTimer > 0f) damageFlashTimer = max(0f, damageFlashTimer - dt)
        if (pickupFlashTimer > 0f) pickupFlashTimer = max(0f, pickupFlashTimer - dt)
        if (waveBannerTimer > 0f) waveBannerTimer = max(0f, waveBannerTimer - dt)
        if (comboTimer > 0f) {
            comboTimer -= dt
            if (comboTimer <= 0f) combo = 0
        }

        val tIt = tracers.iterator()
        while (tIt.hasNext()) {
            val t = tIt.next()
            t.life -= dt
            if (t.life <= 0f) tIt.remove()
        }

        val pIt = particles.iterator()
        while (pIt.hasNext()) {
            val p = pIt.next()
            p.life -= dt
            if (p.life <= 0f) {
                pIt.remove()
                continue
            }
            p.vy -= p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            if (p.y < 0.05f) {
                p.y = 0.05f
                p.vy *= -0.35f
            }
        }

        val dIt = damageTexts.iterator()
        while (dIt.hasNext()) {
            val d = dIt.next()
            d.life -= dt
            d.y += dt * 1.6f
            if (d.life <= 0f) dIt.remove()
        }
    }

    private fun updateWaveFlow(dt: Float) {
        val aliveCount = enemies.count { it.alive }
        if (aliveCount == 0) {
            waveClearDelay += dt
            if (waveClearDelay >= 1.55f) {
                if (!endlessMode && wave >= maxStoryWaves) {
                    phase = GamePhase.VICTORY
                    if (score > bestScore) bestScore = score
                    soundEngine.playVictory()
                    clearInputs()
                    emitSnapshot()
                } else {
                    wave++
                    // Small wave heal + ammo bonus
                    hp = (hp + 20f).coerceAtMost(maxHp)
                    reserveMap[WeaponType.RIFLE] = (reserveMap[WeaponType.RIFLE] ?: 0) + 45
                    reserveMap[WeaponType.SHOTGUN] = (reserveMap[WeaponType.SHOTGUN] ?: 0) + 10
                    spawnWave(wave)
                }
            }
        }
    }

    private fun spawnBurst(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, count: Int, speed: Float) {
        if (particles.size > 150) return
        for (i in 0 until count) {
            val a = rng.nextFloat() * 6.283f
            val elev = (rng.nextFloat() - 0.15f) * speed
            val sp = (0.35f + rng.nextFloat() * 0.75f) * speed
            particles.add(
                ParticleEntity(
                    x, y, z,
                    cos(a) * sp,
                    elev + 1.8f,
                    sin(a) * sp,
                    r, g, b,
                    size = 0.08f + rng.nextFloat() * 0.14f,
                    life = 0.35f + rng.nextFloat() * 0.38f,
                    maxLife = 0.72f,
                    gravity = 9.5f
                )
            )
        }
    }

    fun emitSnapshot() {
        val listener = onSnapshot ?: return
        val blips = mutableListOf<RadarBlip>()
        var boss: EnemyEntity? = null
        var aliveCount = 0
        val radarRange = 30f
        val cy = cos(yaw)
        val sy = sin(yaw)

        synchronized(worldLock) {
            for (e in enemies) {
                if (!e.alive) continue
                aliveCount++
                if (e.type == EnemyType.BOSS) boss = e
                val dx = e.x - playerX
                val dz = e.z - playerZ
                // Rotate into player-facing radar frame (forward is -Y up on radar)
                val rx = (dx * cy - dz * sy) / radarRange
                val ry = (dx * sy + dz * cy) / radarRange
                val dist = hypot(rx, ry)
                val clamp = if (dist > 0.92f) 0.92f / dist else 1f
                blips.add(RadarBlip(rx * clamp, ry * clamp, if (e.type == EnemyType.BOSS) 1 else 0))
            }
            for (p in pickups) {
                val dx = p.x - playerX
                val dz = p.z - playerZ
                val rx = (dx * cy - dz * sy) / radarRange
                val ry = (dx * sy + dz * cy) / radarRange
                val dist = hypot(rx, ry)
                val clamp = if (dist > 0.92f) 0.92f / dist else 1f
                blips.add(RadarBlip(rx * clamp, ry * clamp, if (p.type == PickupType.HEALTH) 2 else 3))
            }
        }

        val bannerAlpha = when {
            waveBannerTimer <= 0f -> 0f
            waveBannerTimer < 0.5f -> waveBannerTimer / 0.5f
            waveBannerTimer > 2.2f -> (2.6f - waveBannerTimer) / 0.4f
            else -> 1f
        }.coerceIn(0f, 1f)

        val w = currentWeapon
        val snap = HudSnapshot(
            phase = phase,
            hp = hp,
            maxHp = maxHp,
            ammo = ammoMap[w] ?: 0,
            maxAmmo = w.maxAmmo,
            reserveAmmo = reserveMap[w] ?: 0,
            reloading = isReloading,
            reloadProgress = if (isReloading) (reloadTimer / w.reloadDuration).coerceIn(0f, 1f) else 0f,
            weapon = w,
            grenades = grenades,
            grenadeCooldown = (grenadeCooldown / 2.6f).coerceIn(0f, 1f),
            dashCooldown = (dashCooldown / 2.1f).coerceIn(0f, 1f),
            wave = wave,
            maxStoryWaves = maxStoryWaves,
            endlessMode = endlessMode,
            enemiesRemaining = aliveCount,
            score = score,
            bestScore = bestScore,
            kills = kills,
            combo = combo,
            bossActive = boss != null,
            bossHp = boss?.hp ?: 0f,
            bossMaxHp = boss?.maxHp ?: EnemyType.BOSS.maxHp,
            bossPhase = boss?.bossPhase ?: 1,
            bossName = EnemyType.BOSS.label,
            waveBannerText = waveBannerText,
            waveBannerAlpha = bannerAlpha,
            hitMarkerAlpha = (hitMarkerTimer / 0.18f).coerceIn(0f, 1f),
            hitMarkerCrit = hitMarkerCrit,
            hitMarkerKill = hitMarkerKill,
            damageFlashAlpha = (damageFlashTimer / 0.36f).coerceIn(0f, 1f),
            pickupFlashColor = pickupFlashColor,
            pickupFlashAlpha = (pickupFlashTimer / 0.28f).coerceIn(0f, 1f),
            crosshairSpread = crosshairSpread,
            targetLocked = targetLocked,
            targetWeakspot = targetWeakspot,
            soundEnabled = soundEngine.enabled,
            movingForward = moveForward,
            movingBackward = moveBackward,
            movingLeft = moveLeft,
            movingRight = moveRight,
            radarBlips = blips,
            enemyBars = latestEnemyBars,
            damageNumbers = latestDamageNumbers
        )
        listener(snap)
    }
}
