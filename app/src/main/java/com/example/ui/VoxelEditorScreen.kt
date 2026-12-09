package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine3d.VoxelEngineMode
import com.example.engine3d.VoxelSceneController
import com.example.engine3d.VoxelWorldGLView
import com.example.model.BlockType
import com.example.model.SkyTheme
import com.example.model.UserProfile
import com.example.model.WorldGenre
import com.example.ui.theme.EmeraldPlay
import com.example.viewmodel.EditorTool
import com.example.viewmodel.StudioViewModel

@Composable
fun VoxelEditorScreen(
    viewModel: StudioViewModel,
    profile: UserProfile,
    onBack: () -> Unit,
    onTestPlayWorld: (worldId: String, title: String, genre: String, maxPlayers: Int) -> Unit
) {
    BackHandler { onBack() }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val revision by viewModel.mapRevision.collectAsStateWithLifecycle()
    var showSaveDialog by remember { mutableStateOf(false) }

    val controller = remember {
        VoxelSceneController(
            mode = VoxelEngineMode.STUDIO,
            initialWorld = viewModel.currentMap(),
            skyTheme = state.skyTheme
        )
    }

    LaunchedEffect(revision, state.buildFloorY, state.skyTheme) {
        controller.skyTheme = state.skyTheme
        controller.notifyWorldChanged(viewModel.currentMap(), state.buildFloorY)
    }

    LaunchedEffect(controller) {
        controller.onStudioTap = { hit ->
            viewModel.handleVoxelTap(hit)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (state.isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            // 3D OpenGL ES Viewport
            VoxelWorldGLView(
                controller = controller,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("editor_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )
                    Text(
                        text = "${state.blockCount}/1500 blocks • Y:${state.buildFloorY}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = state.canUndo,
                    modifier = Modifier.size(48.dp).testTag("editor_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = state.canRedo,
                    modifier = Modifier.size(48.dp).testTag("editor_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                IconButton(
                    onClick = {
                        viewModel.saveWorld(
                            title = state.title,
                            description = state.description,
                            genre = state.genre,
                            skyTheme = state.skyTheme,
                            published = state.published,
                            maxPlayers = state.maxPlayers,
                            ownerName = profile.displayName
                        ) { savedId ->
                            onTestPlayWorld(savedId, state.title, state.genre.label, state.maxPlayers)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(EmeraldPlay)
                        .testTag("editor_test_play_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Save and Test Play", tint = Color.White)
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("editor_save_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = "Save & Publish", tint = Color.White)
                }
            }
        }

        // Left Vertical Tool Rail
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ToolRailButton(
                icon = Icons.Default.Add,
                label = "Build",
                selected = state.activeTool == EditorTool.BUILD,
                onClick = { viewModel.selectTool(EditorTool.BUILD) },
                tag = "tool_build"
            )
            ToolRailButton(
                icon = Icons.Default.DeleteOutline,
                label = "Erase",
                selected = state.activeTool == EditorTool.ERASE,
                onClick = { viewModel.selectTool(EditorTool.ERASE) },
                tag = "tool_erase"
            )
            ToolRailButton(
                icon = Icons.Default.Brush,
                label = "Paint",
                selected = state.activeTool == EditorTool.PAINT,
                onClick = { viewModel.selectTool(EditorTool.PAINT) },
                tag = "tool_paint"
            )
            ToolRailButton(
                icon = Icons.Default.Colorize,
                label = "Pick",
                selected = state.activeTool == EditorTool.PICK,
                onClick = { viewModel.selectTool(EditorTool.PICK) },
                tag = "tool_pick"
            )
            ToolRailButton(
                icon = Icons.Default.Flip,
                label = "Mirror",
                selected = state.mirrorX,
                onClick = { viewModel.toggleMirrorX() },
                tag = "tool_mirror"
            )
            IconButton(
                onClick = { viewModel.adjustFloorY(1) },
                modifier = Modifier.size(44.dp).testTag("floor_up_button")
            ) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Grid Floor Up")
            }
            Text("Y:${state.buildFloorY}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            IconButton(
                onClick = { viewModel.adjustFloorY(-1) },
                modifier = Modifier.size(44.dp).testTag("floor_down_button")
            ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Grid Floor Down")
            }
        }

        // Status / Error Toast Pill
        val toast = state.statusMessage ?: state.errorMessage
        if (toast != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (state.errorMessage != null) MaterialTheme.colorScheme.error else EmeraldPlay,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp)
                    .clickable { viewModel.clearMessages() }
            ) {
                Text(
                    text = toast,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Bottom Material Palette
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = "Tap 3D world to ${state.activeTool.label} • Drag to orbit • Pinch to zoom",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
            Spacer(Modifier.height(4.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(BlockType.placeableBlocks, key = { it.id }) { block ->
                    val selected = state.selectedBlock == block
                    Column(
                        modifier = Modifier
                            .width(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { viewModel.selectBlock(block) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("block_swatch_${block.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(block.argb))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (block.badge.isNotEmpty()) {
                                Text(
                                    text = block.badge.take(1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = block.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SaveWorldDialog(
            initialTitle = state.title,
            initialDescription = state.description,
            initialGenre = state.genre,
            initialSky = state.skyTheme,
            initialPublished = state.published,
            initialMaxPlayers = state.maxPlayers,
            isSaving = state.isSaving,
            onDismiss = { showSaveDialog = false },
            onSave = { title, desc, genre, sky, pub, maxP ->
                viewModel.saveWorld(
                    title = title,
                    description = desc,
                    genre = genre,
                    skyTheme = sky,
                    published = pub,
                    maxPlayers = maxP,
                    ownerName = profile.displayName
                ) {
                    showSaveDialog = false
                }
            }
        )
    }
}

@Composable
private fun ToolRailButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable { onClick() }
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SaveWorldDialog(
    initialTitle: String,
    initialDescription: String,
    initialGenre: WorldGenre,
    initialSky: SkyTheme,
    initialPublished: Boolean,
    initialMaxPlayers: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, WorldGenre, SkyTheme, Boolean, Int) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    var genre by remember { mutableStateOf(initialGenre) }
    var sky by remember { mutableStateOf(initialSky) }
    var published by remember { mutableStateOf(initialPublished) }
    var maxPlayers by remember { mutableFloatStateOf(initialMaxPlayers.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save & Publish 3D World") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 50) title = it },
                    label = { Text("World Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("world_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 240) description = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Genre", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WorldGenre.entries) { g ->
                        FilterChip(
                            selected = g == genre,
                            onClick = { genre = g },
                            label = { Text(g.label) }
                        )
                    }
                }
                Text("Atmosphere Sky", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SkyTheme.entries) { s ->
                        FilterChip(
                            selected = s == sky,
                            onClick = { sky = s },
                            label = { Text(s.label) }
                        )
                    }
                }
                Text("Max Players: ${maxPlayers.toInt()}", style = MaterialTheme.typography.labelMedium)
                Slider(value = maxPlayers, onValueChange = { maxPlayers = it }, valueRange = 2f..16f, steps = 13)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Publish to Community Hub", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = published, onCheckedChange = { published = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, description, genre, sky, published, maxPlayers.toInt()) },
                enabled = !isSaving && title.trim().length >= 2,
                modifier = Modifier.testTag("confirm_save_world_button")
            ) {
                Text(if (isSaving) "Saving..." else "Save World")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
