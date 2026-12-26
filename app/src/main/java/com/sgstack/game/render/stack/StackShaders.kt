package com.sgstack.game.render.stack

import android.opengl.GLES20

/**
 * OpenGL ES 2.0 写实精灵堆叠着色器：
 * - 支持 GL_LINEAR 平滑高清贴图采样（彻底告别像素锯齿）
 * - 支持按切片层高 (vHeight) 模拟柔和日光环境光遮蔽与顶面暖光高光
 * - 支持叠加颜色与透明度（地面投影、领地边框、发光行军路线）
 */
object StackShaders {
    const val VERTEX_SHADER = """
        uniform mat4 uProjection;
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        attribute vec4 aColor;
        attribute float aHeightRatio;
        varying vec2 vTexCoord;
        varying vec4 vColor;
        varying float vHeightRatio;
        void main() {
            gl_Position = uProjection * vec4(aPosition, 0.0, 1.0);
            vTexCoord = aTexCoord;
            vColor = aColor;
            vHeightRatio = aHeightRatio;
        }
    """

    const val FRAGMENT_SHADER = """
        precision mediump float;
        uniform sampler2D uTexture;
        uniform vec3 uSunTint;
        varying vec2 vTexCoord;
        varying vec4 vColor;
        varying float vHeightRatio;
        void main() {
            vec4 tex = texture2D(uTexture, vTexCoord);
            if (tex.a < 0.02) discard;
            // 柔和日光层高光影：底层温润环境阴影，高层迎接暖阳高光
            float ao = mix(0.80, 1.08, vHeightRatio);
            vec3 lit = tex.rgb * vColor.rgb * uSunTint * ao;
            gl_FragColor = vec4(lit, tex.a * vColor.a);
        }
    """

    fun compileProgram(): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw RuntimeException("着色器链接失败: $log")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("着色器编译失败: $log")
        }
        return shader
    }
}
