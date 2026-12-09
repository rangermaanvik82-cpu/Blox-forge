package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BloxForgeRepository
import com.example.engine3d.RaycastHit
import com.example.model.BlockType
import com.example.model.SkyTheme
import com.example.model.StudioTemplate
import com.example.model.VoxelCodec
import com.example.model.VoxelWorld
import com.example.model.VoxelWorldMap
import com.example.model.WorldGenre
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class EditorTool(val label: String) {
    BUILD("Build"),
    ERASE("Erase"),
    PAINT("Paint"),
    PICK("Pick")
}

data class StudioEditorState(
    val worldId: String = "",
    val title: String = "My Voxel World",
    val description: String = "Built in BloxForge Studio",
    val genre: WorldGenre = WorldGenre.OBBY,
    val skyTheme: SkyTheme = SkyTheme.TWILIGHT,
    val published: Boolean = true,
    val maxPlayers: Int = 8,
    val selectedBlock: BlockType = BlockType.NEON_CYAN,
    val activeTool: EditorTool = EditorTool.BUILD,
    val buildFloorY: Int = 0,
    val mirrorX: Boolean = false,
    val blockCount: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class StudioViewModel(
    private val repository: BloxForgeRepository,
    val currentUserId: String,
    initialWorldId: String,
    templateId: String?
) : ViewModel() {

    private var worldMap = VoxelWorldMap()
    private val undoStack = ArrayDeque<VoxelWorldMap>()
    private val redoStack = ArrayDeque<VoxelWorldMap>()
    private var isNewWorld = initialWorldId == "new"

    private val _state = MutableStateFlow(StudioEditorState())
    val state: StateFlow<StudioEditorState> = _state.asStateFlow()

    private val _mapRevision = MutableStateFlow(0)
    val mapRevision: StateFlow<Int> = _mapRevision.asStateFlow()

    init {
        loadInitial(initialWorldId, templateId)
    }

    fun currentMap(): VoxelWorldMap = worldMap

    private fun loadInitial(worldId: String, templateId: String?) {
        if (worldId == "new") {
            val tpl = StudioTemplate.entries.firstOrNull { it.id == templateId } ?: StudioTemplate.OBBY
            worldMap = tpl.buildMap()
            _state.value = StudioEditorState(
                worldId = "",
                title = "${tpl.genre.label} World",
                description = tpl.description,
                genre = tpl.genre,
                skyTheme = tpl.skyTheme,
                blockCount = worldMap.size(),
                isLoading = false
            )
            _mapRevision.value++
        } else {
            viewModelScope.launch {
                repository.getWorld(worldId)
                    .onSuccess { existing ->
                        if (existing != null) {
                            worldMap = VoxelWorldMap(existing.voxels)
                            isNewWorld = false
                            _state.value = StudioEditorState(
                                worldId = existing.id,
                                title = existing.title,
                                description = existing.description,
                                genre = WorldGenre.fromLabel(existing.genre),
                                skyTheme = SkyTheme.fromLabel(existing.skyTheme),
                                published = existing.published,
                                maxPlayers = existing.maxPlayers.toInt().coerceIn(2, 16),
                                blockCount = worldMap.size(),
                                isLoading = false
                            )
                            _mapRevision.value++
                        } else {
                            worldMap = StudioTemplate.BLANK.buildMap()
                            isNewWorld = true
                            _state.value = _state.value.copy(
                                isLoading = false,
                                blockCount = worldMap.size(),
                                errorMessage = "World not found; opened blank grid."
                            )
                            _mapRevision.value++
                        }
                    }
                    .onFailure { err ->
                        _state.value = _state.value.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to load world"
                        )
                    }
            }
        }
    }

    fun selectBlock(block: BlockType) {
        val nextTool = if (_state.value.activeTool == EditorTool.ERASE || _state.value.activeTool == EditorTool.PICK) {
            EditorTool.BUILD
        } else {
            _state.value.activeTool
        }
        _state.value = _state.value.copy(selectedBlock = block, activeTool = nextTool)
    }

    fun selectTool(tool: EditorTool) {
        _state.value = _state.value.copy(activeTool = tool)
    }

    fun adjustFloorY(delta: Int) {
        val next = (_state.value.buildFloorY + delta).coerceIn(-4, 16)
        _state.value = _state.value.copy(buildFloorY = next)
    }

    fun toggleMirrorX() {
        _state.value = _state.value.copy(mirrorX = !_state.value.mirrorX)
    }

    fun handleVoxelTap(hit: RaycastHit) {
        val current = _state.value
        when (current.activeTool) {
            EditorTool.PICK -> {
                if (hit.hitExistingBlock) {
                    val picked = worldMap.get(hit.blockX, hit.blockY, hit.blockZ)
                    if (picked != BlockType.AIR) {
                        _state.value = current.copy(selectedBlock = picked, activeTool = EditorTool.BUILD, statusMessage = "Picked ${picked.displayName}")
                    }
                }
            }
            EditorTool.ERASE -> {
                if (!hit.hitExistingBlock) return
                pushUndo()
                worldMap.set(hit.blockX, hit.blockY, hit.blockZ, BlockType.AIR)
                if (current.mirrorX) {
                    worldMap.set(-hit.blockX - 1, hit.blockY, hit.blockZ, BlockType.AIR)
                }
                refreshMapState()
            }
            EditorTool.PAINT -> {
                if (!hit.hitExistingBlock) return
                pushUndo()
                worldMap.set(hit.blockX, hit.blockY, hit.blockZ, current.selectedBlock)
                if (current.mirrorX) {
                    worldMap.set(-hit.blockX - 1, hit.blockY, hit.blockZ, current.selectedBlock)
                }
                refreshMapState()
            }
            EditorTool.BUILD -> {
                if (worldMap.size() >= 1490) {
                    _state.value = current.copy(errorMessage = "Max 1,500 blocks reached for fast multiplayer sync!")
                    return
                }
                val tx = hit.blockX + hit.normalX
                val ty = hit.blockY + hit.normalY
                val tz = hit.blockZ + hit.normalZ
                if (!VoxelCodec.inBounds(tx, ty, tz)) return
                pushUndo()
                worldMap.set(tx, ty, tz, current.selectedBlock)
                if (current.mirrorX) {
                    val mx = -tx - 1
                    if (VoxelCodec.inBounds(mx, ty, tz)) {
                        worldMap.set(mx, ty, tz, current.selectedBlock)
                    }
                }
                refreshMapState()
            }
        }
    }

    private fun pushUndo() {
        if (undoStack.size >= 30) undoStack.removeFirst()
        undoStack.addLast(worldMap.copy())
        redoStack.clear()
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(worldMap.copy())
        worldMap = prev
        refreshMapState()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(worldMap.copy())
        worldMap = next
        refreshMapState()
    }

    private fun refreshMapState() {
        _state.value = _state.value.copy(
            blockCount = worldMap.size(),
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty()
        )
        _mapRevision.value++
    }

    fun saveWorld(
        title: String,
        description: String,
        genre: WorldGenre,
        skyTheme: SkyTheme,
        published: Boolean,
        maxPlayers: Int,
        ownerName: String,
        onSaved: (String) -> Unit = {}
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.length < 2) {
            _state.value = _state.value.copy(errorMessage = "Title must be at least 2 characters.")
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(isSaving = true)
            val model = VoxelWorld(
                id = _state.value.worldId,
                ownerId = currentUserId,
                ownerName = ownerName,
                title = cleanTitle.take(50),
                description = description.trim().take(240),
                genre = genre.label,
                skyTheme = skyTheme.label,
                published = published,
                maxPlayers = maxPlayers.coerceIn(2, 16).toLong(),
                voxels = worldMap.toPackedList(1500)
            )
            repository.saveWorld(model, isNew = isNewWorld || _state.value.worldId.isBlank())
                .onSuccess { savedId ->
                    isNewWorld = false
                    _state.value = _state.value.copy(
                        worldId = savedId,
                        title = model.title,
                        description = model.description,
                        genre = genre,
                        skyTheme = skyTheme,
                        published = published,
                        maxPlayers = maxPlayers,
                        isSaving = false,
                        statusMessage = if (published) "Published to Community Hub!" else "Saved draft!"
                    )
                    onSaved(savedId)
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Failed to save world"
                    )
                }
        }
    }

    fun clearMessages() {
        _state.value = _state.value.copy(statusMessage = null, errorMessage = null)
    }
}
