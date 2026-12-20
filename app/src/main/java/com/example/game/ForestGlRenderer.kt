package com.example.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hardware-accelerated OpenGL ES 2.0 3D renderer for Sylva 3D.
 * Renders sunlit misty pine forest, stone ruin clearing, articulated enemies,
 * the massive 3-phase Forest Guardian Boss, particles, shockwaves, and FPS weapon viewmodels.
 */
class ForestGlRenderer(private val world: GameWorld) : GLSurfaceView.Renderer {

    private var worldProg = 0
    private var skyProg = 0

    // World shader handles
    private var uMvp = 0
    private var uModel = 0
    private var uSunDir = 0
    private var uSunColor = 0
    private var uSkyAmbient = 0
    private var uGroundAmbient = 0
    private var uFogColor = 0
    private var uFogDensity = 0
    private var uCameraPos = 0
    private var uHitFlash = 0
    private var uEmissive = 0
    private var uTint = 0
    private var uAlpha = 0
    private var aPos = 0
    private var aNormal = 0
    private var aColor = 0

    // Sky shader handles
    private var uSkyMvp = 0
    private var aSkyPos = 0
    private var aSkyColor = 0

    // Cached static meshes
    private lateinit var skyDomeMesh: FloatBuffer
    private var skyDomeVerts = 0
    private lateinit var staticForestMesh: GlMesh
    private lateinit var rifleMesh: GlMesh
    private lateinit var shotgunMesh: GlMesh
    private lateinit var unitBoxMesh: GlMesh
    private lateinit var unitSphereMesh: GlMesh
    private lateinit var unitConeMesh: GlMesh
    private lateinit var shockRingMesh: GlMesh
    private lateinit var healthPickupMesh: GlMesh
    private lateinit var ammoPickupMesh: GlMesh
    private lateinit var muzzleStarMesh: GlMesh

    // Dynamic tracer line buffer
    private val lineData = FloatArray(6)
    private val lineBuf: FloatBuffer = ByteBuffer.allocateDirect(6 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val lineNormalData = FloatArray(6) { 0f }
    private val lineColorData = FloatArray(6) { 1f }

    // Matrices (pre-allocated to avoid GC churn per frame)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val tempVec = FloatArray(4)
    private val projectedVec = FloatArray(4)

    private var screenWidth = 1280
    private var screenHeight = 720
    private var lastFrameNs = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glClearColor(0.24f, 0.44f, 0.40f, 1f)

        worldProg = GlShaders.linkProgram(GlShaders.WORLD_VERTEX_SHADER, GlShaders.WORLD_FRAGMENT_SHADER)
        skyProg = GlShaders.linkProgram(GlShaders.SKY_VERTEX_SHADER, GlShaders.SKY_FRAGMENT_SHADER)

        uMvp = GLES20.glGetUniformLocation(worldProg, "uMVPMatrix")
        uModel = GLES20.glGetUniformLocation(worldProg, "uModelMatrix")
        uSunDir = GLES20.glGetUniformLocation(worldProg, "uSunDir")
        uSunColor = GLES20.glGetUniformLocation(worldProg, "uSunColor")
        uSkyAmbient = GLES20.glGetUniformLocation(worldProg, "uSkyAmbient")
        uGroundAmbient = GLES20.glGetUniformLocation(worldProg, "uGroundAmbient")
        uFogColor = GLES20.glGetUniformLocation(worldProg, "uFogColor")
        uFogDensity = GLES20.glGetUniformLocation(worldProg, "uFogDensity")
        uCameraPos = GLES20.glGetUniformLocation(worldProg, "uCameraPos")
        uHitFlash = GLES20.glGetUniformLocation(worldProg, "uHitFlash")
        uEmissive = GLES20.glGetUniformLocation(worldProg, "uEmissive")
        uTint = GLES20.glGetUniformLocation(worldProg, "uTint")
        uAlpha = GLES20.glGetUniformLocation(worldProg, "uAlpha")
        aPos = GLES20.glGetAttribLocation(worldProg, "aPosition")
        aNormal = GLES20.glGetAttribLocation(worldProg, "aNormal")
        aColor = GLES20.glGetAttribLocation(worldProg, "aColor")

        uSkyMvp = GLES20.glGetUniformLocation(skyProg, "uMVPMatrix")
        aSkyPos = GLES20.glGetAttribLocation(skyProg, "aPosition")
        aSkyColor = GLES20.glGetAttribLocation(skyProg, "aColor")

        buildSkyDome()
        staticForestMesh = buildStaticForest()
        rifleMesh = buildRifleMesh()
        shotgunMesh = buildShotgunMesh()
        unitBoxMesh = MeshBuilder().apply { addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f) }.build()
        unitSphereMesh = MeshBuilder().apply { addOctaSphere(0f, 0f, 0f, 1f, 6, 8, 1f, 1f, 1f) }.build()
        unitConeMesh = MeshBuilder().apply { addCone(0f, 0f, 0f, 1f, 1f, 6, 1f, 1f, 1f) }.build()
        shockRingMesh = MeshBuilder().apply { addRing(0f, 0.14f, 0f, 0.80f, 1.0f, 28, 1f, 1f, 1f) }.build()
        healthPickupMesh = buildHealthPickup()
        ammoPickupMesh = buildAmmoPickup()
        muzzleStarMesh = buildMuzzleStar()

        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        screenWidth = width.coerceAtLeast(1)
        screenHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, screenWidth, screenHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now

        world.step(dt)

        val aspect = screenWidth.toFloat() / screenHeight.toFloat()
        val baseFov = if (aspect < 1f) 78f else 66f
        val fov = if (world.dashTimer > 0f) baseFov + 10f else baseFov
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.1f, 140f)

        // Subtle camera shake and walk bob
        val shakeX = if (world.screenShake > 0f) (sin(world.worldTime * 68f) * world.screenShake * 0.18f) else 0f
        val shakeY = if (world.screenShake > 0f) (cos(world.worldTime * 57f) * world.screenShake * 0.14f) else 0f
        val bobY = sin(world.walkBobPhase) * 0.045f * world.walkBobAmount

        val camX = world.playerX + shakeX
        val camY = world.playerY + world.eyeHeight + bobY + shakeY
        val camZ = world.playerZ

        val cp = cos(world.pitch)
        val lookX = camX - sin(world.yaw) * cp * 10f
        val lookY = camY + sin(world.pitch) * 10f
        val lookZ = camZ - cos(world.yaw) * cp * 10f

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Atmospheric mist shifts slightly crimson-amber if Boss is enraged!
        val rage = if (world.bossEnraged) 1f else 0f
        val fogR = 0.25f + rage * 0.16f
        val fogG = 0.44f - rage * 0.14f
        val fogB = 0.40f - rage * 0.16f
        GLES20.glClearColor(fogR, fogG, fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Sky dome (rotation-only view so horizon stays infinitely far)
        drawSkyDome()

        // 2. Configure World Lit Shader
        GLES20.glUseProgram(worldProg)
        GLES20.glUniform3f(uSunDir, 0.45f, 0.58f, -0.68f)
        GLES20.glUniform3f(uSunColor, 1.0f, 0.88f, 0.65f)
        GLES20.glUniform3f(uSkyAmbient, 0.34f + rage * 0.08f, 0.50f - rage * 0.08f, 0.48f - rage * 0.10f)
        GLES20.glUniform3f(uGroundAmbient, 0.20f, 0.28f, 0.18f)
        GLES20.glUniform3f(uFogColor, fogR, fogG, fogB)
        GLES20.glUniform1f(uFogDensity, if (world.bossEnraged) 0.025f else 0.020f)
        GLES20.glUniform3f(uCameraPos, camX, camY, camZ)
        GLES20.glUniform1f(uHitFlash, 0f)
        GLES20.glUniform1f(uEmissive, 0f)
        GLES20.glUniform3f(uTint, 1f, 1f, 1f)
        GLES20.glUniform1f(uAlpha, 1f)

        // 3. Static sunlit forest (ground, pine trees, ruins, boulders, mountains)
        Matrix.setIdentityM(modelMatrix, 0)
        drawMesh(staticForestMesh)

        // 4. Dynamic Entities (locked briefly for thread-safe read)
        val newEnemyBars = mutableListOf<ProjectedEnemyBar>()
        val newDamageNums = mutableListOf<DamageNumber>()

        synchronized(world.worldLock) {
            // Fireflies
            GLES20.glUniform1f(uEmissive, 1f)
            for (f in world.fireflies) {
                val glow = 0.6f + 0.4f * sin(world.worldTime * 3.5f + f.phase)
                GLES20.glUniform3f(uTint, 0.95f * glow, 1.0f * glow, 0.45f * glow)
                GLES20.glUniform1f(uAlpha, 0.85f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, f.x, f.y, f.z)
                Matrix.scaleM(modelMatrix, 0, 0.085f, 0.085f, 0.085f)
                drawMesh(unitSphereMesh)
            }

            // Pickups
            GLES20.glUniform1f(uAlpha, 1f)
            GLES20.glUniform3f(uTint, 1f, 1f, 1f)
            for (p in world.pickups) {
                val bob = 0.72f + sin(p.phase) * 0.16f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, bob, p.z)
                Matrix.rotateM(modelMatrix, 0, p.phase * 52f, 0f, 1f, 0f)
                GLES20.glUniform1f(uEmissive, 0.7f)
                if (p.type == PickupType.HEALTH) {
                    drawMesh(healthPickupMesh)
                } else {
                    drawMesh(ammoPickupMesh)
                }
                // Ground beacon ring
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, 0.06f, p.z)
                val rs = 0.75f + sin(p.phase * 2f) * 0.12f
                Matrix.scaleM(modelMatrix, 0, rs, 1f, rs)
                GLES20.glUniform1f(uEmissive, 1f)
                GLES20.glUniform1f(uAlpha, 0.55f)
                if (p.type == PickupType.HEALTH) {
                    GLES20.glUniform3f(uTint, 0.25f, 1f, 0.55f)
                } else {
                    GLES20.glUniform3f(uTint, 1f, 0.78f, 0.2f)
                }
                drawMesh(shockRingMesh)
                GLES20.glUniform3f(uTint, 1f, 1f, 1f)
                GLES20.glUniform1f(uAlpha, 1f)
            }

            // Articulated Enemies & Boss
            GLES20.glUniform1f(uEmissive, 0f)
            for (e in world.enemies) {
                drawEnemy(e)
                if (e.alive && world.phase == GamePhase.PLAYING) {
                    val proj = projectToScreen(e.x, e.type.height + 0.55f, e.z)
                    if (proj != null && e.type != EnemyType.BOSS) {
                        val dist = kotlin.math.hypot(e.x - camX, e.z - camZ)
                        if (dist < 42f && e.hp < e.maxHp) {
                            newEnemyBars.add(
                                ProjectedEnemyBar(
                                    id = e.id,
                                    screenX = proj.first,
                                    screenY = proj.second,
                                    hpFraction = (e.hp / e.maxHp).coerceIn(0f, 1f),
                                    isBoss = false,
                                    distance = dist
                                )
                            )
                        }
                    }
                }
            }

            // Shockwave rings
            GLES20.glUniform1f(uEmissive, 1f)
            for (s in world.shockwaves) {
                val frac = (1f - s.radius / s.maxRadius).coerceIn(0f, 1f)
                GLES20.glUniform3f(uTint, s.r, s.g, s.b)
                GLES20.glUniform1f(uAlpha, frac * 0.85f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, s.x, 0.08f, s.z)
                Matrix.scaleM(modelMatrix, 0, s.radius, 1.4f, s.radius)
                drawMesh(shockRingMesh)
            }

            // Projectiles (plasma orbs & grenades)
            GLES20.glUniform1f(uAlpha, 1f)
            for (p in world.projectiles) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
                if (p.isGrenade) {
                    GLES20.glUniform1f(uEmissive, 0f)
                    GLES20.glUniform3f(uTint, 0.25f, 0.35f, 0.22f)
                    Matrix.rotateM(modelMatrix, 0, world.worldTime * 360f, 1f, 0.6f, 0f)
                    Matrix.scaleM(modelMatrix, 0, 0.2f, 0.24f, 0.2f)
                    drawMesh(unitSphereMesh)
                } else {
                    GLES20.glUniform1f(uEmissive, 1f)
                    GLES20.glUniform3f(uTint, 1.0f, 0.38f, 0.14f)
                    val s = p.radius * 0.95f
                    Matrix.scaleM(modelMatrix, 0, s, s, s)
                    drawMesh(unitSphereMesh)
                }
            }

            // Particles
            GLES20.glUniform1f(uEmissive, 1f)
            for (pt in world.particles) {
                val a = (pt.life / pt.maxLife).coerceIn(0f, 1f)
                GLES20.glUniform3f(uTint, pt.r, pt.g, pt.b)
                GLES20.glUniform1f(uAlpha, a)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, pt.x, pt.y, pt.z)
                val s = pt.size * (0.4f + a * 0.8f)
                Matrix.scaleM(modelMatrix, 0, s, s, s)
                drawMesh(unitBoxMesh)
            }

            // Bullet tracers
            GLES20.glUniform1f(uEmissive, 1f)
            GLES20.glUniform1f(uHitFlash, 0f)
            for (t in world.tracers) {
                val a = (t.life / t.maxLife).coerceIn(0f, 1f)
                drawTracerLine(t.x1, t.y1, t.z1, t.x2, t.y2, t.z2, t.r, t.g, t.b, a)
            }

            // Projected floating damage numbers
            for (d in world.damageTexts) {
                val p = projectToScreen(d.x, d.y, d.z)
                if (p != null) {
                    newDamageNums.add(
                        DamageNumber(
                            id = d.id,
                            screenX = p.first,
                            screenY = p.second,
                            value = d.value,
                            isCrit = d.isCrit,
                            alpha = (d.life / d.maxLife).coerceIn(0f, 1f)
                        )
                    )
                }
            }

            GLES20.glUniform3f(uTint, 1f, 1f, 1f)
            GLES20.glUniform1f(uAlpha, 1f)
            GLES20.glUniform1f(uEmissive, 0f)
            GLES20.glUniform1f(uHitFlash, 0f)
        }

        world.latestEnemyBars = newEnemyBars
        world.latestDamageNumbers = newDamageNums

        // 5. FPS 3D Weapon Viewmodel (clear depth buffer so gun never clips walls/trees!)
        if (world.phase == GamePhase.PLAYING || world.phase == GamePhase.PAUSED) {
            drawWeaponViewmodel(aspect)
        }
    }

    private fun drawSkyDome() {
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(skyProg)
        // Copy view matrix with zero translation
        val rotView = viewMatrix.copyOf()
        rotView[12] = 0f; rotView[13] = 0f; rotView[14] = 0f
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, rotView, 0)
        GLES20.glUniformMatrix4fv(uSkyMvp, 1, false, mvpMatrix, 0)

        skyDomeMesh.position(0)
        GLES20.glEnableVertexAttribArray(aSkyPos)
        GLES20.glVertexAttribPointer(aSkyPos, 3, GLES20.GL_FLOAT, false, 6 * 4, skyDomeMesh)
        skyDomeMesh.position(3)
        GLES20.glEnableVertexAttribArray(aSkyColor)
        GLES20.glVertexAttribPointer(aSkyColor, 3, GLES20.GL_FLOAT, false, 6 * 4, skyDomeMesh)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, skyDomeVerts)
        GLES20.glDisableVertexAttribArray(aSkyPos)
        GLES20.glDisableVertexAttribArray(aSkyColor)
        GLES20.glDepthMask(true)
    }

    private fun drawEnemy(e: EnemyEntity) {
        val deathScale = if (e.alive) 1f else (e.deathTimer / 0.45f).coerceIn(0.05f, 1f)
        val degYaw = Math.toDegrees(e.yaw.toDouble()).toFloat()
        val swing = sin(e.animPhase) * 18f
        val bob = kotlin.math.abs(sin(e.animPhase)) * (if (e.type == EnemyType.BOSS) 0.14f else 0.08f)

        GLES20.glUniform1f(uHitFlash, e.hitFlash * 0.85f)
        GLES20.glUniform1f(uAlpha, if (e.alive) 1f else deathScale)

        when (e.type) {
            EnemyType.SCOUT -> {
                // Fast crimson forest imp
                drawPart(e.x, 0.72f + bob, e.z, degYaw, 0.56f * deathScale, 0.74f * deathScale, 0.42f * deathScale, 0.22f, 0.16f, 0.18f)
                // Head
                drawPart(e.x, 1.38f + bob, e.z, degYaw, 0.44f * deathScale, 0.42f * deathScale, 0.42f * deathScale, 0.82f, 0.20f, 0.20f)
                // Glowing eyes
                GLES20.glUniform1f(uEmissive, 1f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0f, 1.41f, 0.21f, 0.30f, 0.10f, 0.08f, 1f, 0.85f, 0.25f)
                GLES20.glUniform1f(uEmissive, 0f)
                // Legs
                drawLocalPart(e.x, bob, e.z, degYaw, -0.15f, 0.24f, 0f, 0.16f, 0.48f, 0.18f, 0.15f, 0.12f, 0.13f, swing)
                drawLocalPart(e.x, bob, e.z, degYaw, 0.15f, 0.24f, 0f, 0.16f, 0.48f, 0.18f, 0.15f, 0.12f, 0.13f, -swing)
            }

            EnemyType.STALKER -> {
                // Sleek obsidian wolf-sentinel with orange visor
                drawPart(e.x, 0.88f + bob, e.z, degYaw, 0.72f * deathScale, 0.86f * deathScale, 0.54f * deathScale, 0.16f, 0.18f, 0.22f)
                drawPart(e.x, 1.56f + bob, e.z, degYaw, 0.48f * deathScale, 0.46f * deathScale, 0.52f * deathScale, 0.24f, 0.22f, 0.28f)
                // Glowing orange hunter visor
                GLES20.glUniform1f(uEmissive, 1f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0f, 1.58f, 0.26f, 0.40f, 0.12f, 0.09f, 1f, 0.50f, 0.12f)
                GLES20.glUniform1f(uEmissive, 0f)
                // Shoulders & blade arms
                drawLocalPart(e.x, bob, e.z, degYaw, -0.50f, 1.04f, 0.12f, 0.20f, 0.72f, 0.24f, 0.75f, 0.30f, 0.12f, -swing)
                drawLocalPart(e.x, bob, e.z, degYaw, 0.50f, 1.04f, 0.12f, 0.20f, 0.72f, 0.24f, 0.75f, 0.30f, 0.12f, swing)
                drawLocalPart(e.x, bob, e.z, degYaw, -0.20f, 0.32f, 0f, 0.20f, 0.64f, 0.22f, 0.13f, 0.14f, 0.18f, swing)
                drawLocalPart(e.x, bob, e.z, degYaw, 0.20f, 0.32f, 0f, 0.20f, 0.64f, 0.22f, 0.13f, 0.14f, 0.18f, -swing)
            }

            EnemyType.BRUTE -> {
                // Heavy mossy stone juggernaut
                drawPart(e.x, 1.25f + bob, e.z, degYaw, 1.38f * deathScale, 1.38f * deathScale, 0.92f * deathScale, 0.30f, 0.34f, 0.28f)
                // Moss shoulders
                drawLocalPart(e.x, bob, e.z, degYaw, -0.85f, 1.72f, 0f, 0.58f, 0.58f, 0.78f, 0.24f, 0.48f, 0.26f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0.85f, 1.72f, 0f, 0.58f, 0.58f, 0.78f, 0.24f, 0.48f, 0.26f)
                // Head
                drawPart(e.x, 2.30f + bob, e.z, degYaw, 0.68f * deathScale, 0.62f * deathScale, 0.68f * deathScale, 0.38f, 0.36f, 0.34f)
                // Glowing chest core & eyes
                GLES20.glUniform1f(uEmissive, 1f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0f, 1.32f, 0.48f, 0.42f, 0.42f, 0.14f, 1f, 0.72f, 0.18f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0f, 2.34f, 0.35f, 0.42f, 0.12f, 0.09f, 1f, 0.45f, 0.15f)
                GLES20.glUniform1f(uEmissive, 0f)
                // Heavy arms & legs
                drawLocalPart(e.x, bob, e.z, degYaw, -0.92f, 0.92f, 0.1f, 0.42f, 1.15f, 0.44f, 0.28f, 0.30f, 0.26f, -swing * 0.6f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0.92f, 0.92f, 0.1f, 0.42f, 1.15f, 0.44f, 0.28f, 0.30f, 0.26f, swing * 0.6f)
                drawLocalPart(e.x, bob, e.z, degYaw, -0.36f, 0.42f, 0f, 0.38f, 0.84f, 0.42f, 0.24f, 0.26f, 0.24f, swing * 0.5f)
                drawLocalPart(e.x, bob, e.z, degYaw, 0.36f, 0.42f, 0f, 0.38f, 0.84f, 0.42f, 0.24f, 0.26f, 0.24f, -swing * 0.5f)
            }

            EnemyType.BOSS -> drawBossModel(e, degYaw, bob, swing, deathScale)
        }

        GLES20.glUniform1f(uHitFlash, 0f)
        GLES20.glUniform1f(uEmissive, 0f)
        GLES20.glUniform1f(uAlpha, 1f)
        GLES20.glUniform3f(uTint, 1f, 1f, 1f)
    }

    private fun drawBossModel(e: EnemyEntity, degYaw: Float, bob: Float, swing: Float, deathScale: Float) {
        val coreR = if (e.bossPhase == 3) 1.0f else if (e.bossPhase == 2) 1.0f else 0.28f
        val coreG = if (e.bossPhase == 3) 0.22f else if (e.bossPhase == 2) 0.72f else 1.0f
        val coreB = if (e.bossPhase == 3) 0.16f else if (e.bossPhase == 2) 0.18f else 0.62f
        val slamRaise = if (e.bossSlamWindup > 0f) 1.2f else 0f

        // Massive ancient bark torso
        drawPart(e.x, 2.55f + bob, e.z, degYaw, 2.35f * deathScale, 2.45f * deathScale, 1.55f * deathScale, 0.31f, 0.24f, 0.17f)
        // Mossy stone waist armor
        drawPart(e.x, 1.38f + bob, e.z, degYaw, 1.85f * deathScale, 0.85f * deathScale, 1.25f * deathScale, 0.22f, 0.44f, 0.25f)
        // Colossal shoulder pads
        drawLocalPart(e.x, bob, e.z, degYaw, -1.60f, 3.40f, 0f, 1.15f, 0.98f, 1.25f, 0.21f, 0.45f, 0.24f)
        drawLocalPart(e.x, bob, e.z, degYaw, 1.60f, 3.40f, 0f, 1.15f, 0.98f, 1.25f, 0.21f, 0.45f, 0.24f)
        // Towering head
        drawPart(e.x, 4.35f + bob, e.z, degYaw, 1.15f * deathScale, 1.15f * deathScale, 1.10f * deathScale, 0.36f, 0.28f, 0.20f)
        // Giant antler crown!
        drawLocalPart(e.x, bob, e.z, degYaw, -0.78f, 5.25f, -0.1f, 0.22f, 1.35f, 0.22f, 0.44f, 0.33f, 0.21f, -24f, true)
        drawLocalPart(e.x, bob, e.z, degYaw, 0.78f, 5.25f, -0.1f, 0.22f, 1.35f, 0.22f, 0.44f, 0.33f, 0.21f, 24f, true)
        drawLocalPart(e.x, bob, e.z, degYaw, -1.20f, 5.55f, -0.1f, 0.16f, 0.72f, 0.16f, 0.50f, 0.38f, 0.24f, -45f, true)
        drawLocalPart(e.x, bob, e.z, degYaw, 1.20f, 5.55f, -0.1f, 0.16f, 0.72f, 0.16f, 0.50f, 0.38f, 0.24f, 45f, true)

        // Glowing weakspot chest crystal & eyes
        val pulse = 0.88f + 0.16f * sin(world.worldTime * (if (e.bossPhase == 3) 9f else 4.5f))
        GLES20.glUniform1f(uEmissive, 1f)
        drawLocalPart(e.x, bob, e.z, degYaw, 0f, 2.85f, 0.84f, 0.88f * pulse, 1.05f * pulse, 0.32f, coreR, coreG, coreB)
        drawLocalPart(e.x, bob, e.z, degYaw, 0f, 4.42f, 0.58f, 0.76f, 0.20f, 0.14f, coreR, coreG, coreB)
        // Crown gem
        drawLocalPart(e.x, bob, e.z, degYaw, 0f, 5.20f, 0.25f, 0.34f * pulse, 0.52f * pulse, 0.34f * pulse, coreR, coreG, coreB)
        // Orbiting rune crystal shards!
        for (i in 0 until 3) {
            val oa = world.worldTime * (if (e.bossPhase == 3) 3.2f else 1.7f) + i * 2.094f
            val ox = cos(oa) * 2.6f
            val oz = sin(oa) * 2.6f
            val oy = 3.5f + sin(world.worldTime * 2.6f + i) * 0.45f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, e.x + ox, oy, e.z + oz)
            Matrix.rotateM(modelMatrix, 0, world.worldTime * 90f + i * 60f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.26f, 0.62f, 0.26f)
            GLES20.glUniform3f(uTint, coreR, coreG, coreB)
            drawMesh(unitSphereMesh)
        }
        GLES20.glUniform1f(uEmissive, 0f)

        // Giant sweeping arms
        val armAngle = if (e.bossSlamWindup > 0f) -75f else -swing * 0.7f
        drawLocalPart(e.x, bob + slamRaise, e.z, degYaw, -1.78f, 2.05f, 0.22f, 0.72f, 2.10f, 0.72f, 0.34f, 0.26f, 0.18f, armAngle)
        drawLocalPart(e.x, bob + slamRaise, e.z, degYaw, 1.78f, 2.05f, 0.22f, 0.72f, 2.10f, 0.72f, 0.34f, 0.26f, 0.18f, if (e.bossSlamWindup > 0f) -75f else swing * 0.7f)
        // Massive root legs
        drawLocalPart(e.x, bob, e.z, degYaw, -0.72f, 0.72f, 0f, 0.76f, 1.44f, 0.80f, 0.26f, 0.20f, 0.14f, swing * 0.4f)
        drawLocalPart(e.x, bob, e.z, degYaw, 0.72f, 0.72f, 0f, 0.76f, 1.44f, 0.80f, 0.26f, 0.20f, 0.14f, -swing * 0.4f)
    }

    private fun drawPart(
        x: Float, y: Float, z: Float, degYaw: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        GLES20.glUniform3f(uTint, r, g, b)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, degYaw, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(unitBoxMesh)
    }

    private fun drawLocalPart(
        ex: Float, ey: Float, ez: Float, degYaw: Float,
        lx: Float, ly: Float, lz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        tiltDeg: Float = 0f,
        tiltZ: Boolean = false
    ) {
        GLES20.glUniform3f(uTint, r, g, b)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, ex, ey, ez)
        Matrix.rotateM(modelMatrix, 0, degYaw, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, lx, ly, lz)
        if (tiltDeg != 0f) {
            if (tiltZ) Matrix.rotateM(modelMatrix, 0, tiltDeg, 0f, 0f, 1f)
            else Matrix.rotateM(modelMatrix, 0, tiltDeg, 1f, 0f, 0f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(unitBoxMesh)
    }

    private fun drawWeaponViewmodel(aspect: Float) {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        val vpSave = viewProjMatrix.copyOf()
        val isPortrait = aspect < 1f
        Matrix.perspectiveM(projMatrix, 0, if (isPortrait) 72f else 58f, aspect, 0.05f, 15f)
        Matrix.setIdentityM(viewMatrix, 0)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(worldProg)
        GLES20.glUniform3f(uSunDir, 0.4f, 0.7f, 0.5f)
        GLES20.glUniform3f(uSunColor, 1.0f, 0.90f, 0.72f)
        GLES20.glUniform3f(uSkyAmbient, 0.48f, 0.56f, 0.52f)
        GLES20.glUniform3f(uGroundAmbient, 0.22f, 0.28f, 0.22f)
        GLES20.glUniform1f(uFogDensity, 0.0f)
        GLES20.glUniform3f(uCameraPos, 0f, 0f, 0f)
        GLES20.glUniform1f(uHitFlash, 0f)
        GLES20.glUniform1f(uEmissive, 0f)
        GLES20.glUniform3f(uTint, 1f, 1f, 1f)
        GLES20.glUniform1f(uAlpha, 1f)

        val bobX = cos(world.walkBobPhase * 0.5f) * 0.022f * world.walkBobAmount
        val bobY = kotlin.math.abs(sin(world.walkBobPhase)) * 0.026f * world.walkBobAmount
        val recoilZ = world.weaponRecoil * (if (world.currentWeapon == WeaponType.SHOTGUN) 0.16f else 0.09f)
        val recoilPitch = world.weaponRecoil * (if (world.currentWeapon == WeaponType.SHOTGUN) 14f else 6f)
        val reloadDip = if (world.isReloading) {
            val p = (world.reloadTimer / world.currentWeapon.reloadDuration).coerceIn(0f, 1f)
            sin(p * PI).toFloat()
        } else 0f
        val switchDip = world.weaponSwitchAnim * 0.35f

        val baseX = if (isPortrait) 0.16f else 0.34f
        val baseY = if (isPortrait) -0.31f else -0.29f
        val baseZ = if (isPortrait) -0.66f else -0.58f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(
            modelMatrix, 0,
            baseX + bobX,
            baseY - bobY - reloadDip * 0.24f - switchDip,
            baseZ + recoilZ
        )
        Matrix.rotateM(modelMatrix, 0, recoilPitch - reloadDip * 28f, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, reloadDip * 22f, 0f, 0f, 1f)

        val mesh = if (world.currentWeapon == WeaponType.SHOTGUN) shotgunMesh else rifleMesh
        drawMesh(mesh)

        // Bright 3D muzzle flash star!
        if (world.muzzleFlashTimer > 0f) {
            GLES20.glUniform1f(uEmissive, 1f)
            val isShotgun = world.currentWeapon == WeaponType.SHOTGUN
            GLES20.glUniform3f(uTint, 1.0f, if (isShotgun) 0.72f else 0.90f, 0.35f)
            Matrix.translateM(modelMatrix, 0, 0f, 0.055f, if (isShotgun) -0.58f else -0.64f)
            Matrix.rotateM(modelMatrix, 0, world.worldTime * 900f, 0f, 0f, 1f)
            val ms = if (isShotgun) 0.26f else 0.18f
            Matrix.scaleM(modelMatrix, 0, ms, ms, ms)
            drawMesh(muzzleStarMesh)
        }

        // Restore viewProjMatrix
        System.arraycopy(vpSave, 0, viewProjMatrix, 0, 16)
    }

    private fun drawMesh(mesh: GlMesh) {
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)

        mesh.buffer.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, mesh.strideBytes, mesh.buffer)
        mesh.buffer.position(3)
        GLES20.glEnableVertexAttribArray(aNormal)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, mesh.strideBytes, mesh.buffer)
        mesh.buffer.position(6)
        GLES20.glEnableVertexAttribArray(aColor)
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false, mesh.strideBytes, mesh.buffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNormal)
        GLES20.glDisableVertexAttribArray(aColor)
    }

    private fun drawTracerLine(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES20.glUniform3f(uTint, r, g, b)
        GLES20.glUniform1f(uAlpha, a)

        lineData[0] = x1; lineData[1] = y1; lineData[2] = z1
        lineData[3] = x2; lineData[4] = y2; lineData[5] = z2
        lineBuf.clear()
        lineBuf.put(lineData)
        lineBuf.position(0)

        GLES20.glLineWidth(3.5f)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, lineBuf)
        GLES20.glDisableVertexAttribArray(aNormal)
        GLES20.glDisableVertexAttribArray(aColor)
        GLES20.glVertexAttrib3f(aNormal, 0f, 1f, 0f)
        GLES20.glVertexAttrib3f(aColor, 1f, 1f, 1f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        GLES20.glDisableVertexAttribArray(aPos)
    }

    private fun projectToScreen(wx: Float, wy: Float, wz: Float): Pair<Float, Float>? {
        tempVec[0] = wx; tempVec[1] = wy; tempVec[2] = wz; tempVec[3] = 1f
        Matrix.multiplyMV(projectedVec, 0, viewProjMatrix, 0, tempVec, 0)
        val w = projectedVec[3]
        if (w <= 0.1f) return null
        val ndcX = projectedVec[0] / w
        val ndcY = projectedVec[1] / w
        if (ndcX < -1.05f || ndcX > 1.05f || ndcY < -1.05f || ndcY > 1.05f) return null
        return ((ndcX + 1f) * 0.5f) to ((1f - ndcY) * 0.5f)
    }

    // --- Procedural Asset Builders ---

    private fun buildSkyDome() {
        val verts = mutableListOf<Float>()
        val radius = 110f
        val rings = 8
        val sectors = 20

        fun skyColor(elev: Float, azim: Float): Triple<Float, Float, Float> {
            // Blend horizon turquoise-gold into upper teal-indigo canopy
            val h = elev.coerceIn(-0.1f, 1f)
            val sunGlow = (cos(azim + 2.4f) * 0.5f + 0.5f) * (1f - h).coerceIn(0f, 1f)
            val baseR = 0.24f * (1f - h) + 0.08f * h
            val baseG = 0.48f * (1f - h) + 0.22f * h
            val baseB = 0.44f * (1f - h) + 0.28f * h
            val gFactor = sunGlow * sunGlow * 0.72f
            return Triple(
                (baseR + gFactor * 0.82f).coerceAtMost(1f),
                (baseG + gFactor * 0.50f).coerceAtMost(1f),
                (baseB + gFactor * 0.14f).coerceAtMost(1f)
            )
        }

        fun push(x: Float, y: Float, z: Float, c: Triple<Float, Float, Float>) {
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(c.first); verts.add(c.second); verts.add(c.third)
        }

        for (i in 0 until rings) {
            val e0 = -0.15f + (i.toFloat() / rings) * (PI.toFloat() * 0.65f)
            val e1 = -0.15f + ((i + 1).toFloat() / rings) * (PI.toFloat() * 0.65f)
            val y0 = sin(e0) * radius; val r0 = cos(e0) * radius
            val y1 = sin(e1) * radius; val r1 = cos(e1) * radius
            for (j in 0 until sectors) {
                val a0 = (j.toFloat() / sectors) * (2f * PI.toFloat())
                val a1 = ((j + 1).toFloat() / sectors) * (2f * PI.toFloat())
                val c00 = skyColor(sin(e0), a0)
                val c10 = skyColor(sin(e0), a1)
                val c11 = skyColor(sin(e1), a1)
                val c01 = skyColor(sin(e1), a0)
                val x00 = cos(a0) * r0; val z00 = sin(a0) * r0
                val x10 = cos(a1) * r0; val z10 = sin(a1) * r0
                val x11 = cos(a1) * r1; val z11 = sin(a1) * r1
                val x01 = cos(a0) * r1; val z01 = sin(a0) * r1
                push(x00, y0, z00, c00); push(x10, y0, z10, c10); push(x11, y1, z11, c11)
                push(x00, y0, z00, c00); push(x11, y1, z11, c11); push(x01, y1, z01, c01)
            }
        }
        val arr = verts.toFloatArray()
        skyDomeVerts = arr.size / 6
        skyDomeMesh = ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(arr); position(0)
            }
    }

    private fun buildStaticForest(): GlMesh {
        val mb = MeshBuilder()
        val rng = Random(1337)

        // 1. Forest floor grid with stone clearing ring, earthy paths, and mossy patches
        val grid = 24
        val half = 48f
        val step = (half * 2f) / grid
        for (ix in 0 until grid) {
            for (iz in 0 until grid) {
                val x0 = -half + ix * step
                val z0 = -half + iz * step
                val x1 = x0 + step
                val z1 = z0 + step
                val cx = (x0 + x1) * 0.5f
                val cz = (z0 + z1) * 0.5f
                val d = kotlin.math.hypot(cx, cz)
                val noise = (rng.nextFloat() - 0.5f) * 0.05f
                val (r, g, b) = when {
                    d < 4.5f -> Triple(0.36f + noise, 0.38f + noise, 0.30f + noise) // Ancient center stone floor
                    d < 10.5f -> Triple(0.31f + noise, 0.42f + noise, 0.22f + noise) // Sunlit mossy clearing
                    d < 32f -> Triple(0.18f + noise, 0.36f + noise, 0.16f + noise) // Lush forest grass
                    else -> Triple(0.12f + noise, 0.24f + noise, 0.12f + noise) // Deep treeline edge
                }
                mb.addQuad(x0, 0f, z0, x0, 0f, z1, x1, 0f, z1, x1, 0f, z0, r, g, b)
            }
        }

        // Decorative stone ring marking the boss arena clearing
        mb.addRing(0f, 0.04f, 0f, 9.6f, 11.4f, 28, 0.44f, 0.46f, 0.40f)
        mb.addRing(0f, 0.05f, 0f, 3.8f, 4.4f, 20, 0.30f, 0.62f, 0.44f)

        // 2. Pine trees (layered low-poly evergreen canopies + bark trunks)
        val foliageShades = arrayOf(
            Triple(0.12f, 0.38f, 0.20f),
            Triple(0.16f, 0.44f, 0.22f),
            Triple(0.09f, 0.31f, 0.18f)
        )
        for (t in world.trees) {
            val trunkH = t.height * 0.34f
            mb.addCylinder(t.x, 0f, t.z, t.trunkRadius * 1.15f, t.trunkRadius * 0.82f, trunkH + 1.2f, 6, 0.34f, 0.23f, 0.15f, capTop = false)
            val col = foliageShades[t.shadeVariant % foliageShades.size]
            val tiers = 3
            var baseY = trunkH * 0.78f
            for (k in 0 until tiers) {
                val tierFrac = 1f - k * 0.24f
                val coneR = t.foliageRadius * tierFrac
                val coneH = (t.height * 0.38f) * (1f - k * 0.14f)
                val brighten = 1f + k * 0.11f
                mb.addCone(
                    t.x, baseY, t.z,
                    coneR, coneH, 6,
                    (col.first * brighten).coerceAtMost(1f),
                    (col.second * brighten).coerceAtMost(1f),
                    (col.third * brighten).coerceAtMost(1f),
                    yawOffset = (t.yaw + k * 28f) * (PI.toFloat() / 180f)
                )
                baseY += coneH * 0.56f
            }
        }

        // 3. Ancient stone monolith pillars with emerald rune bands
        for (p in world.pillars) {
            mb.addBox(p.x, p.height * 0.5f, p.z, p.radius * 1.45f, p.height, p.radius * 1.45f, 0.44f, 0.46f, 0.43f)
            mb.addBox(p.x, p.height * 0.12f, p.z, p.radius * 1.85f, 0.55f, p.radius * 1.85f, 0.32f, 0.38f, 0.30f)
            mb.addBox(p.x, p.height * 0.68f, p.z, p.radius * 1.56f, 0.22f, p.radius * 1.56f, 0.24f, 0.85f, 0.52f)
        }

        // 4. Mossy boulders
        for (r in world.rocks) {
            mb.addOctaSphere(r.x, r.height * 0.35f, r.z, r.radius, 3, 6, 0.42f, 0.45f, 0.41f, scaleY = r.height / r.radius * 0.82f)
        }

        // 5. Fern / bush tufts scattered for grounded forest richness
        for (i in 0 until 75) {
            val a = rng.nextFloat() * 6.283f
            val d = 10.5f + rng.nextFloat() * 25f
            val fx = cos(a) * d
            val fz = sin(a) * d
            val fr = 0.45f + rng.nextFloat() * 0.45f
            val fh = 0.45f + rng.nextFloat() * 0.42f
            mb.addCone(fx, 0f, fz, fr, fh, 5, 0.22f, 0.48f, 0.20f, a)
        }

        // 6. Distant mountain cliff ridge surrounding the forest valley
        val peaks = 28
        for (i in 0 until peaks) {
            val a = (i.toFloat() / peaks) * (2f * PI.toFloat())
            val d = 56f + rng.nextFloat() * 8f
            val mh = 18f + rng.nextFloat() * 22f
            val mr = 14f + rng.nextFloat() * 8f
            mb.addCone(cos(a) * d, -1f, sin(a) * d, mr, mh, 5, 0.20f, 0.33f, 0.30f, a)
        }

        return mb.build()
    }

    private fun buildRifleMesh(): GlMesh {
        val mb = MeshBuilder()
        // Main tactical receiver
        mb.addBox(0f, 0f, 0f, 0.085f, 0.105f, 0.46f, 0.16f, 0.19f, 0.20f)
        // Emerald forest trim rail
        mb.addBox(0f, 0.062f, -0.02f, 0.050f, 0.022f, 0.34f, 0.22f, 0.88f, 0.54f)
        // Barrel + shroud
        mb.addBox(0f, 0.015f, -0.34f, 0.044f, 0.044f, 0.34f, 0.24f, 0.27f, 0.29f)
        mb.addBox(0f, 0.015f, -0.52f, 0.026f, 0.026f, 0.14f, 0.12f, 0.14f, 0.15f)
        // Optic reflex sight
        mb.addBox(0f, 0.095f, -0.04f, 0.052f, 0.052f, 0.085f, 0.14f, 0.16f, 0.18f)
        mb.addBox(0f, 0.10f, -0.08f, 0.030f, 0.026f, 0.015f, 0.28f, 0.95f, 0.58f)
        // Angled magazine
        mb.addBox(0f, -0.10f, -0.08f, 0.052f, 0.14f, 0.09f, 0.24f, 0.28f, 0.26f)
        // Side amber battery indicator
        mb.addBox(-0.046f, 0.02f, -0.02f, 0.012f, 0.028f, 0.12f, 1.0f, 0.72f, 0.18f)
        return mb.build()
    }

    private fun buildShotgunMesh(): GlMesh {
        val mb = MeshBuilder()
        // Heavy receiver
        mb.addBox(0f, 0f, 0f, 0.115f, 0.125f, 0.44f, 0.20f, 0.20f, 0.19f)
        // Brass/amber top heat shield
        mb.addBox(0f, 0.070f, -0.14f, 0.076f, 0.025f, 0.36f, 0.92f, 0.66f, 0.20f)
        // Thick twin barrels
        mb.addBox(-0.028f, 0.022f, -0.34f, 0.040f, 0.048f, 0.36f, 0.16f, 0.17f, 0.18f)
        mb.addBox(0.028f, 0.022f, -0.34f, 0.040f, 0.048f, 0.36f, 0.16f, 0.17f, 0.18f)
        // Wooden forest pump grip
        mb.addBox(0f, -0.045f, -0.25f, 0.086f, 0.068f, 0.18f, 0.48f, 0.30f, 0.16f)
        // Rear sight glow
        mb.addBox(0f, 0.092f, -0.01f, 0.036f, 0.020f, 0.04f, 1.0f, 0.52f, 0.16f)
        return mb.build()
    }

    private fun buildHealthPickup(): GlMesh {
        val mb = MeshBuilder()
        mb.addBox(0f, 0f, 0f, 0.55f, 0.46f, 0.38f, 0.94f, 0.98f, 0.95f)
        // Bold green medical cross
        mb.addBox(0f, 0f, 0.20f, 0.30f, 0.10f, 0.06f, 0.16f, 0.92f, 0.46f)
        mb.addBox(0f, 0f, 0.20f, 0.10f, 0.30f, 0.06f, 0.16f, 0.92f, 0.46f)
        mb.addBox(0f, 0f, -0.20f, 0.30f, 0.10f, 0.06f, 0.16f, 0.92f, 0.46f)
        mb.addBox(0f, 0f, -0.20f, 0.10f, 0.30f, 0.06f, 0.16f, 0.92f, 0.46f)
        return mb.build()
    }

    private fun buildAmmoPickup(): GlMesh {
        val mb = MeshBuilder()
        mb.addBox(0f, 0f, 0f, 0.56f, 0.38f, 0.40f, 0.20f, 0.28f, 0.20f)
        mb.addBox(0f, 0.05f, 0f, 0.60f, 0.09f, 0.44f, 1.0f, 0.76f, 0.18f)
        mb.addBox(0f, 0.22f, 0f, 0.26f, 0.07f, 0.12f, 1.0f, 0.85f, 0.34f)
        return mb.build()
    }

    private fun buildMuzzleStar(): GlMesh {
        val mb = MeshBuilder()
        mb.addBox(0f, 0f, 0f, 1.0f, 0.22f, 0.22f, 1f, 0.92f, 0.55f)
        mb.addBox(0f, 0f, 0f, 0.22f, 1.0f, 0.22f, 1f, 0.92f, 0.55f)
        mb.addBox(0f, 0f, 0f, 0.65f, 0.65f, 0.65f, 1f, 0.78f, 0.28f)
        return mb.build()
    }
}
