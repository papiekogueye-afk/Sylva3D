package com.example.game

import android.content.Context
import android.opengl.GLSurfaceView

/**
 * GLSurfaceView wrapper running our OpenGL ES 2.0 3D forest renderer at full frame rate.
 */
class ForestGlView(context: Context, world: GameWorld) : GLSurfaceView(context) {
    private val renderer: ForestGlRenderer

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        renderer = ForestGlRenderer(world)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}
