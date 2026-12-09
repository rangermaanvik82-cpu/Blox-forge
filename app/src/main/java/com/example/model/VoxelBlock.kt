package com.example.model

enum class BlockCategory(val label: String) {
    TERRAIN("Terrain"),
    NEON("Neon & Decor"),
    GAMEPLAY("Gameplay")
}

enum class BlockType(
    val id: Int,
    val displayName: String,
    val argb: Int,
    val isSolid: Boolean,
    val isGlowing: Boolean,
    val isTranslucent: Boolean,
    val category: BlockCategory,
    val badge: String = ""
) {
    AIR(0, "Air", 0x00000000, false, false, true, BlockCategory.TERRAIN),
    GRASS(1, "Grass", 0xFF22C55E.toInt(), true, false, false, BlockCategory.TERRAIN),
    DIRT(2, "Earth", 0xFF854D0E.toInt(), true, false, false, BlockCategory.TERRAIN),
    STONE(3, "Stone", 0xFF64748B.toInt(), true, false, false, BlockCategory.TERRAIN),
    WOOD(4, "Timber", 0xFFB45309.toInt(), true, false, false, BlockCategory.TERRAIN),
    BRICK(5, "Crimson Brick", 0xFFDC2626.toInt(), true, false, false, BlockCategory.TERRAIN),
    SAND(6, "Sandstone", 0xFFFDE047.toInt(), true, false, false, BlockCategory.TERRAIN),
    GLASS(7, "Sky Glass", 0x9938BDF8.toInt(), true, false, true, BlockCategory.NEON),
    NEON_CYAN(8, "Neon Cyan", 0xFF06B6D4.toInt(), true, true, false, BlockCategory.NEON),
    NEON_PINK(9, "Neon Pink", 0xFFEC4899.toInt(), true, true, false, BlockCategory.NEON),
    GOLD(10, "Gold Block", 0xFFF59E0B.toInt(), true, true, false, BlockCategory.NEON),
    OBSIDIAN(11, "Obsidian", 0xFF1E1B4B.toInt(), true, false, false, BlockCategory.TERRAIN),
    SPAWN_PAD(12, "Spawn Pad", 0xFF3B82F6.toInt(), true, true, false, BlockCategory.GAMEPLAY, "SPAWN"),
    CHECKPOINT(13, "Checkpoint", 0xFF10B981.toInt(), true, true, false, BlockCategory.GAMEPLAY, "SAVE"),
    JUMP_PAD(14, "Bounce Pad", 0xFFA855F7.toInt(), true, true, false, BlockCategory.GAMEPLAY, "BOOST"),
    LAVA(15, "Magma Hazard", 0xFFF97316.toInt(), false, true, false, BlockCategory.GAMEPLAY, "LAVA"),
    COIN(16, "Star Coin", 0xFFFACC15.toInt(), false, true, false, BlockCategory.GAMEPLAY, "COIN"),
    GOAL_PORTAL(17, "Goal Portal", 0xFF2DD4BF.toInt(), false, true, false, BlockCategory.GAMEPLAY, "GOAL");

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: Int): BlockType = byId[id] ?: STONE
        val placeableBlocks: List<BlockType> = entries.filter { it != AIR }
    }
}

data class VoxelCoord(val x: Int, val y: Int, val z: Int)

data class VoxelEntry(
    val x: Int,
    val y: Int,
    val z: Int,
    val type: BlockType
)

object VoxelCodec {
    const val MIN_XZ = -32
    const val MAX_XZ = 31
    const val MIN_Y = -8
    const val MAX_Y = 31

    fun inBounds(x: Int, y: Int, z: Int): Boolean =
        x in MIN_XZ..MAX_XZ && y in MIN_Y..MAX_Y && z in MIN_XZ..MAX_XZ

    fun packCoord(x: Int, y: Int, z: Int): Long {
        val ux = (x - MIN_XZ).toLong() and 0x3FL
        val uy = (y - MIN_Y).toLong() and 0x3FL
        val uz = (z - MIN_XZ).toLong() and 0x3FL
        return ux or (uy shl 6) or (uz shl 12)
    }

    fun packVoxel(x: Int, y: Int, z: Int, type: BlockType): Long {
        val coord = packCoord(x, y, z)
        val typeBits = (type.id.toLong() and 0xFFL) shl 18
        return coord or typeBits
    }

    fun unpackVoxel(packed: Long): VoxelEntry {
        val ux = (packed and 0x3FL).toInt()
        val uy = ((packed shr 6) and 0x3FL).toInt()
        val uz = ((packed shr 12) and 0x3FL).toInt()
        val typeId = ((packed shr 18) and 0xFFL).toInt()
        return VoxelEntry(
            x = ux + MIN_XZ,
            y = uy + MIN_Y,
            z = uz + MIN_XZ,
            type = BlockType.fromId(typeId)
        )
    }
}

class VoxelWorldMap(initialPacked: List<Long> = emptyList()) {
    private val map = HashMap<Long, BlockType>(initialPacked.size.coerceAtLeast(64))

    init {
        for (packed in initialPacked) {
            val entry = VoxelCodec.unpackVoxel(packed)
            if (entry.type != BlockType.AIR && VoxelCodec.inBounds(entry.x, entry.y, entry.z)) {
                map[VoxelCodec.packCoord(entry.x, entry.y, entry.z)] = entry.type
            }
        }
    }

    fun get(x: Int, y: Int, z: Int): BlockType {
        if (!VoxelCodec.inBounds(x, y, z)) return BlockType.AIR
        return map[VoxelCodec.packCoord(x, y, z)] ?: BlockType.AIR
    }

    fun set(x: Int, y: Int, z: Int, type: BlockType) {
        if (!VoxelCodec.inBounds(x, y, z)) return
        val key = VoxelCodec.packCoord(x, y, z)
        if (type == BlockType.AIR) {
            map.remove(key)
        } else {
            map[key] = type
        }
    }

    fun entries(): List<VoxelEntry> {
        val out = ArrayList<VoxelEntry>(map.size)
        for ((coordKey, block) in map) {
            val ux = (coordKey and 0x3FL).toInt()
            val uy = ((coordKey shr 6) and 0x3FL).toInt()
            val uz = ((coordKey shr 12) and 0x3FL).toInt()
            out.add(
                VoxelEntry(
                    x = ux + VoxelCodec.MIN_XZ,
                    y = uy + VoxelCodec.MIN_Y,
                    z = uz + VoxelCodec.MIN_XZ,
                    type = block
                )
            )
        }
        return out
    }

    fun toPackedList(limit: Int = 1500): List<Long> {
        val list = ArrayList<Long>(map.size.coerceAtMost(limit))
        for ((coordKey, block) in map) {
            if (list.size >= limit) break
            list.add(coordKey or ((block.id.toLong() and 0xFFL) shl 18))
        }
        return list
    }

    fun findSpawnPoint(): Triple<Float, Float, Float> {
        for (entry in entries()) {
            if (entry.type == BlockType.SPAWN_PAD) {
                return Triple(entry.x + 0.5f, entry.y + 1.2f, entry.z + 0.5f)
            }
        }
        // Fallback: find highest solid block near origin
        for (y in 20 downTo -6) {
            if (get(0, y, 0).isSolid) {
                return Triple(0.5f, y + 1.2f, 0.5f)
            }
        }
        return Triple(0.5f, 3.0f, 0.5f)
    }

    fun size(): Int = map.size

    fun copy(): VoxelWorldMap = VoxelWorldMap(toPackedList(1500))
}
