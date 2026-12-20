package com.example.game

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interleaved static/dynamic mesh holding position (3), normal (3), color (3) per vertex.
 */
class GlMesh(data: FloatArray, val vertexCount: Int) {
    val buffer: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(data)
            position(0)
        }
    val strideBytes: Int = 9 * 4
}

/**
 * Procedural low-poly / stylized 3D geometry builder with crisp flat-shaded facets
 * and vertex colors for strong readability in our sunlit misty forest.
 */
class MeshBuilder {
    private var floats = FloatArray(1024)
    private var size = 0

    private fun ensureCapacity(extra: Int) {
        if (size + extra > floats.size) {
            floats = floats.copyOf(maxOf(floats.size * 2, size + extra + 256))
        }
    }

    fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float) {
        ensureCapacity(9)
        floats[size++] = x
        floats[size++] = y
        floats[size++] = z
        floats[size++] = nx
        floats[size++] = ny
        floats[size++] = nz
        floats[size++] = r
        floats[size++] = g
        floats[size++] = b
    }

    fun addTri(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float
    ) {
        val ux = x2 - x1
        val uy = y2 - y1
        val uz = z2 - z1
        val vx = x3 - x1
        val vy = y3 - y1
        val vz = z3 - z1
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 1e-6f) {
            nx /= len
            ny /= len
            nz /= len
        } else {
            ny = 1f
        }
        addVertex(x1, y1, z1, nx, ny, nz, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, r, g, b)
        addVertex(x3, y3, z3, nx, ny, nz, r, g, b)
    }

    fun addQuad(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        x4: Float, y4: Float, z4: Float,
        r: Float, g: Float, b: Float
    ) {
        addTri(x1, y1, z1, x2, y2, z2, x3, y3, z3, r, g, b)
        addTri(x1, y1, z1, x3, y3, z3, x4, y4, z4, r, g, b)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        // Front (+Z)
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b)
        // Back (-Z)
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.94f, g * 0.94f, b * 0.94f)
        // Right (+X)
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.96f, g * 0.96f, b * 0.96f)
        // Left (-X)
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.92f, g * 0.92f, b * 0.92f)
        // Top (+Y)
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, (r * 1.06f).coerceAtMost(1f), (g * 1.06f).coerceAtMost(1f), (b * 1.06f).coerceAtMost(1f))
        // Bottom (-Y)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.78f, g * 0.78f, b * 0.78f)
    }

    fun addCylinder(
        cx: Float, yBottom: Float, cz: Float,
        bottomRadius: Float, topRadius: Float, height: Float,
        segments: Int,
        r: Float, g: Float, b: Float,
        capTop: Boolean = true,
        yawOffset: Float = 0f
    ) {
        val yTop = yBottom + height
        val step = (2.0 * PI / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = yawOffset + i * step
            val a1 = yawOffset + (i + 1) * step
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val shade = 0.92f + 0.12f * ((i % 2).toFloat() * 0.5f)
            val cr = (r * shade).coerceAtMost(1f)
            val cg = (g * shade).coerceAtMost(1f)
            val cb = (b * shade).coerceAtMost(1f)
            addQuad(
                cx + c0 * bottomRadius, yBottom, cz + s0 * bottomRadius,
                cx + c0 * topRadius, yTop, cz + s0 * topRadius,
                cx + c1 * topRadius, yTop, cz + s1 * topRadius,
                cx + c1 * bottomRadius, yBottom, cz + s1 * bottomRadius,
                cr, cg, cb
            )
            if (capTop && topRadius > 0.001f) {
                addTri(
                    cx, yTop, cz,
                    cx + c1 * topRadius, yTop, cz + s1 * topRadius,
                    cx + c0 * topRadius, yTop, cz + s0 * topRadius,
                    (r * 1.05f).coerceAtMost(1f), (g * 1.05f).coerceAtMost(1f), (b * 1.05f).coerceAtMost(1f)
                )
            }
        }
    }

    fun addCone(
        cx: Float, yBottom: Float, cz: Float,
        radius: Float, height: Float,
        segments: Int,
        r: Float, g: Float, b: Float,
        yawOffset: Float = 0f
    ) {
        val yTop = yBottom + height
        val step = (2.0 * PI / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = yawOffset + i * step
            val a1 = yawOffset + (i + 1) * step
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val shade = 0.88f + 0.18f * (i % 2)
            addTri(
                cx + c0 * radius, yBottom, cz + s0 * radius,
                cx, yTop, cz,
                cx + c1 * radius, yBottom, cz + s1 * radius,
                (r * shade).coerceAtMost(1f), (g * shade).coerceAtMost(1f), (b * shade).coerceAtMost(1f)
            )
            // Subtle underside cap so looking upward under trees looks solid
            addTri(
                cx, yBottom, cz,
                cx + c0 * radius, yBottom, cz + s0 * radius,
                cx + c1 * radius, yBottom, cz + s1 * radius,
                r * 0.55f, g * 0.55f, b * 0.55f
            )
        }
    }

    fun addOctaSphere(
        cx: Float, cy: Float, cz: Float,
        radius: Float,
        rings: Int,
        sectors: Int,
        r: Float, g: Float, b: Float,
        scaleY: Float = 1f
    ) {
        for (i in 0 until rings) {
            val v0 = (i.toFloat() / rings - 0.5f) * PI.toFloat()
            val v1 = ((i + 1).toFloat() / rings - 0.5f) * PI.toFloat()
            val y0 = sin(v0) * radius * scaleY
            val y1 = sin(v1) * radius * scaleY
            val r0 = cos(v0) * radius
            val r1 = cos(v1) * radius
            for (j in 0 until sectors) {
                val u0 = (j.toFloat() / sectors) * (2f * PI.toFloat())
                val u1 = ((j + 1).toFloat() / sectors) * (2f * PI.toFloat())
                val x00 = cx + cos(u0) * r0; val z00 = cz + sin(u0) * r0
                val x10 = cx + cos(u1) * r0; val z10 = cz + sin(u1) * r0
                val x11 = cx + cos(u1) * r1; val z11 = cz + sin(u1) * r1
                val x01 = cx + cos(u0) * r1; val z01 = cz + sin(u0) * r1
                val shade = 0.92f + 0.12f * ((i + j) % 2)
                addQuad(
                    x00, cy + y0, z00,
                    x01, cy + y1, z01,
                    x11, cy + y1, z11,
                    x10, cy + y0, z10,
                    (r * shade).coerceAtMost(1f), (g * shade).coerceAtMost(1f), (b * shade).coerceAtMost(1f)
                )
            }
        }
    }

    fun addRing(
        cx: Float, y: Float, cz: Float,
        innerR: Float, outerR: Float, segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val step = (2.0 * PI / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            addQuad(
                cx + c0 * innerR, y, cz + s0 * innerR,
                cx + c0 * outerR, y, cz + s0 * outerR,
                cx + c1 * outerR, y, cz + s1 * outerR,
                cx + c1 * innerR, y, cz + s1 * innerR,
                r, g, b
            )
        }
    }

    fun build(): GlMesh {
        val data = floats.copyOf(size)
        return GlMesh(data, size / 9)
    }
}
