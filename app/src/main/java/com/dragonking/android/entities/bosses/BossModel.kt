package com.dragonking.android.entities.bosses

import android.content.res.AssetManager
import com.dragonking.android.entities.bosses.vorak.VorakAssetLoader
import java.io.File
import java.io.InputStream

/**
 * Metadata descriptor for a boss character stored under `entities/bosses/<boss-id>/`.
 */
data class BossDescriptor(
    val id: String,
    val displayName: String,
    val title: String,
    val assetRootPath: String,
    val animationsPath: String,
    val animationCount: Int
)

/**
 * Abstraction over Android APK [AssetManager] and local JVM workspace files
 * (`entities/bosses/...`) so boss loaders resolve paths uniformly on device and in unit tests.
 */
interface BossAssetPathResolver {
    fun exists(relativePath: String): Boolean
    fun open(relativePath: String): InputStream?
    fun list(relativeDir: String): List<String>
}

class AndroidAssetBossPathResolver(
    private val assetManager: AssetManager
) : BossAssetPathResolver {
    override fun exists(relativePath: String): Boolean {
        val normalized = relativePath.trimStart('/')
        return try {
            assetManager.open(normalized).use { true }
        } catch (_: Exception) {
            false
        }
    }

    override fun open(relativePath: String): InputStream? {
        val normalized = relativePath.trimStart('/')
        return try {
            assetManager.open(normalized)
        } catch (_: Exception) {
            null
        }
    }

    override fun list(relativeDir: String): List<String> {
        val normalized = relativeDir.trim('/')
        return try {
            assetManager.list(normalized)?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }
}

class WorkspaceFileBossPathResolver : BossAssetPathResolver {
    private val baseRoots = listOf(
        File("src/main/java/com/dragonking/android"),
        File("app/src/main/java/com/dragonking/android"),
        File("src/main/assets"),
        File("app/src/main/assets")
    )

    private fun resolveFile(relativePath: String): File? {
        val clean = relativePath.trimStart('/')
        for (root in baseRoots) {
            val candidate = File(root, clean)
            if (candidate.exists()) return candidate
        }
        return null
    }

    override fun exists(relativePath: String): Boolean = resolveFile(relativePath)?.isFile == true

    override fun open(relativePath: String): InputStream? =
        resolveFile(relativePath)?.takeIf { it.isFile }?.inputStream()

    override fun list(relativeDir: String): List<String> {
        val dir = resolveFile(relativeDir)?.takeIf { it.isDirectory } ?: return emptyList()
        return dir.list()?.sorted().orEmpty()
    }
}

class CompositeBossAssetPathResolver(
    private val resolvers: List<BossAssetPathResolver>
) : BossAssetPathResolver {
    override fun exists(relativePath: String): Boolean =
        resolvers.any { it.exists(relativePath) }

    override fun open(relativePath: String): InputStream? {
        for (resolver in resolvers) {
            val stream = resolver.open(relativePath)
            if (stream != null) return stream
        }
        return null
    }

    override fun list(relativeDir: String): List<String> {
        val merged = linkedSetOf<String>()
        for (resolver in resolvers) {
            merged.addAll(resolver.list(relativeDir))
        }
        return merged.toList()
    }
}

interface BossAssetBundle {
    val descriptor: BossDescriptor
    val resolvedAssetPaths: List<String>
    val animationCount: Int
    val isLoaded: Boolean
}

interface BossAssetLoader<out T : BossAssetBundle> {
    val descriptor: BossDescriptor
    fun load(resolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()): T
    fun isLoaded(): Boolean
    fun getCached(): T?
    fun clearCache()
}

/**
 * Extensible centralized registry for all boss characters stored under `entities/bosses/`.
 * Future bosses register their [BossDescriptor] and [BossAssetLoader] here.
 */
object BossRegistry {
    val VORAK = BossDescriptor(
        id = "VORAK",
        displayName = "VORAK",
        title = "The Abyssal King",
        assetRootPath = "entities/bosses/vorak",
        animationsPath = "entities/bosses/vorak/animations",
        animationCount = 13
    )

    private val entries = linkedMapOf<String, Pair<BossDescriptor, BossAssetLoader<*>>>(
        VORAK.id to (VORAK to VorakAssetLoader)
    )

    val all: List<BossDescriptor>
        @Synchronized get() = entries.values.map { it.first }

    @Synchronized
    fun register(descriptor: BossDescriptor, loader: BossAssetLoader<*>) {
        require(descriptor.id.isNotBlank()) { "Boss ID cannot be blank." }
        entries[descriptor.id] = descriptor to loader
    }

    @Synchronized
    fun getById(id: String): BossDescriptor? =
        entries[id]?.first ?: entries.values.firstOrNull {
            it.first.id.equals(id, ignoreCase = true)
        }?.first

    @Synchronized
    fun getLoader(id: String): BossAssetLoader<*>? =
        entries[id]?.second ?: entries.values.firstOrNull {
            it.first.id.equals(id, ignoreCase = true)
        }?.second

    fun loadBoss(
        id: String,
        resolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()
    ): BossAssetBundle {
        val loader = getLoader(id)
            ?: throw IllegalArgumentException("Unknown boss ID: '$id'")
        return loader.load(resolver)
    }

    fun preloadAll(
        resolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()
    ): Map<String, BossAssetBundle> {
        val snapshot = synchronized(this) { entries.entries.toList() }
        val loaded = LinkedHashMap<String, BossAssetBundle>(snapshot.size)
        for ((id, pair) in snapshot) {
            loaded[id] = pair.second.load(resolver)
        }
        return loaded
    }
}
