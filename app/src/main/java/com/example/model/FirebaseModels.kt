package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AvatarAccessory(val id: String, val label: String) {
    NONE("none", "Classic"),
    VISOR("visor", "Cyber Visor"),
    CROWN("crown", "Gold Crown"),
    JETPACK("jetpack", "Turbo Pack"),
    HALO("halo", "Neon Halo");

    companion object {
        fun fromId(raw: String?): AvatarAccessory =
            entries.firstOrNull { it.id == raw } ?: NONE
    }
}

enum class WorldGenre(val label: String) {
    OBBY("Obby"),
    ARENA("Arena"),
    SANDBOX("Sandbox"),
    TYCOON("Tycoon"),
    ADVENTURE("Adventure");

    companion object {
        fun fromLabel(raw: String?): WorldGenre =
            entries.firstOrNull { it.label == raw } ?: SANDBOX
    }
}

enum class SkyTheme(
    val label: String,
    val topColorHex: Int,
    val horizonColorHex: Int
) {
    TWILIGHT("Twilight", 0xFF0F172A.toInt(), 0xFF312E81.toInt()),
    DAYLIGHT("Daylight", 0xFF0284C7.toInt(), 0xFF7DD3FC.toInt()),
    CYBER("Cyber", 0xFF090D16.toInt(), 0xFF164E63.toInt()),
    SUNSET("Sunset", 0xFF450A0A.toInt(), 0xFFEA580C.toInt());

    companion object {
        fun fromLabel(raw: String?): SkyTheme =
            entries.firstOrNull { it.label == raw } ?: TWILIGHT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "BloxPlayer",
    val headColor: Long = 0xFFFFD166L,
    val torsoColor: Long = 0xFF3B82F6L,
    val legColor: Long = 0xFF1E293BL,
    val accessory: String = "visor",
    val worldsCreated: Long = 0L,
    val matchesPlayed: Long = 0L,
    val gems: Long = 100L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "displayName" to displayName.trim().ifBlank { "BloxPlayer" }.take(30),
        "headColor" to headColor,
        "torsoColor" to torsoColor,
        "legColor" to legColor,
        "accessory" to AvatarAccessory.fromId(accessory).id,
        "worldsCreated" to worldsCreated.coerceAtLeast(0L),
        "matchesPlayed" to matchesPlayed.coerceAtLeast(0L),
        "gems" to gems.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class VoxelWorld(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val title: String = "",
    val description: String = "",
    val genre: String = "Sandbox",
    val skyTheme: String = "Twilight",
    val published: Boolean = true,
    val maxPlayers: Long = 8L,
    val playsCount: Long = 0L,
    val likesCount: Long = 0L,
    val voxels: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "ownerId" to uid,
        "ownerName" to ownerName.trim().ifBlank { "Creator" }.take(40),
        "title" to title.trim().take(50),
        "description" to description.trim().take(240),
        "genre" to WorldGenre.fromLabel(genre).label,
        "skyTheme" to SkyTheme.fromLabel(skyTheme).label,
        "published" to published,
        "maxPlayers" to maxPlayers.coerceIn(2L, 16L),
        "playsCount" to 0L,
        "likesCount" to 0L,
        "voxels" to voxels.take(1500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toEditUpdateMap(): Map<String, Any> = mapOf(
        "ownerName" to ownerName.trim().ifBlank { "Creator" }.take(40),
        "title" to title.trim().take(50),
        "description" to description.trim().take(240),
        "genre" to WorldGenre.fromLabel(genre).label,
        "skyTheme" to SkyTheme.fromLabel(skyTheme).label,
        "published" to published,
        "maxPlayers" to maxPlayers.coerceIn(2L, 16L),
        "voxels" to voxels.take(1500),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class MatchRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val gameId: String = "",
    val gameTitle: String = "",
    val gameGenre: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val status: String = "waiting",
    val listedInHub: Boolean = true,
    val maxPlayers: Long = 8L,
    val playerCount: Long = 1L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomPlayer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val displayName: String = "Player",
    val headColor: Long = 0xFFFFD166L,
    val torsoColor: Long = 0xFF3B82F6L,
    val legColor: Long = 0xFF1E293BL,
    val accessory: String = "visor",
    val posX: Double = 0.5,
    val posY: Double = 3.0,
    val posZ: Double = 0.5,
    val yaw: Double = 0.0,
    val score: Long = 0L,
    val checkpoint: Long = 0L,
    val animState: String = "idle",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toPayloadMap(uid: String, targetRoomId: String): Map<String, Any> {
        val safeAnim = if (animState in listOf("idle", "walk", "jump", "shoot")) animState else "idle"
        return mapOf(
            "userId" to uid,
            "roomId" to targetRoomId,
            "displayName" to displayName.trim().ifBlank { "Player" }.take(40),
            "headColor" to headColor,
            "torsoColor" to torsoColor,
            "legColor" to legColor,
            "accessory" to AvatarAccessory.fromId(accessory).id,
            "posX" to posX.coerceIn(-199.0, 199.0),
            "posY" to posY.coerceIn(-99.0, 199.0),
            "posZ" to posZ.coerceIn(-199.0, 199.0),
            "yaw" to yaw.coerceIn(-719.0, 719.0),
            "score" to score.coerceIn(0L, 1_000_000L),
            "checkpoint" to checkpoint.coerceIn(0L, 1000L),
            "animState" to safeAnim,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderColor: Long = 0xFF3B82F6L,
    val text: String = "",
    val msgType: String = "chat",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlobalMessage(
    @DocumentId val id: String = "",
    val channel: String = "global",
    val senderId: String = "",
    val senderName: String = "",
    val senderColor: Long = 0xFF3B82F6L,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
