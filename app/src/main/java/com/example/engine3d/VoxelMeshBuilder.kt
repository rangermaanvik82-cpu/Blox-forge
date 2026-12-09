package com.example.engine3d

import android.graphics.Color
import com.example.model.BlockType
import com.example.model.VoxelCoord
import com.example.model.VoxelWorldMap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

data class VoxelMeshData(
    val buffer: FloatBuffer,
    val vertexCount: Int
)

object VoxelMeshBuilder {
    // Stride = 11 floats: x, y, z, r, g, b, a, nx, ny, nz, glow
    const val FLOATS_PER_VERTEX = 11

    fun buildMesh(
        world: VoxelWorldMap,
        hiddenCoins: Set<VoxelCoord> = emptySet(),
        showBuildGrid: Boolean = false,
        buildFloorY: Int = 0
    ): VoxelMeshData {
        val entries = world.entries()
        val floats = ArrayList<Float>(entries.size * 36 * FLOATS_PER_VERTEX / 2)

        for (entry in entries) {
            val type = entry.type
            if (type == BlockType.AIR) continue
            if (type == BlockType.COIN && VoxelCoord(entry.x, entry.y, entry.z) in hiddenCoins) continue

            val fx = entry.x.toFloat()
            val fy = entry.y.toFloat()
            val fz = entry.z.toFloat()

            val r = Color.red(type.argb) / 255f
            val g = Color.green(type.argb) / 255f
            val b = Color.blue(type.argb) / 255f
            val a = Color.alpha(type.argb) / 255f
            val glow = if (type.isGlowing) 1f else 0f

            when (type) {
                BlockType.COIN -> {
                    addBox(floats, fx + 0.25f, fy + 0.25f, fz + 0.25f, fx + 0.75f, fy + 0.75f, fz + 0.75f, r, g, b, a, 1f)
                }
                BlockType.GOAL_PORTAL -> {
                    addBox(floats, fx + 0.15f, fy, fz + 0.15f, fx + 0.85f, fy + 1.6f, fz + 0.85f, r, g, b, 0.88f, 1f)
                }
                BlockType.LAVA -> {
                    addBox(floats, fx, fy, fz, fx + 1f, fy + 0.82f, fz + 1f, r, g, b, a, 1f)
                }
                else -> {
                    // Culled solid/translucent cube
                    val x0 = fx; val y0 = fy; val z0 = fz
                    val x1 = fx + 1f; val y1 = fy + 1f; val z1 = fz + 1f
                    // Top (+Y)
                    if (shouldEmitFace(world.get(entry.x, entry.y + 1, entry.z), type)) {
                        // Grass gets greener top, dirt sides; Jump pad gets bright purple top
                        val tr = if (type == BlockType.GRASS) 0.20f else r
                        val tg = if (type == BlockType.GRASS) 0.88f else g
                        val tb = if (type == BlockType.GRASS) 0.42f else b
                        addQuad(floats, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, tr, tg, tb, a, 0f, 1f, 0f, glow)
                    }
                    // Bottom (-Y)
                    if (shouldEmitFace(world.get(entry.x, entry.y - 1, entry.z), type)) {
                        addQuad(floats, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.8f, g * 0.8f, b * 0.8f, a, 0f, -1f, 0f, glow)
                    }
                    // Front (+Z)
                    if (shouldEmitFace(world.get(entry.x, entry.y, entry.z + 1), type)) {
                        addQuad(floats, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0f, 0f, 1f, glow)
                    }
                    // Back (-Z)
                    if (shouldEmitFace(world.get(entry.x, entry.y, entry.z - 1), type)) {
                        addQuad(floats, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a, 0f, 0f, -1f, glow)
                    }
                    // Right (+X)
                    if (shouldEmitFace(world.get(entry.x + 1, entry.y, entry.z), type)) {
                        addQuad(floats, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a, 1f, 0f, 0f, glow)
                    }
                    // Left (-X)
                    if (shouldEmitFace(world.get(entry.x - 1, entry.y, entry.z), type)) {
                        addQuad(floats, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, -1f, 0f, 0f, glow)
                    }
                }
            }
        }

        if (showBuildGrid) {
            val gy = buildFloorY.toFloat() + 0.01f
            for (i in -10..10) {
                // Thin wireframe-like quad strips along X and Z
                addQuad(floats, -10f, gy, i - 0.03f, 10f, gy, i - 0.03f, 10f, gy, i + 0.03f, -10f, gy, i + 0.03f, 0.22f, 0.74f, 0.97f, 0.35f, 0f, 1f, 0f, 1f)
                addQuad(floats, i - 0.03f, gy, -10f, i + 0.03f, gy, -10f, i + 0.03f, gy, 10f, i - 0.03f, gy, 10f, 0.22f, 0.74f, 0.97f, 0.35f, 0f, 1f, 0f, 1f)
            }
        }

        val arr = FloatArray(floats.size)
        for (i in floats.indices) arr[i] = floats[i]
        val bb = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(arr)
        fb.position(0)
        return VoxelMeshData(fb, arr.size / FLOATS_PER_VERTEX)
    }

    private fun shouldEmitFace(neighbor: BlockType, self: BlockType): Boolean {
        if (neighbor == BlockType.AIR) return true
        if (!neighbor.isSolid) return true
        if (neighbor.isTranslucent && self != neighbor) return true
        return false
    }

    private fun addBox(
        out: MutableList<Float>,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        r: Float, g: Float, b: Float, a: Float, glow: Float
    ) {
        addQuad(out, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a, 0f, 1f, 0f, glow)
        addQuad(out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a, 0f, -1f, 0f, glow)
        addQuad(out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0f, 0f, 1f, glow)
        addQuad(out, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a, 0f, 0f, -1f, glow)
        addQuad(out, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a, 1f, 0f, 0f, glow)
        addQuad(out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, -1f, 0f, 0f, glow)
    }

    private fun addQuad(
        out: MutableList<Float>,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float, a: Float,
        nx: Float, ny: Float, nz: Float, glow: Float
    ) {
        pushVert(out, x0, y0, z0, r, g, b, a, nx, ny, nz, glow)
        pushVert(out, x1, y1, z1, r, g, b, a, nx, ny, nz, glow)
        pushVert(out, x2, y2, z2, r, g, b, a, nx, ny, nz, glow)

        pushVert(out, x0, y0, z0, r, g, b, a, nx, ny, nz, glow)
        pushVert(out, x2, y2, z2, r, g, b, a, nx, ny, nz, glow)
        pushVert(out, x3, y3, z3, r, g, b, a, nx, ny, nz, glow)
    }

    private fun pushVert(
        out: MutableList<Float>,
        x: Float, y: Float, z: Float,
        r: Float, g: Float, b: Float, a: Float,
        nx: Float, ny: Float, nz: Float, glow: Float
    ) {
        out.add(x); out.add(y); out.add(z)
        out.add(r); out.add(g); out.add(b); out.add(a)
        out.add(nx); out.add(ny); out.add(nz); out.add(glow)
    }
}
