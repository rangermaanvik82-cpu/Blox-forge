package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine3d.ProjectedPlayerTag
import com.example.engine3d.VoxelEngineMode
import com.example.engine3d.VoxelSceneController
import com.example.engine3d.VoxelWorldGLView
import com.example.model.BlockType
import com.example.model.RoomMessage
import com.example.model.RoomPlayer
import com.example.model.UserProfile
import com.example.ui.theme.CoralHazard
import com.example.ui.theme.EmeraldPlay
import com.example.ui.theme.ForgeAmber
import com.example.ui.theme.NeonCyan
import com.example.viewmodel.LoadedPlayWorld
import com.example.viewmodel.PlayViewModel
import com.example.viewmodel.UiState
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayGameScreen(
    viewModel: PlayViewModel,
    profile: UserProfile,
    onExitMatch: () -> Unit
) {
    val worldState by viewModel.worldState.collectAsStateWithLifecycle()
    val room by viewModel.roomState.collectAsStateWithLifecycle()
    val players by viewModel.playersState.collectAsStateWithLifecycle()
    val messages by viewModel.messagesState.collectAsStateWithLifecycle()

    val exitSafely = {
        viewModel.leaveRoomGracefully(onExitMatch)
    }
    BackHandler { exitSafely() }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val w = worldState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(12.dp))
                    Text("Loading 3D Voxel World...", style = MaterialTheme.typography.titleMedium)
                }
            }
            is UiState.Error -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(w.message, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = exitSafely) { Text("Return to Hub") }
                }
            }
            is UiState.Success -> {
                PlayGameActiveHud(
                    loadedWorld = w.data,
                    roomCode = room?.roomCode ?: viewModel.roomId.removePrefix("room_"),
                    maxPlayers = room?.maxPlayers?.toInt() ?: 12,
                    players = players,
                    messages = messages,
                    profile = profile,
                    viewModel = viewModel,
                    onExit = exitSafely
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayGameActiveHud(
    loadedWorld: LoadedPlayWorld,
    roomCode: String,
    maxPlayers: Int,
    players: List<RoomPlayer>,
    messages: List<RoomMessage>,
    profile: UserProfile,
    viewModel: PlayViewModel,
    onExit: () -> Unit
) {
    val controller = remember(loadedWorld.title) {
        VoxelSceneController(
            mode = VoxelEngineMode.PLAY,
            initialWorld = loadedWorld.worldMap,
            skyTheme = loadedWorld.skyTheme
        )
    }

    var projectedTags by remember { mutableStateOf<List<ProjectedPlayerTag>>(emptyList()) }
    var eventBanner by remember { mutableStateOf<String?>(null) }
    var localScore by remember { mutableStateOf(0L) }
    var chatExpanded by remember { mutableStateOf(false) }
    var showRosterSheet by remember { mutableStateOf(false) }
    var chatDraft by remember { mutableStateOf("") }

    LaunchedEffect(profile, viewModel.currentUserId) {
        controller.localProfile = profile
        controller.localUid = viewModel.currentUserId
    }

    LaunchedEffect(players) {
        controller.remotePlayers = players
    }

    LaunchedEffect(controller) {
        controller.onProjectedTags = { tags -> projectedTags = tags }
        controller.onGameEvent = { msg ->
            eventBanner = msg
            localScore = controller.localScore
        }
        controller.onSyncTick = { snap ->
            localScore = snap.score
            viewModel.publishPlayerState(snap, profile)
        }
    }

    val density = LocalDensity.current

    Box(modifier = Modifier.fillMaxSize()) {
        // 3D OpenGL ES Engine
        VoxelWorldGLView(
            controller = controller,
            modifier = Modifier.fillMaxSize()
        )

        // Projected 3D Remote Player Nameplates
        for (tag in projectedTags) {
            val offsetX = tag.screenX.roundToInt() - with(density) { 48.dp.roundToPx() }
            val offsetY = tag.screenY.roundToInt() - with(density) { 26.dp.roundToPx() }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier.offset { IntOffset(offsetX, offsetY) }
            ) {
                Text(
                    text = "${tag.displayName} • ${tag.score}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Top Multiplayer HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onExit,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .testTag("play_exit_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Leave Match", tint = CoralHazard)
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = loadedWorld.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "CODE: $roomCode",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = ForgeAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("$localScore", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clickable { showRosterSheet = true }
                        .testTag("play_roster_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = "Players", tint = EmeraldPlay, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${players.size.coerceAtLeast(1)}/$maxPlayers", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }

                IconButton(
                    onClick = { controller.resetPlayerToSpawn() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .testTag("play_respawn_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Respawn", tint = Color.White)
                }
            }
        }

        // Event Banner (Coins / Checkpoints / Goal)
        if (eventBanner != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ForgeAmber,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 66.dp)
                    .clickable { eventBanner = null }
            ) {
                Text(
                    text = eventBanner!!,
                    color = Color.Black,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        // Floating Live Multiplayer Chat Overlay (Top-Left below HUD)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 70.dp)
                .width(if (chatExpanded) 295.dp else 235.dp)
        ) {
            if (!chatExpanded) {
                // Compact live chat preview + tap to open
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .clickable { chatExpanded = true }
                        .testTag("play_chat_toggle_button")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ChatBubble, contentDescription = "Chat", tint = NeonCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Room Chat (Tap to type)", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                        }
                        val recent = messages.takeLast(3)
                        if (recent.isEmpty()) {
                            Text("Say hi to players in this room!", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        } else {
                            for (m in recent) {
                                Text(
                                    text = if (m.msgType == "system") m.text else "${m.senderName}: ${m.text}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (m.msgType == "system") ForgeAmber else Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xDD0D1320))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Live Room Chat", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                            IconButton(
                                onClick = { chatExpanded = false },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Collapse Chat", tint = Color.White)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.height(130.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(messages.takeLast(25), key = { it.id }) { m ->
                                Text(
                                    text = if (m.msgType == "system") "• ${m.text}" else "${m.senderName}: ${m.text}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (m.msgType == "system") ForgeAmber else Color.White
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("GG!", "Follow me!", "Nice jump!", "Let's go!")) { quick ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    modifier = Modifier.clickable {
                                        viewModel.sendMessage(quick, profile, "emote")
                                    }
                                ) {
                                    Text(
                                        text = quick,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = chatDraft,
                                onValueChange = { if (it.length <= 200) chatDraft = it },
                                placeholder = { Text("Chat...", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("room_chat_input")
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    if (chatDraft.isNotBlank()) {
                                        viewModel.sendMessage(chatDraft, profile)
                                        chatDraft = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("room_chat_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Controls: Left Virtual Joystick & Right Jump/Action Buttons
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            VirtualJoystick(
                onMove = { jx, jy ->
                    controller.joyX = jx
                    controller.joyY = jy
                }
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (loadedWorld.isCombatEnabled) {
                    Button(
                        onClick = { controller.fireLaserQueued = true },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = CoralHazard),
                        modifier = Modifier.size(64.dp).testTag("play_laser_button")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = "Fire Laser", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                } else if (loadedWorld.isSandboxEnabled) {
                    Button(
                        onClick = {
                            val bx = floor(controller.body.x.toDouble()).toInt()
                            val by = floor(controller.body.y.toDouble()).toInt()
                            val bz = floor((controller.body.z + 1.5f).toDouble()).toInt()
                            val nextMap = controller.worldMap.copy()
                            nextMap.set(bx, by, bz, BlockType.NEON_CYAN)
                            controller.notifyWorldChanged(nextMap)
                            eventBanner = "Placed Neon Block!"
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(64.dp).testTag("play_sandbox_build_button")
                    ) {
                        Icon(Icons.Default.AddBox, contentDescription = "Place Block", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }

                Button(
                    onClick = { controller.jumpQueued = true },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                    modifier = Modifier.size(76.dp).testTag("play_jump_button")
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Jump", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
        }
    }

    if (showRosterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showRosterSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Live Players (${players.size})", style = MaterialTheme.typography.titleLarge)
                Text("Share Room Code: $roomCode", style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                Spacer(Modifier.height(12.dp))
                for (p in players.sortedByDescending { it.score }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(p.torsoColor.toInt()))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(p.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text("${p.score} pts", style = MaterialTheme.typography.labelMedium, color = ForgeAmber)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun VirtualJoystick(
    onMove: (Float, Float) -> Unit
) {
    val maxRadiusPx = with(LocalDensity.current) { 46.dp.toPx() }
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .size(126.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .border(2.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobX = 0f; knobY = 0f
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobX = 0f; knobY = 0f
                        onMove(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val nx = knobX + dragAmount.x
                        val ny = knobY + dragAmount.y
                        val dist = sqrt(nx * nx + ny * ny)
                        if (dist > maxRadiusPx) {
                            knobX = nx / dist * maxRadiusPx
                            knobY = ny / dist * maxRadiusPx
                        } else {
                            knobX = nx
                            knobY = ny
                        }
                        onMove(knobX / maxRadiusPx, -knobY / maxRadiusPx)
                    }
                )
            }
            .testTag("virtual_joystick"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
                .size(50.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.85f))
        )
    }
}
