package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BloxForgeRepository
import com.example.engine3d.PlayerSnapshotForSync
import com.example.model.BuiltInGames
import com.example.model.MatchRoom
import com.example.model.RoomMessage
import com.example.model.RoomPlayer
import com.example.model.SkyTheme
import com.example.model.UserProfile
import com.example.model.VoxelWorldMap
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LoadedPlayWorld(
    val title: String,
    val genre: String,
    val skyTheme: SkyTheme,
    val worldMap: VoxelWorldMap,
    val isCombatEnabled: Boolean,
    val isSandboxEnabled: Boolean
)

class PlayViewModel(
    private val repository: BloxForgeRepository,
    val currentUserId: String,
    val roomId: String,
    val gameId: String
) : ViewModel() {

    private val _worldState = MutableStateFlow<UiState<LoadedPlayWorld>>(UiState.Loading)
    val worldState: StateFlow<UiState<LoadedPlayWorld>> = _worldState.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    init {
        loadWorldData()
    }

    private fun loadWorldData() {
        viewModelScope.launch {
            val builtIn = BuiltInGames.findById(gameId)
            if (builtIn != null) {
                _worldState.value = UiState.Success(
                    LoadedPlayWorld(
                        title = builtIn.title,
                        genre = builtIn.genre.label,
                        skyTheme = builtIn.skyTheme,
                        worldMap = builtIn.builder(),
                        isCombatEnabled = builtIn.isCombatEnabled,
                        isSandboxEnabled = builtIn.isSandboxBuildEnabled
                    )
                )
            } else {
                repository.getWorld(gameId)
                    .onSuccess { world ->
                        if (world == null) {
                            _worldState.value = UiState.Error("World no longer exists.")
                        } else {
                            val map = VoxelWorldMap(world.voxels)
                            _worldState.value = UiState.Success(
                                LoadedPlayWorld(
                                    title = world.title,
                                    genre = world.genre,
                                    skyTheme = SkyTheme.fromLabel(world.skyTheme),
                                    worldMap = map,
                                    isCombatEnabled = world.genre == "Arena",
                                    isSandboxEnabled = world.genre == "Sandbox"
                                )
                            )
                        }
                    }
                    .onFailure { err ->
                        _worldState.value = UiState.Error(err.localizedMessage ?: "Failed to load 3D world")
                    }
            }
        }
    }

    val roomState: StateFlow<MatchRoom?> = repository.observeRoom(roomId)
        .catch { error ->
            unwrapFirestoreOrThrow(error, "room")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val playersState: StateFlow<List<RoomPlayer>> = repository.observeRoomPlayers(roomId)
        .catch { error ->
            unwrapFirestoreOrThrow(error, "players")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val messagesState: StateFlow<List<RoomMessage>> = repository.observeRoomMessages(roomId)
        .catch { error ->
            unwrapFirestoreOrThrow(error, "messages")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun publishPlayerState(snapshot: PlayerSnapshotForSync, profile: UserProfile) {
        viewModelScope.launch {
            val state = RoomPlayer(
                id = currentUserId,
                userId = currentUserId,
                roomId = roomId,
                displayName = profile.displayName,
                headColor = profile.headColor,
                torsoColor = profile.torsoColor,
                legColor = profile.legColor,
                accessory = profile.accessory,
                posX = snapshot.x.toDouble(),
                posY = snapshot.y.toDouble(),
                posZ = snapshot.z.toDouble(),
                yaw = snapshot.yaw.toDouble(),
                score = snapshot.score,
                checkpoint = snapshot.checkpoint,
                animState = snapshot.animState
            )
            repository.upsertRoomPlayerState(roomId, state)
        }
    }

    fun sendMessage(text: String, profile: UserProfile, msgType: String = "chat") {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.sendRoomMessage(roomId, profile.displayName, profile.torsoColor, clean, msgType)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Failed to send message"
                }
        }
    }

    fun leaveRoomGracefully(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                repository.leaveRoom(roomId)
            }
            onDone()
        }
    }

    fun clearError() {
        _actionError.value = null
    }

    private fun unwrapFirestoreOrThrow(error: Throwable, tag: String): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error in $tag", root)
        return root
    }

    private companion object {
        const val TAG = "PlayVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
