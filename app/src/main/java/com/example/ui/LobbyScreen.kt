package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BuiltInGame
import com.example.model.BuiltInGames
import com.example.model.MatchRoom
import com.example.model.VoxelWorld
import com.example.ui.theme.EmeraldPlay
import com.example.viewmodel.UiState

@Composable
fun LobbyScreen(
    publicRoomsState: UiState<List<MatchRoom>>,
    publishedWorldsState: UiState<List<VoxelWorld>>,
    isMatching: Boolean,
    onQuickMatch: (gameId: String, title: String, genre: String, maxPlayers: Int) -> Unit,
    onCreateRoom: (gameId: String, title: String, genre: String, maxPlayers: Int, listedInHub: Boolean) -> Unit,
    onJoinByCode: (String) -> Unit,
    onJoinRoomId: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var codeInput by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val communityWorlds = (publishedWorldsState as? UiState.Success)?.data ?: emptyList()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Live Matchmaking", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Join an open server or host a multiplayer room",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("create_room_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Host")
                }
            }
        }

        // Instant Quick Match Bar
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Instant Quick Match", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "Auto-matches you into an active multiplayer game",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    Button(
                        onClick = {
                            val randomGame: BuiltInGame = BuiltInGames.catalog.random()
                            onQuickMatch(randomGame.id, randomGame.title, randomGame.genre.label, randomGame.maxPlayers)
                        },
                        enabled = !isMatching,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                        modifier = Modifier.height(48.dp).testTag("quick_match_random_button")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("Match", color = Color.White)
                    }
                }
            }
        }

        // Join by Room Code
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Join with Room Code", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { if (it.length <= 10) codeInput = it.uppercase() },
                            placeholder = { Text("e.g. BLX492") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("room_code_input")
                        )
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = { onJoinByCode(codeInput) },
                            enabled = !isMatching && codeInput.trim().length >= 4,
                            modifier = Modifier.height(52.dp).testTag("join_by_code_button")
                        ) {
                            Text("Join")
                        }
                    }
                }
            }
        }

        // Open Live Rooms
        item {
            Text(
                text = "Active Public Servers",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (publicRoomsState) {
            is UiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Text(publicRoomsState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val rooms = publicRoomsState.data
                if (rooms.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No public rooms running right now", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tap Host or Instant Quick Match to spin up a live 3D server!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(rooms, key = { it.id }) { room ->
                        RoomCard(
                            room = room,
                            isMatching = isMatching,
                            onJoin = { onJoinRoomId(room.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateRoomDialog(
            communityWorlds = communityWorlds,
            onDismiss = { showCreateDialog = false },
            onConfirm = { gameId, title, genre, maxPlayers, listedInHub ->
                showCreateDialog = false
                onCreateRoom(gameId, title, genre, maxPlayers, listedInHub)
            }
        )
    }
}

@Composable
private fun RoomCard(
    room: MatchRoom,
    isMatching: Boolean,
    onJoin: () -> Unit
) {
    val isFull = room.playerCount >= room.maxPlayers
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isMatching && !isFull) { onJoin() }
            .testTag("room_card_${room.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldPlay.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = room.status.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldPlay,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "#${room.roomCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(room.gameTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Host: ${room.hostName} • ${room.gameGenre}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(4.dp))
                    Text("${room.playerCount}/${room.maxPlayers}", style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = onJoin,
                    enabled = !isMatching && !isFull,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFull) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.height(48.dp).testTag("join_room_btn_${room.id}")
                ) {
                    if (!isFull) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Text(if (isFull) "Full" else "Join")
                }
            }
        }
    }
}

@Composable
private fun CreateRoomDialog(
    communityWorlds: List<VoxelWorld>,
    onDismiss: () -> Unit,
    onConfirm: (gameId: String, title: String, genre: String, maxPlayers: Int, listedInHub: Boolean) -> Unit
) {
    val options = remember(communityWorlds) {
        val builtIns = BuiltInGames.catalog.map { Triple(it.id, it.title, it.genre.label) }
        val custom = communityWorlds.map { Triple(it.id, "${it.title} (Community)", it.genre) }
        builtIns + custom
    }
    var selectedIdx by remember { mutableStateOf(0) }
    var maxPlayers by remember { mutableFloatStateOf(8f) }
    var isPublic by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Host Multiplayer Room", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select 3D World:", style = MaterialTheme.typography.titleSmall)
                LazyColumn(
                    modifier = Modifier.height(170.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(options.size) { idx ->
                        val item = options[idx]
                        val selected = idx == selectedIdx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedIdx = idx }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.second, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(item.third, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
                Text("Max Players: ${maxPlayers.toInt()}", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = maxPlayers,
                    onValueChange = { maxPlayers = it },
                    valueRange = 2f..16f,
                    steps = 13
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Public Lobby", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (isPublic) "Listed in Public Servers" else "Friends only (Code join)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = options[selectedIdx]
                    onConfirm(chosen.first, chosen.second.removeSuffix(" (Community)"), chosen.third, maxPlayers.toInt(), isPublic)
                },
                modifier = Modifier.testTag("confirm_create_room_button")
            ) {
                Text("Launch Server")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
