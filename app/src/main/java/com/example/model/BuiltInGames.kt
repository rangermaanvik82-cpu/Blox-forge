package com.example.model

import androidx.annotation.DrawableRes
import com.example.R

data class BuiltInGame(
    val id: String,
    val title: String,
    val subtitle: String,
    val genre: WorldGenre,
    val skyTheme: SkyTheme,
    val maxPlayers: Int,
    @DrawableRes val thumbnailRes: Int,
    val rating: String,
    val activeTag: String,
    val isCombatEnabled: Boolean = false,
    val isSandboxBuildEnabled: Boolean = false,
    val builder: () -> VoxelWorldMap
)

enum class StudioTemplate(val id: String, val title: String, val description: String, val genre: WorldGenre, val skyTheme: SkyTheme) {
    OBBY("tpl_obby", "Sky Obby Starter", "Floating parkour platforms with jump pad & goal", WorldGenre.OBBY, SkyTheme.TWILIGHT),
    ARENA("tpl_arena", "Laser Arena Starter", "Symmetric battleground with cover blocks", WorldGenre.ARENA, SkyTheme.CYBER),
    ISLAND("tpl_island", "Floating Island", "Scenic grassy island with trees & crystal", WorldGenre.TYCOON, SkyTheme.DAYLIGHT),
    BLANK("tpl_blank", "Flat Sandbox Grid", "Clean stone baseplate ready to sculpt", WorldGenre.SANDBOX, SkyTheme.SUNSET);

    fun buildMap(): VoxelWorldMap = when (this) {
        OBBY -> BuiltInGames.buildObbyStarterTemplate()
        ARENA -> BuiltInGames.buildArenaStarterTemplate()
        ISLAND -> BuiltInGames.buildIslandTemplate()
        BLANK -> BuiltInGames.buildBlankTemplate()
    }
}

object BuiltInGames {

    val catalog: List<BuiltInGame> = listOf(
        BuiltInGame(
            id = "builtin_sky_obby",
            title = "Skyline Mega Obby",
            subtitle = "Parkour across floating neon towers, bounce pads & magma pits",
            genre = WorldGenre.OBBY,
            skyTheme = SkyTheme.TWILIGHT,
            maxPlayers = 12,
            thumbnailRes = R.drawable.img_thumb_obby,
            rating = "98%",
            activeTag = "HOT",
            builder = ::buildSkyObby
        ),
        BuiltInGame(
            id = "builtin_laser_arena",
            title = "Neon Laser Arena",
            subtitle = "3D cyber voxel combat with laser blasters, bridges & crystal spire",
            genre = WorldGenre.ARENA,
            skyTheme = SkyTheme.CYBER,
            maxPlayers = 10,
            thumbnailRes = R.drawable.img_thumb_arena,
            rating = "96%",
            activeTag = "PVP",
            isCombatEnabled = true,
            builder = ::buildLaserArena
        ),
        BuiltInGame(
            id = "builtin_crystal_tycoon",
            title = "Crystal Island Tycoon",
            subtitle = "Explore lush floating islands, mine gold crystals & climb the spire",
            genre = WorldGenre.TYCOON,
            skyTheme = SkyTheme.DAYLIGHT,
            maxPlayers = 12,
            thumbnailRes = R.drawable.img_thumb_city,
            rating = "95%",
            activeTag = "CO-OP",
            builder = ::buildCrystalTycoon
        ),
        BuiltInGame(
            id = "builtin_lava_survival",
            title = "Lava Floor Survival",
            subtitle = "Leap between safe voxel pillars above a bubbling magma sea",
            genre = WorldGenre.OBBY,
            skyTheme = SkyTheme.SUNSET,
            maxPlayers = 12,
            thumbnailRes = R.drawable.img_thumb_obby,
            rating = "94%",
            activeTag = "SURVIVAL",
            builder = ::buildLavaSurvival
        ),
        BuiltInGame(
            id = "builtin_castle_siege",
            title = "Castle Siege Wars",
            subtitle = "Storm twin stone fortresses across the canyon skybridge",
            genre = WorldGenre.ARENA,
            skyTheme = SkyTheme.DAYLIGHT,
            maxPlayers = 12,
            thumbnailRes = R.drawable.img_thumb_arena,
            rating = "93%",
            activeTag = "TEAM",
            isCombatEnabled = true,
            builder = ::buildCastleSiege
        ),
        BuiltInGame(
            id = "builtin_starlight_city",
            title = "Starlight City Sandbox",
            subtitle = "Hang out, chat & build live voxel creations in a neon plaza",
            genre = WorldGenre.SANDBOX,
            skyTheme = SkyTheme.TWILIGHT,
            maxPlayers = 16,
            thumbnailRes = R.drawable.img_thumb_city,
            rating = "97%",
            activeTag = "BUILD",
            isSandboxBuildEnabled = true,
            builder = ::buildStarlightCity
        )
    )

    fun findById(id: String): BuiltInGame? = catalog.firstOrNull { it.id == id }

    private fun fillBox(map: VoxelWorldMap, x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, type: BlockType) {
        for (x in minOf(x1, x2)..maxOf(x1, x2)) {
            for (y in minOf(y1, y2)..maxOf(y1, y2)) {
                for (z in minOf(z1, z2)..maxOf(z1, z2)) {
                    map.set(x, y, z, type)
                }
            }
        }
    }

    private fun buildSkyObby(): VoxelWorldMap {
        val m = VoxelWorldMap()
        // Start platform
        fillBox(m, -2, 0, -2, 2, 0, 2, BlockType.STONE)
        m.set(0, 0, 0, BlockType.SPAWN_PAD)
        m.set(-2, 1, -2, BlockType.NEON_CYAN)
        m.set(2, 1, -2, BlockType.NEON_CYAN)

        // Stage 1: Stepping stones
        for (i in 1..4) {
            val z = i * 3 + 1
            val x = if (i % 2 == 0) 1 else -1
            fillBox(m, x - 1, i - 1, z, x + 1, i - 1, z + 1, if (i % 2 == 0) BlockType.NEON_CYAN else BlockType.NEON_PINK)
            m.set(x, i, z, BlockType.COIN)
        }

        // Lava hazard strip beneath stage 1
        fillBox(m, -3, -2, 3, 3, -2, 14, BlockType.LAVA)

        // Checkpoint 1 + Bounce Pad
        fillBox(m, -2, 4, 15, 2, 4, 18, BlockType.OBSIDIAN)
        m.set(0, 4, 16, BlockType.CHECKPOINT)
        m.set(0, 4, 18, BlockType.JUMP_PAD)

        // Elevated Sky Bridge
        fillBox(m, -1, 8, 21, 1, 8, 28, BlockType.GLASS)
        m.set(-1, 8, 22, BlockType.NEON_CYAN)
        m.set(1, 8, 22, BlockType.NEON_CYAN)
        m.set(0, 9, 24, BlockType.COIN)
        m.set(0, 9, 26, BlockType.COIN)

        // Final Golden Summit
        fillBox(m, -3, 9, 29, 3, 9, 31, BlockType.GOLD)
        m.set(0, 10, 30, BlockType.GOAL_PORTAL)
        return m
    }

    private fun buildLaserArena(): VoxelWorldMap {
        val m = VoxelWorldMap()
        // Main Cyber Floor (-11..11)
        fillBox(m, -10, 0, -10, 10, 0, 10, BlockType.OBSIDIAN)
        // Neon perimeter trim
        for (i in -10..10) {
            m.set(i, 0, -10, BlockType.NEON_CYAN)
            m.set(i, 0, 10, BlockType.NEON_PINK)
            m.set(-10, 0, i, BlockType.NEON_CYAN)
            m.set(10, 0, i, BlockType.NEON_PINK)
        }
        m.set(0, 0, -8, BlockType.SPAWN_PAD)

        // Central Spire + Jump Pads
        fillBox(m, -2, 1, -2, 2, 1, 2, BlockType.STONE)
        m.set(0, 2, 0, BlockType.GOLD)
        m.set(0, 3, 0, BlockType.COIN)
        m.set(-3, 0, 0, BlockType.JUMP_PAD)
        m.set(3, 0, 0, BlockType.JUMP_PAD)

        // Cover Towers (4 quadrants)
        for (sx in listOf(-6, 6)) {
            for (sz in listOf(-6, 6)) {
                fillBox(m, sx - 1, 1, sz - 1, sx + 1, 2, sz + 1, BlockType.STONE)
                m.set(sx, 3, sz, if (sz < 0) BlockType.NEON_CYAN else BlockType.NEON_PINK)
                m.set(sx, 4, sz, BlockType.COIN)
            }
        }
        // Upper sniper skywalk
        fillBox(m, -8, 4, -1, -8, 4, 1, BlockType.GLASS)
        fillBox(m, 8, 4, -1, 8, 4, 1, BlockType.GLASS)
        return m
    }

    private fun buildCrystalTycoon(): VoxelWorldMap {
        val m = VoxelWorldMap()
        // Lush Island Base
        fillBox(m, -9, -1, -9, 9, -1, 9, BlockType.DIRT)
        fillBox(m, -9, 0, -9, 9, 0, 9, BlockType.GRASS)
        m.set(0, 0, -6, BlockType.SPAWN_PAD)

        // Crystal Mine Cave corner
        fillBox(m, 4, 1, 4, 8, 3, 8, BlockType.STONE)
        fillBox(m, 5, 1, 5, 7, 2, 7, BlockType.AIR)
        m.set(6, 1, 6, BlockType.GOLD)
        m.set(6, 2, 6, BlockType.COIN)
        m.set(5, 1, 7, BlockType.NEON_CYAN)

        // Voxel Trees
        for ((tx, tz) in listOf(-6 to -5, -7 to 5, 6 to -6)) {
            fillBox(m, tx, 1, tz, tx, 3, tz, BlockType.WOOD)
            fillBox(m, tx - 1, 4, tz - 1, tx + 1, 5, tz + 1, BlockType.GRASS)
        }

        // Gold Tycoon Tower
        fillBox(m, -2, 1, 2, 2, 1, 6, BlockType.WOOD)
        fillBox(m, -1, 2, 3, 1, 5, 5, BlockType.GOLD)
        m.set(0, 6, 4, BlockType.COIN)
        m.set(0, 1, 1, BlockType.JUMP_PAD)
        m.set(0, 6, 5, BlockType.GOAL_PORTAL)
        return m
    }

    private fun buildLavaSurvival(): VoxelWorldMap {
        val m = VoxelWorldMap()
        // Magma sea floor
        fillBox(m, -11, -1, -11, 11, -1, 11, BlockType.LAVA)
        // Center safe hub
        fillBox(m, -2, 0, -2, 2, 1, 2, BlockType.STONE)
        m.set(0, 1, 0, BlockType.SPAWN_PAD)

        // Safe pillars around the magma
        val pillars = listOf(
            Triple(-6, 2, -5), Triple(6, 2, -5),
            Triple(-7, 3, 2), Triple(7, 3, 2),
            Triple(-4, 4, 7), Triple(4, 4, 7),
            Triple(0, 5, 9)
        )
        for ((px, py, pz) in pillars) {
            fillBox(m, px - 1, 0, pz - 1, px + 1, py, pz + 1, BlockType.OBSIDIAN)
            m.set(px, py + 1, pz, BlockType.COIN)
        }
        m.set(0, 1, 2, BlockType.JUMP_PAD)
        m.set(-6, 2, -4, BlockType.JUMP_PAD)
        m.set(6, 2, -4, BlockType.JUMP_PAD)
        m.set(0, 6, 9, BlockType.GOAL_PORTAL)
        return m
    }

    private fun buildCastleSiege(): VoxelWorldMap {
        val m = VoxelWorldMap()
        // North Fortress (Coral)
        fillBox(m, -7, 0, -12, 7, 0, -5, BlockType.GRASS)
        fillBox(m, -5, 1, -11, 5, 3, -7, BlockType.BRICK)
        fillBox(m, -3, 1, -10, 3, 3, -8, BlockType.AIR)
        m.set(0, 0, -6, BlockType.SPAWN_PAD)
        m.set(0, 1, -9, BlockType.COIN)

        // Canyon Bridge
        fillBox(m, -2, 0, -4, 2, 0, 4, BlockType.WOOD)
        m.set(0, 1, 0, BlockType.COIN)
        m.set(-2, 1, 0, BlockType.NEON_CYAN)
        m.set(2, 1, 0, BlockType.NEON_PINK)

        // South Fortress (Stone/Cyan)
        fillBox(m, -7, 0, 5, 7, 0, 12, BlockType.GRASS)
        fillBox(m, -5, 1, 7, 5, 3, 11, BlockType.STONE)
        fillBox(m, -3, 1, 8, 3, 3, 10, BlockType.AIR)
        m.set(0, 1, 9, BlockType.GOLD)
        m.set(0, 2, 9, BlockType.GOAL_PORTAL)
        return m
    }

    private fun buildStarlightCity(): VoxelWorldMap {
        val m = VoxelWorldMap()
        // City Plaza Base
        fillBox(m, -10, 0, -10, 10, 0, 10, BlockType.STONE)
        fillBox(m, -3, 0, -3, 3, 0, 3, BlockType.NEON_CYAN)
        m.set(0, 0, 0, BlockType.SPAWN_PAD)

        // Skyscrapers
        fillBox(m, -9, 1, -9, -6, 7, -6, BlockType.OBSIDIAN)
        m.set(-7, 8, -7, BlockType.NEON_PINK)
        fillBox(m, 6, 1, -9, 9, 6, -6, BlockType.GLASS)
        m.set(7, 7, -7, BlockType.GOLD)
        fillBox(m, -9, 1, 6, -6, 5, 9, BlockType.BRICK)
        fillBox(m, 6, 1, 6, 9, 8, 9, BlockType.OBSIDIAN)
        m.set(7, 9, 7, BlockType.NEON_CYAN)

        // Park & fountain
        fillBox(m, -2, 0, 6, 2, 0, 9, BlockType.GRASS)
        m.set(0, 1, 8, BlockType.JUMP_PAD)
        m.set(0, 3, 0, BlockType.COIN)
        return m
    }

    fun buildObbyStarterTemplate(): VoxelWorldMap {
        val m = VoxelWorldMap()
        fillBox(m, -2, 0, -2, 2, 0, 2, BlockType.STONE)
        m.set(0, 0, 0, BlockType.SPAWN_PAD)
        fillBox(m, -1, 1, 4, 1, 1, 6, BlockType.NEON_CYAN)
        m.set(0, 1, 5, BlockType.JUMP_PAD)
        fillBox(m, -2, 4, 9, 2, 4, 12, BlockType.GOLD)
        m.set(0, 5, 11, BlockType.GOAL_PORTAL)
        return m
    }

    fun buildArenaStarterTemplate(): VoxelWorldMap {
        val m = VoxelWorldMap()
        fillBox(m, -7, 0, -7, 7, 0, 7, BlockType.OBSIDIAN)
        m.set(0, 0, -5, BlockType.SPAWN_PAD)
        fillBox(m, -4, 1, -1, -3, 2, 1, BlockType.NEON_CYAN)
        fillBox(m, 3, 1, -1, 4, 2, 1, BlockType.NEON_PINK)
        m.set(0, 1, 0, BlockType.COIN)
        return m
    }

    fun buildIslandTemplate(): VoxelWorldMap {
        val m = VoxelWorldMap()
        fillBox(m, -5, -1, -5, 5, -1, 5, BlockType.DIRT)
        fillBox(m, -5, 0, -5, 5, 0, 5, BlockType.GRASS)
        m.set(0, 0, 0, BlockType.SPAWN_PAD)
        fillBox(m, 3, 1, 3, 3, 3, 3, BlockType.WOOD)
        fillBox(m, 2, 4, 2, 4, 5, 4, BlockType.GRASS)
        m.set(-3, 1, -3, BlockType.GOLD)
        return m
    }

    fun buildBlankTemplate(): VoxelWorldMap {
        val m = VoxelWorldMap()
        fillBox(m, -6, 0, -6, 6, 0, 6, BlockType.STONE)
        m.set(0, 0, 0, BlockType.SPAWN_PAD)
        return m
    }
}
