package com.example.engine3d

import android.opengl.GLES20

object VoxelShader {

    private const val VERTEX_SHADER = """
        uniform mat4 uMvpMatrix;
        attribute vec3 aPosition;
        attribute vec4 aColor;
        attribute vec3 aNormal;
        attribute float aGlow;
        varying vec4 vColor;
        varying vec3 vNormal;
        varying float vGlow;
        void main() {
            vColor = aColor;
            vNormal = aNormal;
            vGlow = aGlow;
            gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
        }
    """

    private const val FRAGMENT_SHADER = """
        precision mediump float;
        uniform vec3 uLightDir;
        uniform float uGlowPulse;
        varying vec4 vColor;
        varying vec3 vNormal;
        varying float vGlow;
        void main() {
            vec3 n = normalize(vNormal);
            float diff = max(dot(n, normalize(uLightDir)), 0.0);
            float topBoost = max(n.y, 0.0) * 0.16;
            float shade = mix(0.55 + diff * 0.42 + topBoost, 0.92 + uGlowPulse * 0.18, vGlow);
            vec3 lit = min(vColor.rgb * shade, vec3(1.0));
            gl_FragColor = vec4(lit, vColor.a);
        }
    """

    private const val SKY_VERTEX_SHADER = """
        attribute vec2 aPos;
        attribute vec3 aColor;
        varying vec3 vColor;
        void main() {
            vColor = aColor;
            gl_Position = vec4(aPos, 0.999, 1.0);
        }
    """

    private const val SKY_FRAGMENT_SHADER = """
        precision mediump float;
        varying vec3 vColor;
        void main() {
            gl_FragColor = vec4(vColor, 1.0);
        }
    """

    fun compileVoxelProgram(): Int = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    fun compileSkyProgram(): Int = linkProgram(SKY_VERTEX_SHADER, SKY_FRAGMENT_SHADER)

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun linkProgram(vs: String, fs: String): Int {
        val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, v)
        GLES20.glAttachShader(program, f)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        return program
    }
}
