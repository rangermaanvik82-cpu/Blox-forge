package com.example.engine3d

import android.graphics.Color
import android.opengl.GLES20
import android.opengl.Matrix
import com.example.model.AvatarAccessory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.sin

class BlockyAvatarRenderer {
    // Unit cube centered at origin (-0.5..0.5) with normals, 36 vertices, 6 floats/vertex (x, y, z, nx, ny, nz)
    private val cubeBuffer: FloatBuffer
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    init {
        val v = floatArrayOf(
            // Top
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f,  0.5f, 0.5f, 0.5f, 0f, 1f, 0f,  0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f,  0.5f, 0.5f, -0.5f, 0f, 1f, 0f, -0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            // Bottom
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,  0.5f, -0.5f, -0.5f, 0f, -1f, 0f,  0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,  0.5f, -0.5f, 0.5f, 0f, -1f, 0f, -0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            // Front (+Z)
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,  0.5f, -0.5f, 0.5f, 0f, 0f, 1f,  0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,  0.5f, 0.5f, 0.5f, 0f, 0f, 1f, -0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            // Back (-Z)
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, -0.5f, -0.5f, -0.5f, 0f, 0f, -1f, -0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, -0.5f, 0.5f, -0.5f, 0f, 0f, -1f,  0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            // Right (+X)
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f,  0.5f, -0.5f, -0.5f, 1f, 0f, 0f,  0.5f, 0.5f, -0.5f, 1f, 0f, 0f,
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f,  0.5f, 0.5f, -0.5f, 1f, 0f, 0f,  0.5f, 0.5f, 0.5f, 1f, 0f, 0f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, -0.5f, -0.5f, 0.5f, -1f, 0f, 0f, -0.5f, 0.5f, 0.5f, -1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, -0.5f, 0.5f, 0.5f, -1f, 0f, 0f, -0.5f, 0.5f, -0.5f, -1f, 0f, 0f
        )
        cubeBuffer = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        cubeBuffer.put(v)
        cubeBuffer.position(0)
    }

    fun drawAvatar(
        vpMatrix: FloatArray,
        mvpHandle: Int,
        posHandle: Int,
        colorHandle: Int,
        normalHandle: Int,
        glowHandle: Int,
        x: Float,
        y: Float,
        z: Float,
        yawDeg: Float,
        animPhase: Float,
        isMoving: Boolean,
        headColor: Int,
        torsoColor: Int,
        legColor: Int,
        accessory: AvatarAccessory
    ) {
        val swing = if (isMoving) sin(animPhase.toDouble()).toFloat() * 34f else 0f

        // Legs (y: 0.0..0.6)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, -0.14f, 0.30f, 0f, 0.24f, 0.60f, 0.24f, swing, legColor, 0f)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, 0.14f, 0.30f, 0f, 0.24f, 0.60f, 0.24f, -swing, legColor, 0f)

        // Torso (y: 0.6..1.2)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, 0f, 0.90f, 0f, 0.52f, 0.60f, 0.28f, 0f, torsoColor, 0f)

        // Arms
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, -0.38f, 0.90f, 0f, 0.20f, 0.56f, 0.22f, -swing, headColor, 0f)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, 0.38f, 0.90f, 0f, 0.20f, 0.56f, 0.22f, swing, headColor, 0f)

        // Head (y: 1.2..1.62)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, 0f, 1.42f, 0f, 0.42f, 0.40f, 0.42f, 0f, headColor, 0f)

        // Eyes (dark blocks on +Z face of head)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, -0.09f, 1.45f, 0.21f, 0.07f, 0.08f, 0.04f, 0f, 0xFF0F172A.toInt(), 0f)
        drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            x, y, z, yawDeg, 0.09f, 1.45f, 0.21f, 0.07f, 0.08f, 0.04f, 0f, 0xFF0F172A.toInt(), 0f)

        // Accessories
        when (accessory) {
            AvatarAccessory.VISOR -> {
                drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
                    x, y, z, yawDeg, 0f, 1.46f, 0.22f, 0.38f, 0.12f, 0.08f, 0f, 0xFF22D3EE.toInt(), 1f)
            }
            AvatarAccessory.CROWN -> {
                drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
                    x, y, z, yawDeg, 0f, 1.68f, 0f, 0.44f, 0.14f, 0.44f, 0f, 0xFFF59E0B.toInt(), 1f)
            }
            AvatarAccessory.JETPACK -> {
                drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
                    x, y, z, yawDeg, -0.13f, 0.92f, -0.22f, 0.16f, 0.44f, 0.16f, 0f, 0xFF64748B.toInt(), 0f)
                drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
                    x, y, z, yawDeg, 0.13f, 0.92f, -0.22f, 0.16f, 0.44f, 0.16f, 0f, 0xFF64748B.toInt(), 0f)
                drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
                    x, y, z, yawDeg, 0f, 0.72f, -0.22f, 0.30f, 0.10f, 0.12f, 0f, 0xFF38BDF8.toInt(), 1f)
            }
            AvatarAccessory.HALO -> {
                drawLimb(vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
                    x, y, z, yawDeg, 0f, 1.78f, 0f, 0.48f, 0.06f, 0.48f, 0f, 0xFFA855F7.toInt(), 1f)
            }
            AvatarAccessory.NONE -> Unit
        }
    }

    fun drawLaserBolt(
        vpMatrix: FloatArray,
        mvpHandle: Int,
        posHandle: Int,
        colorHandle: Int,
        normalHandle: Int,
        glowHandle: Int,
        bolt: LaserBolt
    ) {
        drawLimb(
            vpMatrix, mvpHandle, posHandle, colorHandle, normalHandle, glowHandle,
            bolt.x, bolt.y, bolt.z, 0f, 0f, 0f, 0f, 0.22f, 0.22f, 0.22f, 0f, bolt.colorArgb, 1f
        )
    }

    private fun drawLimb(
        vpMatrix: FloatArray,
        mvpHandle: Int,
        posHandle: Int,
        colorHandle: Int,
        normalHandle: Int,
        glowHandle: Int,
        wx: Float,
        wy: Float,
        wz: Float,
        yawDeg: Float,
        ox: Float,
        oy: Float,
        oz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        swingXDeg: Float,
        argb: Int,
        glow: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, wx, wy, wz)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, ox, oy, oz)
        if (swingXDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, swingXDeg, 1f, 0f, 0f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)

        val stride = 6 * 4
        cubeBuffer.position(0)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, stride, cubeBuffer)

        cubeBuffer.position(3)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, stride, cubeBuffer)

        GLES20.glDisableVertexAttribArray(colorHandle)
        GLES20.glVertexAttrib4f(
            colorHandle,
            Color.red(argb) / 255f,
            Color.green(argb) / 255f,
            Color.blue(argb) / 255f,
            1f
        )

        GLES20.glDisableVertexAttribArray(glowHandle)
        GLES20.glVertexAttrib1f(glowHandle, glow)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }
}
