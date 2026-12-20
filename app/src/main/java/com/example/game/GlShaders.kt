package com.example.game

import android.opengl.GLES20

/**
 * Custom OpenGL ES 2.0 shaders with directional sunlight, sky-ground hemisphere fill,
 * exponential atmospheric mist fog, and hit-flash / emissive modes.
 */
object GlShaders {

    const val WORLD_VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        uniform mat4 uModelMatrix;
        attribute vec4 aPosition;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        varying vec3 vColor;
        varying vec3 vNormal;
        varying vec3 vWorldPos;
        void main() {
            vec4 worldPos = uModelMatrix * aPosition;
            vWorldPos = worldPos.xyz;
            vNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);
            vColor = aColor;
            gl_Position = uMVPMatrix * aPosition;
        }
    """

    const val WORLD_FRAGMENT_SHADER = """
        precision mediump float;
        uniform vec3 uSunDir;
        uniform vec3 uSunColor;
        uniform vec3 uSkyAmbient;
        uniform vec3 uGroundAmbient;
        uniform vec3 uFogColor;
        uniform float uFogDensity;
        uniform vec3 uCameraPos;
        uniform float uHitFlash;
        uniform float uEmissive;
        uniform vec3 uTint;
        uniform float uAlpha;
        varying vec3 vColor;
        varying vec3 vNormal;
        varying vec3 vWorldPos;
        void main() {
            vec3 baseColor = vColor * uTint;
            vec3 color;
            if (uEmissive > 0.5) {
                color = baseColor;
            } else {
                vec3 n = normalize(vNormal);
                float ndotl = max(dot(n, normalize(uSunDir)), 0.0);
                float hemi = n.y * 0.5 + 0.5;
                vec3 ambient = mix(uGroundAmbient, uSkyAmbient, hemi);
                vec3 viewDir = normalize(uCameraPos - vWorldPos);
                float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0) * 0.16;
                color = baseColor * (ambient + uSunColor * ndotl * 0.92) + uSunColor * rim;
                color = mix(color, vec3(1.0, 0.96, 0.90), uHitFlash);
            }
            float dist = length(vWorldPos - uCameraPos);
            float fogFactor = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);
            fogFactor = clamp(fogFactor, 0.0, 1.0);
            if (uEmissive > 0.5) {
                fogFactor *= 0.45;
            }
            vec3 finalColor = mix(color, uFogColor, fogFactor);
            gl_FragColor = vec4(finalColor, uAlpha);
        }
    """

    const val SKY_VERTEX_SHADER = """
        uniform mat4 uMVPMatrix;
        attribute vec4 aPosition;
        attribute vec3 aColor;
        varying vec3 vColor;
        void main() {
            vColor = aColor;
            gl_Position = uMVPMatrix * aPosition;
        }
    """

    const val SKY_FRAGMENT_SHADER = """
        precision mediump float;
        varying vec3 vColor;
        void main() {
            gl_FragColor = vec4(vColor, 1.0);
        }
    """

    fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }

    fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw RuntimeException("Program link error: $log")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }
}
