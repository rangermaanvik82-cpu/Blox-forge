package com.example.engine3d

import com.example.model.BlockType
import com.example.model.VoxelCoord
import com.example.model.VoxelWorldMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class PlayerBodyState(
    var x: Float = 0.5f,
    var y: Float = 3.0f,
    var z: Float = 0.5f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var yaw: Float = 0f,
    var onGround: Boolean = false,
    var animTime: Float = 0f,
    var isMoving: Boolean = false
)

data class LaserBolt(
    var x: Float,
    var y: Float,
    var z: Float,
    val vx: Float,
    val vy: Float,
    val vz: Float,
    val colorArgb: Int,
    var lifeRemaining: Float = 1.4f
)

data class RaycastHit(
    val blockX: Int,
    val blockY: Int,
    val blockZ: Int,
    val normalX: Int,
    val normalY: Int,
    val normalZ: Int,
    val hitExistingBlock: Boolean
)

data class PhysicsEvents(
    val collectedCoin: VoxelCoord? = null,
    val checkpointReached: VoxelCoord? = null,
    val hitLava: Boolean = false,
    val hitBouncePad: Boolean = false,
    val reachedGoal: Boolean = false
)

object VoxelPhysics {
    private const val GRAVITY = -25f
    private const val MOVE_SPEED = 7.4f
    private const val JUMP_VELOCITY = 9.8f
    private const val BOUNCE_VELOCITY = 16.2f
    private const val HALF_W = 0.28f
    private const val HEIGHT = 1.65f

    fun stepPlayerPhysics(
        body: PlayerBodyState,
        world: VoxelWorldMap,
        joyX: Float,
        joyY: Float,
        cameraYawDeg: Float,
        jumpRequested: Boolean,
        collectedCoins: Set<VoxelCoord>,
        dtRaw: Float
    ): PhysicsEvents {
        val dt = dtRaw.coerceIn(0.001f, 0.045f)

        // Camera forward/right in XZ plane
        val yawRad = Math.toRadians(cameraYawDeg.toDouble())
        val forwardX = sin(yawRad).toFloat()
        val forwardZ = -cos(yawRad).toFloat()
        val rightX = cos(yawRad).toFloat()
        val rightZ = sin(yawRad).toFloat()

        // joyY: positive = up on stick (forward), joyX: positive = right
        val wishX = rightX * joyX + forwardX * joyY
        val wishZ = rightZ * joyX + forwardZ * joyY
        val wishLen = sqrt(wishX * wishX + wishZ * wishZ)

        if (wishLen > 0.08f) {
            val nx = wishX / wishLen
            val nz = wishZ / wishLen
            val speedFactor = wishLen.coerceAtMost(1f)
            body.vx = nx * MOVE_SPEED * speedFactor
            body.vz = nz * MOVE_SPEED * speedFactor
            body.yaw = Math.toDegrees(kotlin.math.atan2(nx.toDouble(), nz.toDouble())).toFloat()
            body.isMoving = true
            body.animTime += dt * 9f * speedFactor
        } else {
            body.vx *= 0.72f
            body.vz *= 0.72f
            if (abs(body.vx) < 0.05f) body.vx = 0f
            if (abs(body.vz) < 0.05f) body.vz = 0f
            body.isMoving = false
        }

        if (jumpRequested && body.onGround) {
            body.vy = JUMP_VELOCITY
            body.onGround = false
        }

        body.vy = (body.vy + GRAVITY * dt).coerceAtLeast(-26f)

        // X axis
        val nextX = body.x + body.vx * dt
        if (!collides(world, nextX, body.y, body.z)) {
            body.x = nextX
        } else if (body.onGround && !collides(world, nextX, body.y + 1.05f, body.z) && !collides(world, body.x, body.y + 1.05f, body.z)) {
            // Gentle 1-block auto step-up
            body.x = nextX
            body.y += 1.02f
        } else {
            body.vx = 0f
        }

        // Z axis
        val nextZ = body.z + body.vz * dt
        if (!collides(world, body.x, body.y, nextZ)) {
            body.z = nextZ
        } else if (body.onGround && !collides(world, body.x, body.y + 1.05f, nextZ) && !collides(world, body.x, body.y + 1.05f, body.z)) {
            body.z = nextZ
            body.y += 1.02f
        } else {
            body.vz = 0f
        }

        // Y axis
        val nextY = body.y + body.vy * dt
        if (!collides(world, body.x, nextY, body.z)) {
            body.y = nextY
            body.onGround = false
        } else {
            if (body.vy < 0f) {
                body.y = floor(nextY.toDouble()).toFloat() + 1.001f
                // Adjust if colliding slightly below
                while (collides(world, body.x, body.y, body.z) && body.y < 40f) {
                    body.y += 0.1f
                }
                body.onGround = true
            }
            body.vy = 0f
        }

        // Interactive trigger checks
        var collectedCoin: VoxelCoord? = null
        var checkpointReached: VoxelCoord? = null
        var hitLava = false
        var hitBounce = false
        var reachedGoal = false

        val feetBx = floor(body.x.toDouble()).toInt()
        val feetBy = floor((body.y - 0.12f).toDouble()).toInt()
        val feetBz = floor(body.z.toDouble()).toInt()
        val standingBlock = world.get(feetBx, feetBy, feetBz)
        when (standingBlock) {
            BlockType.JUMP_PAD -> {
                body.vy = BOUNCE_VELOCITY
                body.onGround = false
                hitBounce = true
            }
            BlockType.CHECKPOINT -> {
                checkpointReached = VoxelCoord(feetBx, feetBy, feetBz)
            }
            BlockType.LAVA -> {
                hitLava = true
            }
            else -> Unit
        }

        // Body volume scan for non-solid triggers (Coin, Lava, Portal)
        val minBx = floor((body.x - HALF_W).toDouble()).toInt()
        val maxBx = floor((body.x + HALF_W).toDouble()).toInt()
        val minBy = floor(body.y.toDouble()).toInt()
        val maxBy = floor((body.y + HEIGHT).toDouble()).toInt()
        val minBz = floor((body.z - HALF_W).toDouble()).toInt()
        val maxBz = floor((body.z + HALF_W).toDouble()).toInt()

        for (bx in minBx..maxBx) {
            for (by in minBy..maxBy) {
                for (bz in minBz..maxBz) {
                    when (world.get(bx, by, bz)) {
                        BlockType.COIN -> {
                            val c = VoxelCoord(bx, by, bz)
                            if (c !in collectedCoins) collectedCoin = c
                        }
                        BlockType.LAVA -> hitLava = true
                        BlockType.GOAL_PORTAL -> reachedGoal = true
                        else -> Unit
                    }
                }
            }
        }

        if (body.y < -14f) {
            hitLava = true
        }

        return PhysicsEvents(
            collectedCoin = collectedCoin,
            checkpointReached = checkpointReached,
            hitLava = hitLava,
            hitBouncePad = hitBounce,
            reachedGoal = reachedGoal
        )
    }

    private fun collides(world: VoxelWorldMap, cx: Float, cy: Float, cz: Float): Boolean {
        val minBx = floor((cx - HALF_W).toDouble()).toInt()
        val maxBx = floor((cx + HALF_W).toDouble()).toInt()
        val minBy = floor(cy.toDouble()).toInt()
        val maxBy = floor((cy + HEIGHT).toDouble()).toInt()
        val minBz = floor((cz - HALF_W).toDouble()).toInt()
        val maxBz = floor((cz + HALF_W).toDouble()).toInt()

        for (bx in minBx..maxBx) {
            for (by in minBy..maxBy) {
                for (bz in minBz..maxBz) {
                    if (world.get(bx, by, bz).isSolid) return true
                }
            }
        }
        return false
    }

    fun raycastVoxelGrid(
        world: VoxelWorldMap,
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        maxDist: Float = 64f,
        buildFloorY: Int = 0
    ): RaycastHit? {
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-5f) return null
        val rx = dx / len
        val ry = dy / len
        val rz = dz / len

        var x = floor(ox.toDouble()).toInt()
        var y = floor(oy.toDouble()).toInt()
        var z = floor(oz.toDouble()).toInt()

        val stepX = if (rx >= 0f) 1 else -1
        val stepY = if (ry >= 0f) 1 else -1
        val stepZ = if (rz >= 0f) 1 else -1

        val tDeltaX = if (abs(rx) > 1e-6f) abs(1f / rx) else 1e9f
        val tDeltaY = if (abs(ry) > 1e-6f) abs(1f / ry) else 1e9f
        val tDeltaZ = if (abs(rz) > 1e-6f) abs(1f / rz) else 1e9f

        var tMaxX = if (abs(rx) > 1e-6f) {
            ((if (rx > 0f) x + 1f else x.toFloat()) - ox) / rx
        } else 1e9f
        var tMaxY = if (abs(ry) > 1e-6f) {
            ((if (ry > 0f) y + 1f else y.toFloat()) - oy) / ry
        } else 1e9f
        var tMaxZ = if (abs(rz) > 1e-6f) {
            ((if (rz > 0f) z + 1f else z.toFloat()) - oz) / rz
        } else 1e9f

        var nx = 0
        var ny = 1
        var nz = 0
        var dist = 0f

        while (dist <= maxDist) {
            if (world.get(x, y, z) != BlockType.AIR && dist > 0.1f) {
                return RaycastHit(x, y, z, nx, ny, nz, hitExistingBlock = true)
            }
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                dist = tMaxX
                tMaxX += tDeltaX
                x += stepX
                nx = -stepX; ny = 0; nz = 0
            } else if (tMaxY < tMaxZ) {
                dist = tMaxY
                tMaxY += tDeltaY
                y += stepY
                nx = 0; ny = -stepY; nz = 0
            } else {
                dist = tMaxZ
                tMaxZ += tDeltaZ
                z += stepZ
                nx = 0; ny = 0; nz = -stepZ
            }
        }

        // Fallback: intersect build floor plane y = buildFloorY
        if (abs(ry) > 1e-4f) {
            val tPlane = (buildFloorY.toFloat() - oy) / ry
            if (tPlane in 0.5f..maxDist) {
                val hx = floor((ox + rx * tPlane).toDouble()).toInt()
                val hz = floor((oz + rz * tPlane).toDouble()).toInt()
                if (hx in -32..31 && hz in -32..31) {
                    return RaycastHit(hx, buildFloorY - 1, hz, 0, 1, 0, hitExistingBlock = false)
                }
            }
        }
        return null
    }
}
