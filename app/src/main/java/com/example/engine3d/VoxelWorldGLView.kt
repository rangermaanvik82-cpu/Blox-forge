package com.example.engine3d

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.AvatarAccessory
import com.example.model.RoomPlayer
import com.example.model.SkyTheme
import com.example.model.UserProfile
import com.example.model.VoxelCoord
import com.example.model.VoxelWorldMap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CopyOnWriteArrayList
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class VoxelEngineMode { PLAY, STUDIO, AVATAR_PREVIEW }

data class ProjectedPlayerTag(
    val userId: String,
    val displayName: String,
    val screenX: Float,
    val screenY: Float,
    val score: Long
)

data class PlayerSnapshotForSync(
    val x: Float,
    val y: Float,
    val z: Float,
    val yaw: Float,
    val animState: String,
    val score: Long,
    val checkpoint: Long
)

class VoxelSceneController(
    val mode: VoxelEngineMode,
    initialWorld: VoxelWorldMap,
    var skyTheme: SkyTheme = SkyTheme.TWILIGHT
) {
    @Volatile var worldMap: VoxelWorldMap = initialWorld
    @Volatile var meshVersion: Int = 1
    @Volatile var joyX: Float = 0f
    @Volatile var joyY: Float = 0f
    @Volatile var jumpQueued: Boolean = false
    @Volatile var fireLaserQueued: Boolean = false
    @Volatile var buildFloorY: Int = 0
    @Volatile var localProfile: UserProfile = UserProfile()
    @Volatile var remotePlayers: List<RoomPlayer> = emptyList()
    @Volatile var localUid: String = ""

    // Studio Camera
    var studioYaw: Float = 38f
    var studioPitch: Float = 32f
    var studioDistance: Float = 22f
    var studioTargetX: Float = 0f
    var studioTargetY: Float = 1f
    var studioTargetZ: Float = 0f

    // Play Camera
    var playCamYaw: Float = 0f
    var playCamPitch: Float = 24f
    var playCamDist: Float = 8.5f

    // Runtime Play State
    val body = PlayerBodyState()
    val collectedCoins = mutableSetOf<VoxelCoord>()
    var spawnPoint: Triple<Float, Float, Float> = initialWorld.findSpawnPoint()
    var checkpointPoint: Triple<Float, Float, Float>? = null
    var localScore: Long = 0L
    var localCheckpointIdx: Long = 0L
    var goalReached: Boolean = false
    val laserBolts = CopyOnWriteArrayList<LaserBolt>()

    // Callbacks (always dispatched to main thread)
    var onStudioTap: ((RaycastHit) -> Unit)? = null
    var onSyncTick: ((PlayerSnapshotForSync) -> Unit)? = null
    var onGameEvent: ((String) -> Unit)? = null
    var onProjectedTags: ((List<ProjectedPlayerTag>) -> Unit)? = null

    init {
        resetPlayerToSpawn()
    }

    fun resetPlayerToSpawn() {
        spawnPoint = worldMap.findSpawnPoint()
        body.x = spawnPoint.first
        body.y = spawnPoint.second
        body.z = spawnPoint.third
        body.vx = 0f; body.vy = 0f; body.vz = 0f
        body.onGround = false
    }

    fun notifyWorldChanged(newMap: VoxelWorldMap, floorY: Int = buildFloorY) {
        worldMap = newMap
        buildFloorY = floorY
        meshVersion++
    }
}

private class VoxelGLRenderer(
    private val controller: VoxelSceneController
) : GLSurfaceView.Renderer {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var voxelProgram = 0
    private var skyProgram = 0

    private var uMvpMatrix = 0
    private var uLightDir = 0
    private var uGlowPulse = 0
    private var aPosition = 0
    private var aColor = 0
    private var aNormal = 0
    private var aGlow = 0

    private var skyPosHandle = 0
    private var skyColorHandle = 0

    private var meshData: VoxelMeshData? = null
    private var builtMeshVersion = -1
    private var builtFloorY = Int.MIN_VALUE
    private var builtCoinsCount = -1

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val invVpMatrix = FloatArray(16)
    private val avatarRenderer = BlockyAvatarRenderer()

    private var viewWidth = 1
    private var viewHeight = 1
    private var lastFrameNs = System.nanoTime()
    private var elapsedSec = 0f
    private var syncAccum = 0f
    private var tagAccum = 0f

    // Smoothed remote positions for interpolation
    private val smoothedRemote = HashMap<String, FloatArray>()

    @Volatile var pendingStudioTapX: Float = -1f
    @Volatile var pendingStudioTapY: Float = -1f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        voxelProgram = VoxelShader.compileVoxelProgram()
        skyProgram = VoxelShader.compileSkyProgram()

        uMvpMatrix = GLES20.glGetUniformLocation(voxelProgram, "uMvpMatrix")
        uLightDir = GLES20.glGetUniformLocation(voxelProgram, "uLightDir")
        uGlowPulse = GLES20.glGetUniformLocation(voxelProgram, "uGlowPulse")
        aPosition = GLES20.glGetAttribLocation(voxelProgram, "aPosition")
        aColor = GLES20.glGetAttribLocation(voxelProgram, "aColor")
        aNormal = GLES20.glGetAttribLocation(voxelProgram, "aNormal")
        aGlow = GLES20.glGetAttribLocation(voxelProgram, "aGlow")

        skyPosHandle = GLES20.glGetAttribLocation(skyProgram, "aPos")
        skyColorHandle = GLES20.glGetAttribLocation(skyProgram, "aColor")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewWidth, viewHeight)
        val ratio = viewWidth.toFloat() / viewHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, ratio, 0.2f, 180f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        elapsedSec += dt

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        drawSkyGradient()

        when (controller.mode) {
            VoxelEngineMode.PLAY -> updateAndDrawPlay(dt)
            VoxelEngineMode.STUDIO -> updateAndDrawStudio()
            VoxelEngineMode.AVATAR_PREVIEW -> drawAvatarPreview(dt)
        }
    }

    private fun drawSkyGradient() {
        val top = controller.skyTheme.topColorHex
        val bot = controller.skyTheme.horizonColorHex
        val tr = Color.red(top) / 255f; val tg = Color.green(top) / 255f; val tb = Color.blue(top) / 255f
        val br = Color.red(bot) / 255f; val bg = Color.green(bot) / 255f; val bb = Color.blue(bot) / 255f

        val quad = floatArrayOf(
            -1f, -1f, br, bg, bb,
             1f, -1f, br, bg, bb,
             1f,  1f, tr, tg, tb,
            -1f, -1f, br, bg, bb,
             1f,  1f, tr, tg, tb,
            -1f,  1f, tr, tg, tb
        )
        val buf = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(quad)
        buf.position(0)

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        buf.position(0)
        GLES20.glEnableVertexAttribArray(skyPosHandle)
        GLES20.glVertexAttribPointer(skyPosHandle, 2, GLES20.GL_FLOAT, false, 5 * 4, buf)
        buf.position(2)
        GLES20.glEnableVertexAttribArray(skyColorHandle)
        GLES20.glVertexAttribPointer(skyColorHandle, 3, GLES20.GL_FLOAT, false, 5 * 4, buf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun ensureMeshBuilt(showGrid: Boolean) {
        val ver = controller.meshVersion
        val fy = controller.buildFloorY
        val cc = controller.collectedCoins.size
        if (meshData == null || builtMeshVersion != ver || builtFloorY != fy || builtCoinsCount != cc) {
            meshData = VoxelMeshBuilder.buildMesh(
                world = controller.worldMap,
                hiddenCoins = controller.collectedCoins,
                showBuildGrid = showGrid,
                buildFloorY = fy
            )
            builtMeshVersion = ver
            builtFloorY = fy
            builtCoinsCount = cc
        }
    }

    private fun drawVoxelMesh() {
        val mesh = meshData ?: return
        if (mesh.vertexCount == 0) return

        GLES20.glUseProgram(voxelProgram)
        GLES20.glUniformMatrix4fv(uMvpMatrix, 1, false, vpMatrix, 0)
        GLES20.glUniform3f(uLightDir, 0.45f, 0.85f, 0.35f)
        GLES20.glUniform1f(uGlowPulse, (sin(elapsedSec * 3.5) * 0.5 + 0.5).toFloat())

        val stride = VoxelMeshBuilder.FLOATS_PER_VERTEX * 4
        val buf = mesh.buffer
        buf.position(0)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 3, GLES20.GL_FLOAT, false, stride, buf)

        buf.position(3)
        GLES20.glEnableVertexAttribArray(aColor)
        GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, stride, buf)

        buf.position(7)
        GLES20.glEnableVertexAttribArray(aNormal)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, buf)

        buf.position(10)
        GLES20.glEnableVertexAttribArray(aGlow)
        GLES20.glVertexAttribPointer(aGlow, 1, GLES20.GL_FLOAT, false, stride, buf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun updateAndDrawPlay(dt: Float) {
        val jump = controller.jumpQueued
        controller.jumpQueued = false

        val events = VoxelPhysics.stepPlayerPhysics(
            body = controller.body,
            world = controller.worldMap,
            joyX = controller.joyX,
            joyY = controller.joyY,
            cameraYawDeg = controller.playCamYaw,
            jumpRequested = jump,
            collectedCoins = controller.collectedCoins,
            dtRaw = dt
        )

        if (events.collectedCoin != null) {
            controller.collectedCoins.add(events.collectedCoin)
            controller.localScore += 10L
            mainHandler.post { controller.onGameEvent?.invoke("+10 Star Coin!") }
        }
        if (events.checkpointReached != null) {
            val cp = events.checkpointReached
            val newSpawn = Triple(cp.x + 0.5f, cp.y + 1.2f, cp.z + 0.5f)
            if (controller.checkpointPoint != newSpawn) {
                controller.checkpointPoint = newSpawn
                controller.localCheckpointIdx += 1L
                mainHandler.post { controller.onGameEvent?.invoke("Checkpoint Saved!") }
            }
        }
        if (events.hitLava) {
            val target = controller.checkpointPoint ?: controller.spawnPoint
            controller.body.x = target.first
            controller.body.y = target.second
            controller.body.z = target.third
            controller.body.vx = 0f; controller.body.vy = 0f; controller.body.vz = 0f
            mainHandler.post { controller.onGameEvent?.invoke("Respawned!") }
        }
        if (events.reachedGoal && !controller.goalReached) {
            controller.goalReached = true
            controller.localScore += 100L
            mainHandler.post { controller.onGameEvent?.invoke("Goal Reached! +100 pts") }
        }

        if (controller.fireLaserQueued) {
            controller.fireLaserQueued = false
            val yawRad = Math.toRadians(controller.body.yaw.toDouble())
            val dirX = sin(yawRad).toFloat()
            val dirZ = cos(yawRad).toFloat()
            controller.laserBolts.add(
                LaserBolt(
                    x = controller.body.x + dirX * 0.5f,
                    y = controller.body.y + 1.05f,
                    z = controller.body.z + dirZ * 0.5f,
                    vx = dirX * 22f,
                    vy = 0f,
                    vz = dirZ * 22f,
                    colorArgb = 0xFF22D3EE.toInt()
                )
            )
            controller.localScore += 5L
        }

        // Update laser bolts
        val expired = mutableListOf<LaserBolt>()
        for (bolt in controller.laserBolts) {
            bolt.x += bolt.vx * dt
            bolt.y += bolt.vy * dt
            bolt.z += bolt.vz * dt
            bolt.lifeRemaining -= dt
            if (bolt.lifeRemaining <= 0f) expired.add(bolt)
        }
        if (expired.isNotEmpty()) controller.laserBolts.removeAll(expired.toSet())

        // Third-person camera matrix
        val yawRad = Math.toRadians(controller.playCamYaw.toDouble())
        val pitchRad = Math.toRadians(controller.playCamPitch.toDouble())
        val lookX = controller.body.x
        val lookY = controller.body.y + 1.15f
        val lookZ = controller.body.z
        val camDist = controller.playCamDist
        val horizDist = camDist * cos(pitchRad).toFloat()
        val camX = lookX - sin(yawRad).toFloat() * horizDist
        val camY = lookY + sin(pitchRad).toFloat() * camDist
        val camZ = lookZ + cos(yawRad).toFloat() * horizDist

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        ensureMeshBuilt(showGrid = false)
        drawVoxelMesh()

        // Draw local avatar
        GLES20.glUseProgram(voxelProgram)
        GLES20.glUniform3f(uLightDir, 0.45f, 0.85f, 0.35f)
        GLES20.glUniform1f(uGlowPulse, (sin(elapsedSec * 3.5) * 0.5 + 0.5).toFloat())
        val prof = controller.localProfile
        avatarRenderer.drawAvatar(
            vpMatrix, uMvpMatrix, aPosition, aColor, aNormal, aGlow,
            controller.body.x, controller.body.y, controller.body.z,
            controller.body.yaw, controller.body.animTime, controller.body.isMoving,
            prof.headColor.toInt(), prof.torsoColor.toInt(), prof.legColor.toInt(),
            AvatarAccessory.fromId(prof.accessory)
        )

        // Draw remote multiplayer players & project nametags
        val projectedList = ArrayList<ProjectedPlayerTag>()
        for (rp in controller.remotePlayers) {
            if (rp.userId == controller.localUid) continue
            val smooth = smoothedRemote.getOrPut(rp.userId) {
                floatArrayOf(rp.posX.toFloat(), rp.posY.toFloat(), rp.posZ.toFloat(), rp.yaw.toFloat())
            }
            val lerp = (dt * 9f).coerceAtMost(1f)
            smooth[0] += (rp.posX.toFloat() - smooth[0]) * lerp
            smooth[1] += (rp.posY.toFloat() - smooth[1]) * lerp
            smooth[2] += (rp.posZ.toFloat() - smooth[2]) * lerp
            smooth[3] += (rp.yaw.toFloat() - smooth[3]) * lerp

            val moving = rp.animState == "walk"
            avatarRenderer.drawAvatar(
                vpMatrix, uMvpMatrix, aPosition, aColor, aNormal, aGlow,
                smooth[0], smooth[1], smooth[2], smooth[3],
                elapsedSec * 8f, moving,
                rp.headColor.toInt(), rp.torsoColor.toInt(), rp.legColor.toInt(),
                AvatarAccessory.fromId(rp.accessory)
            )

            // Project above head to screen space
            val worldPt = floatArrayOf(smooth[0], smooth[1] + 2.05f, smooth[2], 1f)
            val clipPt = FloatArray(4)
            Matrix.multiplyMV(clipPt, 0, vpMatrix, 0, worldPt, 0)
            if (clipPt[3] > 0.1f) {
                val ndcX = clipPt[0] / clipPt[3]
                val ndcY = clipPt[1] / clipPt[3]
                if (ndcX in -1.1f..1.1f && ndcY in -1.1f..1.1f) {
                    val sx = (ndcX * 0.5f + 0.5f) * viewWidth
                    val sy = (1f - (ndcY * 0.5f + 0.5f)) * viewHeight
                    projectedList.add(ProjectedPlayerTag(rp.userId, rp.displayName, sx, sy, rp.score))
                }
            }
        }

        // Draw Laser Bolts
        for (bolt in controller.laserBolts) {
            avatarRenderer.drawLaserBolt(vpMatrix, uMvpMatrix, aPosition, aColor, aNormal, aGlow, bolt)
        }

        tagAccum += dt
        if (tagAccum >= 0.045f) {
            tagAccum = 0f
            mainHandler.post { controller.onProjectedTags?.invoke(projectedList) }
        }

        syncAccum += dt
        if (syncAccum >= 0.22f) {
            syncAccum = 0f
            val anim = when {
                !controller.body.onGround -> "jump"
                controller.body.isMoving -> "walk"
                else -> "idle"
            }
            val snap = PlayerSnapshotForSync(
                x = controller.body.x,
                y = controller.body.y,
                z = controller.body.z,
                yaw = controller.body.yaw,
                animState = anim,
                score = controller.localScore,
                checkpoint = controller.localCheckpointIdx
            )
            mainHandler.post { controller.onSyncTick?.invoke(snap) }
        }
    }

    private fun updateAndDrawStudio() {
        val yawRad = Math.toRadians(controller.studioYaw.toDouble())
        val pitchRad = Math.toRadians(controller.studioPitch.toDouble())
        val d = controller.studioDistance
        val tx = controller.studioTargetX
        val ty = controller.studioTargetY
        val tz = controller.studioTargetZ

        val camX = tx + d * cos(pitchRad).toFloat() * sin(yawRad).toFloat()
        val camY = ty + d * sin(pitchRad).toFloat()
        val camZ = tz + d * cos(pitchRad).toFloat() * cos(yawRad).toFloat()

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, tx, ty, tz, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        ensureMeshBuilt(showGrid = true)
        drawVoxelMesh()

        val tapX = pendingStudioTapX
        val tapY = pendingStudioTapY
        if (tapX >= 0f && tapY >= 0f) {
            pendingStudioTapX = -1f
            pendingStudioTapY = -1f
            if (Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)) {
                val ndcX = (2f * tapX / viewWidth) - 1f
                val ndcY = 1f - (2f * tapY / viewHeight)
                val nearNdc = floatArrayOf(ndcX, ndcY, -1f, 1f)
                val farNdc = floatArrayOf(ndcX, ndcY, 1f, 1f)
                val nearWorld = FloatArray(4)
                val farWorld = FloatArray(4)
                Matrix.multiplyMV(nearWorld, 0, invVpMatrix, 0, nearNdc, 0)
                Matrix.multiplyMV(farWorld, 0, invVpMatrix, 0, farNdc, 0)
                if (abs(nearWorld[3]) > 1e-5f && abs(farWorld[3]) > 1e-5f) {
                    val ox = nearWorld[0] / nearWorld[3]
                    val oy = nearWorld[1] / nearWorld[3]
                    val oz = nearWorld[2] / nearWorld[3]
                    val fx = farWorld[0] / farWorld[3]
                    val fy = farWorld[1] / farWorld[3]
                    val fz = farWorld[2] / farWorld[3]
                    val hit = VoxelPhysics.raycastVoxelGrid(
                        world = controller.worldMap,
                        ox = ox, oy = oy, oz = oz,
                        dx = fx - ox, dy = fy - oy, dz = fz - oz,
                        maxDist = 80f,
                        buildFloorY = controller.buildFloorY
                    )
                    if (hit != null) {
                        mainHandler.post { controller.onStudioTap?.invoke(hit) }
                    }
                }
            }
        }
    }

    private fun drawAvatarPreview(dt: Float) {
        controller.studioYaw = (controller.studioYaw + dt * 38f) % 360f
        val yawRad = Math.toRadians(controller.studioYaw.toDouble())
        val camDist = 3.2f
        val camX = sin(yawRad).toFloat() * camDist
        val camZ = cos(yawRad).toFloat() * camDist
        Matrix.setLookAtM(viewMatrix, 0, camX, 1.35f, camZ, 0f, 0.9f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(voxelProgram)
        GLES20.glUniform3f(uLightDir, 0.45f, 0.85f, 0.35f)
        GLES20.glUniform1f(uGlowPulse, (sin(elapsedSec * 3.5) * 0.5 + 0.5).toFloat())

        val prof = controller.localProfile
        avatarRenderer.drawAvatar(
            vpMatrix, uMvpMatrix, aPosition, aColor, aNormal, aGlow,
            0f, 0f, 0f, 0f, elapsedSec * 4f, true,
            prof.headColor.toInt(), prof.torsoColor.toInt(), prof.legColor.toInt(),
            AvatarAccessory.fromId(prof.accessory)
        )
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
fun VoxelWorldGLView(
    controller: VoxelSceneController,
    modifier: Modifier = Modifier
) {
    val renderer = remember(controller) { VoxelGLRenderer(controller) }
    val glViewHolder = remember { arrayOfNulls<GLSurfaceView>(1) }

    DisposableEffect(Unit) {
        onDispose {
            glViewHolder[0]?.onPause()
        }
    }

    AndroidView(
        factory = { ctx: Context ->
            var lastX = 0f
            var lastY = 0f
            var downX = 0f
            var downY = 0f
            var pointerDist = 0f
            var moved = false

            object : GLSurfaceView(ctx) {
                init {
                    setEGLContextClientVersion(2)
                    setRenderer(renderer)
                    renderMode = RENDERMODE_CONTINUOUSLY
                }

                override fun onTouchEvent(event: MotionEvent): Boolean {
                    when (controller.mode) {
                        VoxelEngineMode.PLAY -> {
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    lastX = event.x; lastY = event.y
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val dx = event.x - lastX
                                    val dy = event.y - lastY
                                    lastX = event.x; lastY = event.y
                                    controller.playCamYaw = (controller.playCamYaw + dx * 0.35f) % 360f
                                    controller.playCamPitch = (controller.playCamPitch + dy * 0.25f).coerceIn(8f, 70f)
                                }
                            }
                            return true
                        }
                        VoxelEngineMode.STUDIO -> {
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    downX = event.x; downY = event.y
                                    lastX = event.x; lastY = event.y
                                    moved = false
                                }
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    if (event.pointerCount >= 2) {
                                        val dx = event.getX(0) - event.getX(1)
                                        val dy = event.getY(0) - event.getY(1)
                                        pointerDist = sqrt(dx * dx + dy * dy)
                                        moved = true
                                    }
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (event.pointerCount >= 2) {
                                        val dx = event.getX(0) - event.getX(1)
                                        val dy = event.getY(0) - event.getY(1)
                                        val newDist = sqrt(dx * dx + dy * dy)
                                        if (pointerDist > 1f) {
                                            val delta = (pointerDist - newDist) * 0.04f
                                            controller.studioDistance = (controller.studioDistance + delta).coerceIn(6f, 45f)
                                        }
                                        pointerDist = newDist
                                        moved = true
                                    } else {
                                        val dx = event.x - lastX
                                        val dy = event.y - lastY
                                        lastX = event.x; lastY = event.y
                                        if (abs(event.x - downX) > 14f || abs(event.y - downY) > 14f) {
                                            moved = true
                                        }
                                        if (moved) {
                                            controller.studioYaw = (controller.studioYaw - dx * 0.38f) % 360f
                                            controller.studioPitch = (controller.studioPitch + dy * 0.30f).coerceIn(8f, 82f)
                                        }
                                    }
                                }
                                MotionEvent.ACTION_UP -> {
                                    if (!moved && event.pointerCount == 1) {
                                        renderer.pendingStudioTapX = event.x
                                        renderer.pendingStudioTapY = event.y
                                    }
                                }
                            }
                            return true
                        }
                        VoxelEngineMode.AVATAR_PREVIEW -> return false
                    }
                }
            }.also { glViewHolder[0] = it }
        },
        modifier = modifier
    )
}
