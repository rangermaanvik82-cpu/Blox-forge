package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AvatarAccessory
import com.example.model.GlobalMessage
import com.example.model.MatchRoom
import com.example.model.RoomMessage
import com.example.model.RoomPlayer
import com.example.model.UserProfile
import com.example.model.VoxelWorld
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.random.Random

class BloxForgeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.logFirestoreErrors(uidSnapshot: String, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val ex = firestoreError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uidSnapshot) {
                handleFirestoreError(ex, OperationType.LIST, path)
            }
            throw error
        }

    // --- USER PROFILE ---
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, path)
        )
    }

    suspend fun ensureProfileExists(defaultName: String): Result<UserProfile> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val ref = db.collection("users").document(activeUid)
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val cleanName = defaultName.trim().ifBlank { "BloxBuilder" }.take(30)
            val initial = UserProfile(
                id = activeUid,
                userId = activeUid,
                displayName = cleanName
            )
            ref.set(initial.toCreateMap(activeUid)).await()
            Result.success(initial)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAvatar(
        displayName: String,
        headColor: Long,
        torsoColor: Long,
        legColor: Long,
        accessory: AvatarAccessory
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(30)
            require(cleanName.length >= 2) { "Display name must be at least 2 characters." }
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "headColor" to headColor,
                    "torsoColor" to torsoColor,
                    "legColor" to legColor,
                    "accessory" to accessory.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rewardUserStats(worldsDelta: Long = 0L, matchesDelta: Long = 0L, gemsDelta: Long = 0L): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (worldsDelta != 0L) updates["worldsCreated"] = FieldValue.increment(worldsDelta)
            if (matchesDelta != 0L) updates["matchesPlayed"] = FieldValue.increment(matchesDelta)
            if (gemsDelta != 0L) updates["gems"] = FieldValue.increment(gemsDelta)
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- VOXEL WORLDS ---
    fun observePublishedWorlds(): Flow<List<VoxelWorld>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("worlds")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VoxelWorld::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.playsCount }
                }
                .logFirestoreErrors(uid, "worlds")
        )
    }

    fun observeMyWorlds(userId: String): Flow<List<VoxelWorld>> = flow {
        emitAll(
            db.collection("worlds")
                .whereEqualTo("ownerId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VoxelWorld::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(userId, "worlds")
        )
    }

    suspend fun getWorld(worldId: String): Result<VoxelWorld?> {
        return try {
            requireUserId()
            val snap = db.collection("worlds").document(worldId).get().await()
            val world = snap.toObject(VoxelWorld::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(world)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "worlds/$worldId")
            Result.failure(e)
        }
    }

    suspend fun saveWorld(world: VoxelWorld, isNew: Boolean): Result<String> {
        var docPath = "worlds"
        return try {
            val uid = requireUserId()
            val cleanTitle = world.title.trim()
            require(cleanTitle.length in 2..50) { "World title must be 2-50 characters." }
            val worldId = if (isNew || world.id.isBlank()) {
                "world_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            } else {
                world.id
            }
            val ref = db.collection("worlds").document(worldId)
            docPath = ref.path
            if (isNew || world.id.isBlank()) {
                ref.set(world.toCreateMap(uid)).await()
                rewardUserStats(worldsDelta = 1L, gemsDelta = 25L)
            } else {
                ref.update(world.toEditUpdateMap()).await()
            }
            Result.success(worldId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWorld(worldId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("worlds").document(worldId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "worlds/$worldId")
            Result.failure(e)
        }
    }

    suspend fun incrementWorldLike(worldId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("worlds").document(worldId).update(
                mapOf(
                    "likesCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "worlds/$worldId")
            Result.failure(e)
        }
    }

    suspend fun incrementWorldPlay(worldId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("worlds").document(worldId).update(
                mapOf(
                    "playsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "worlds/$worldId")
            Result.failure(e)
        }
    }

    // --- REAL-TIME MATCHMAKING & ROOMS ---
    fun observePublicRooms(): Flow<List<MatchRoom>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("rooms")
                .whereEqualTo("listedInHub", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status != "closed" }
                        .sortedByDescending { it.playerCount }
                }
                .logFirestoreErrors(uid, "rooms")
        )
    }

    fun observeRoom(roomId: String): Flow<MatchRoom?> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { snap ->
                    snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, "rooms/$roomId")
        )
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    suspend fun quickMatchOrCreate(
        gameId: String,
        gameTitle: String,
        gameGenre: String,
        maxPlayers: Int,
        profile: UserProfile
    ): Result<MatchRoom> {
        return try {
            val uid = requireUserId()
            val openSnap = db.collection("rooms")
                .whereEqualTo("listedInHub", true)
                .get()
                .await()
            val candidate = openSnap.toObjects(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .firstOrNull { room ->
                    room.gameId == gameId &&
                        room.status != "closed" &&
                        room.memberUids.size < room.maxPlayers.toInt()
                }
            if (candidate != null) {
                joinRoomById(candidate.id, profile)
            } else {
                createRoom(
                    gameId = gameId,
                    gameTitle = gameTitle,
                    gameGenre = gameGenre,
                    maxPlayers = maxPlayers,
                    listedInHub = true,
                    profile = profile
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rooms")
            Result.failure(e)
        }
    }

    suspend fun createRoom(
        gameId: String,
        gameTitle: String,
        gameGenre: String,
        maxPlayers: Int,
        listedInHub: Boolean,
        profile: UserProfile
    ): Result<MatchRoom> {
        var roomPath = "rooms"
        return try {
            val uid = requireUserId()
            val code = generateRoomCode()
            val roomId = "room_$code"
            val ref = db.collection("rooms").document(roomId)
            roomPath = ref.path
            val safeMax = maxPlayers.coerceIn(2, 16).toLong()
            val payload = mapOf(
                "roomCode" to code,
                "gameId" to gameId.take(128),
                "gameTitle" to gameTitle.trim().ifBlank { "Blox World" }.take(60),
                "gameGenre" to gameGenre.trim().ifBlank { "Sandbox" }.take(30),
                "hostId" to uid,
                "hostName" to profile.displayName.trim().ifBlank { "Host" }.take(40),
                "status" to "playing",
                "listedInHub" to listedInHub,
                "maxPlayers" to safeMax,
                "playerCount" to 1L,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            if (!gameId.startsWith("builtin_")) {
                incrementWorldPlay(gameId)
            }
            rewardUserStats(matchesDelta = 1L, gemsDelta = 10L)
            sendRoomMessage(
                roomId = roomId,
                senderName = profile.displayName,
                senderColor = profile.torsoColor,
                text = "${profile.displayName} opened the world!",
                msgType = "system"
            )
            val createdRoom = MatchRoom(
                id = roomId,
                roomCode = code,
                gameId = gameId,
                gameTitle = gameTitle,
                gameGenre = gameGenre,
                hostId = uid,
                hostName = profile.displayName,
                status = "playing",
                listedInHub = listedInHub,
                maxPlayers = safeMax,
                playerCount = 1L,
                memberUids = listOf(uid)
            )
            Result.success(createdRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, roomPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(codeInput: String, profile: UserProfile): Result<MatchRoom> {
        val cleanCode = codeInput.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (cleanCode.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        return joinRoomById("room_$cleanCode", profile)
    }

    suspend fun joinRoomById(roomId: String, profile: UserProfile): Result<MatchRoom> {
        val path = "rooms/$roomId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("rooms").document(roomId)
            val snap = ref.get().await()
            val room = snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Room not found. Check the code and try again."))
            if (room.status == "closed") {
                return Result.failure(IllegalStateException("This match room has already ended."))
            }
            val updatedMembers = if (uid in room.memberUids) room.memberUids else room.memberUids + uid
            if (updatedMembers.size > room.maxPlayers.toInt()) {
                return Result.failure(IllegalStateException("Room is full (${room.maxPlayers} players max)."))
            }
            ref.update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "playerCount" to updatedMembers.size.toLong(),
                    "status" to "playing",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (uid !in room.memberUids) {
                rewardUserStats(matchesDelta = 1L, gemsDelta = 10L)
                sendRoomMessage(
                    roomId = roomId,
                    senderName = profile.displayName,
                    senderColor = profile.torsoColor,
                    text = "${profile.displayName} joined the match!",
                    msgType = "system"
                )
            }
            Result.success(room.copy(memberUids = updatedMembers, playerCount = updatedMembers.size.toLong(), status = "playing"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomId: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            // Remove own player node first
            try {
                db.collection("rooms").document(roomId)
                    .collection("players").document(uid)
                    .delete().await()
            } catch (_: Exception) {
                // Ignore if already removed
            }

            val ref = db.collection("rooms").document(roomId)
            val snap = ref.get().await()
            val room = snap.toObject(MatchRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(Unit)
            if (room.status == "closed") return Result.success(Unit)

            val remaining = room.memberUids.filter { it != uid }
            val nextStatus = if (remaining.isEmpty()) "closed" else room.status
            ref.update(
                mapOf(
                    "memberUids" to remaining,
                    "playerCount" to remaining.size.toLong(),
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- LIVE 3D ROOM PLAYERS ---
    fun observeRoomPlayers(roomId: String): Flow<List<RoomPlayer>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("rooms").document(roomId).collection("players")
                .whereEqualTo("roomId", roomId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomPlayer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, "rooms/$roomId/players")
        )
    }

    suspend fun upsertRoomPlayerState(roomId: String, state: RoomPlayer): Result<Unit> {
        val uidSnapshot = auth.currentUser?.uid ?: "unauthenticated"
        val path = "rooms/$roomId/players/$uidSnapshot"
        return try {
            val uid = requireUserId()
            db.collection("rooms").document(roomId)
                .collection("players").document(uid)
                .set(state.toPayloadMap(uid, roomId))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- REAL-TIME CHAT (ROOM + GLOBAL) ---
    fun observeRoomMessages(roomId: String): Flow<List<RoomMessage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("rooms").document(roomId).collection("messages")
                .whereEqualTo("roomId", roomId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                        .takeLast(80)
                }
                .logFirestoreErrors(uid, "rooms/$roomId/messages")
        )
    }

    suspend fun sendRoomMessage(
        roomId: String,
        senderName: String,
        senderColor: Long,
        text: String,
        msgType: String = "chat"
    ): Result<Unit> {
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "rooms/$roomId/messages/$msgId"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(200)
            require(cleanText.isNotEmpty()) { "Message cannot be empty." }
            val safeType = if (msgType in listOf("chat", "system", "emote")) msgType else "chat"
            db.collection("rooms").document(roomId)
                .collection("messages").document(msgId)
                .set(
                    mapOf(
                        "roomId" to roomId,
                        "senderId" to uid,
                        "senderName" to senderName.trim().ifBlank { "Player" }.take(40),
                        "senderColor" to senderColor,
                        "text" to cleanText,
                        "msgType" to safeType,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeGlobalChat(): Flow<List<GlobalMessage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("global_chat")
                .whereEqualTo("channel", "global")
                .snapshots()
                .map { snap ->
                    snap.toObjects(GlobalMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                        .takeLast(60)
                }
                .logFirestoreErrors(uid, "global_chat")
        )
    }

    suspend fun sendGlobalMessage(
        senderName: String,
        senderColor: Long,
        text: String
    ): Result<Unit> {
        val msgId = "g_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "global_chat/$msgId"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(200)
            require(cleanText.isNotEmpty()) { "Message cannot be empty." }
            db.collection("global_chat").document(msgId)
                .set(
                    mapOf(
                        "channel" to "global",
                        "senderId" to uid,
                        "senderName" to senderName.trim().ifBlank { "Player" }.take(40),
                        "senderColor" to senderColor,
                        "text" to cleanText,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
