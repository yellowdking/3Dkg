package com.yellowdking.threedkg.render

import android.opengl.GLES30
import android.util.Log

internal object GlUtils {
    private const val TAG = "3DkgGL"

    fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        check(shader != 0) { "glCreateShader failed for type=$type" }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == GLES30.GL_FALSE) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Shader compile failed (type=$type): $log")
        }
        return shader
    }

    fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vert = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val frag = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES30.glCreateProgram()
        check(program != 0) { "glCreateProgram failed" }
        GLES30.glAttachShader(program, vert)
        GLES30.glAttachShader(program, frag)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vert)
        GLES30.glDeleteShader(frag)
        if (status[0] == GLES30.GL_FALSE) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            error("Program link failed: $log")
        }
        return program
    }

    fun drainGlErrors(stage: String, onError: ((Int) -> Unit)? = null): Int {
        var count = 0
        while (true) {
            val err = GLES30.glGetError()
            if (err == GLES30.GL_NO_ERROR) break
            count++
            Log.e(TAG, "GL error 0x${err.toString(16)} at $stage")
            onError?.invoke(err)
        }
        return count
    }
}
