package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BloxForgeRepository
import com.example.model.AvatarAccessory
import com.example.model.GlobalMessage
import com.example.model.MatchRoom
import com.example.model.UserProfile
import com.example.model.VoxelWorld
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HubViewModel(
    private val repository: BloxForgeRepository,
    val currentUserId: String,
    defaultDisplayName: String
) : ViewModel() {

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isMatching = MutableStateFlow(false)
    val isMatching: StateFlow<Boolean> = _isMatching.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureProfileExists(defaultDisplayName)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Failed to load player profile"
                }
        }
    }

    val userProfile: StateFlow<UserProfile> = repository.observeUserProfile(currentUserId)
        .map { it ?: UserProfile(id = currentUserId, userId = currentUserId, displayName = defaultDisplayName.ifBlank { "BloxPlayer" }) }
        .catch { error ->
            unwrapFirestoreOrThrow(error, "userProfile")
            emit(UserProfile(id = currentUserId, userId = currentUserId, displayName = defaultDisplayName.ifBlank { "BloxPlayer" }))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UserProfile(userId = currentUserId, displayName = defaultDisplayName.ifBlank { "BloxPlayer" }))

    val publishedWorldsState: StateFlow<UiState<List<VoxelWorld>>> = repository.observePublishedWorlds()
        .map<List<VoxelWorld>, UiState<List<VoxelWorld>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error, "publishedWorlds")
            emit(UiState.Error(root.message ?: "Failed to load community worlds"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val myWorldsState: StateFlow<UiState<List<VoxelWorld>>> = repository.observeMyWorlds(currentUserId)
        .map<List<VoxelWorld>, UiState<List<VoxelWorld>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error, "myWorlds")
            emit(UiState.Error(root.message ?: "Failed to load your worlds"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val publicRoomsState: StateFlow<UiState<List<MatchRoom>>> = repository.observePublicRooms()
        .map<List<MatchRoom>, UiState<List<MatchRoom>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error, "publicRooms")
            emit(UiState.Error(root.message ?: "Failed to load active rooms"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val globalChatState: StateFlow<UiState<List<GlobalMessage>>> = repository.observeGlobalChat()
        .map<List<GlobalMessage>, UiState<List<GlobalMessage>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrow(error, "globalChat")
            emit(UiState.Error(root.message ?: "Failed to connect to global chat"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    fun quickMatch(
        gameId: String,
        gameTitle: String,
        gameGenre: String,
        maxPlayers: Int,
        onRoomReady: (MatchRoom) -> Unit
    ) {
        if (_isMatching.value) return
        viewModelScope.launch {
            _isMatching.value = true
            repository.quickMatchOrCreate(gameId, gameTitle, gameGenre, maxPlayers, userProfile.value)
                .onSuccess { room ->
                    _isMatching.value = false
                    onRoomReady(room)
                }
                .onFailure { err ->
                    _isMatching.value = false
                    _actionError.value = err.localizedMessage ?: "Matchmaking failed"
                }
        }
    }

    fun createCustomRoom(
        gameId: String,
        gameTitle: String,
        gameGenre: String,
        maxPlayers: Int,
        listedInHub: Boolean,
        onRoomReady: (MatchRoom) -> Unit
    ) {
        if (_isMatching.value) return
        viewModelScope.launch {
            _isMatching.value = true
            repository.createRoom(gameId, gameTitle, gameGenre, maxPlayers, listedInHub, userProfile.value)
                .onSuccess { room ->
                    _isMatching.value = false
                    onRoomReady(room)
                }
                .onFailure { err ->
                    _isMatching.value = false
                    _actionError.value = err.localizedMessage ?: "Could not create room"
                }
        }
    }

    fun joinRoomByCode(code: String, onRoomReady: (MatchRoom) -> Unit) {
        if (_isMatching.value) return
        viewModelScope.launch {
            _isMatching.value = true
            repository.joinRoomByCode(code, userProfile.value)
                .onSuccess { room ->
                    _isMatching.value = false
                    onRoomReady(room)
                }
                .onFailure { err ->
                    _isMatching.value = false
                    _actionError.value = err.localizedMessage ?: "Failed to join room"
                }
        }
    }

    fun joinRoomById(roomId: String, onRoomReady: (MatchRoom) -> Unit) {
        if (_isMatching.value) return
        viewModelScope.launch {
            _isMatching.value = true
            repository.joinRoomById(roomId, userProfile.value)
                .onSuccess { room ->
                    _isMatching.value = false
                    onRoomReady(room)
                }
                .onFailure { err ->
                    _isMatching.value = false
                    _actionError.value = err.localizedMessage ?: "Failed to join room"
                }
        }
    }

    fun sendGlobalChat(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val prof = userProfile.value
        viewModelScope.launch {
            repository.sendGlobalMessage(prof.displayName, prof.torsoColor, clean)
                .onFailure { err ->
                    _actionError.value = err.localizedMessage ?: "Could not send message"
                }
        }
    }

    fun updateAvatar(
        displayName: String,
        headColor: Long,
        torsoColor: Long,
        legColor: Long,
        accessory: AvatarAccessory
    ) {
        viewModelScope.launch {
            repository.updateAvatar(displayName, headColor, torsoColor, legColor, accessory)
                .onSuccess { _actionMessage.value = "Avatar saved!" }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Failed to save avatar" }
        }
    }

    fun likeWorld(worldId: String) {
        viewModelScope.launch {
            repository.incrementWorldLike(worldId)
                .onSuccess { _actionMessage.value = "Liked world!" }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Could not like world" }
        }
    }

    fun deleteWorld(worldId: String) {
        viewModelScope.launch {
            repository.deleteWorld(worldId)
                .onSuccess { _actionMessage.value = "World deleted" }
                .onFailure { err -> _actionError.value = err.localizedMessage ?: "Could not delete world" }
        }
    }

    fun clearFeedback() {
        _actionError.value = null
        _actionMessage.value = null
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
        const val TAG = "HubVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
