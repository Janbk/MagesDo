package org.mlm.mages.todo

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.mlm.mages.platform.MagesPaths
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Persistent cache for todo rooms.
 * Saves todo data to a file and loads it on startup.
 * Uses JSON serialization for cross-platform compatibility.
 * Extends TodoCache to provide persistence on top of in-memory caching.
 */
class TodoPersistentCache(
    private val cacheFileName: String = "todo_cache.json",
    private val json: Json = Json { 
        prettyPrint = true
        ignoreUnknownKeys = true
    }
) : TodoCache() {
    private var loaded = false
    
    private val cacheDir: Path by lazy {
        Paths.get(MagesPaths.cacheDir())
    }
    
    private val cacheFile: Path by lazy {
        cacheDir.resolve(cacheFileName)
    }

    /**
     * Initialize the cache by loading from disk
     */
    suspend fun init() {
        mutex.withLock {
            if (loaded) return
            loaded = true
            loadFromDisk()
        }
    }

    /**
     * Load cache from disk
     */
    private suspend fun loadFromDisk() {
        if (!Files.exists(cacheFile)) return
        
        try {
            Files.newBufferedReader(cacheFile).use { reader ->
                val jsonString = reader.readText()
                val cachedData = json.decodeFromString<TodoCacheData>(jsonString)
                cachedData.rooms.forEach { room ->
                    cache[room.roomId] = room
                }
                lastSyncTimestamp = cachedData.lastSyncTimestamp
            }
        } catch (e: Exception) {
            // Failed to load cache, start fresh
            cache.clear()
            lastSyncTimestamp = 0
        }
    }

    /**
     * Save cache to disk
     */
    private suspend fun saveToDisk() {
        try {
            // Ensure cache directory exists
            Files.createDirectories(cacheDir)
            
            Files.newBufferedWriter(cacheFile).use { writer ->
                val cacheData = TodoCacheData(
                    rooms = cache.values.toList(),
                    lastSyncTimestamp = lastSyncTimestamp
                )
                val jsonString = json.encodeToString(cacheData)
                writer.write(jsonString)
            }
        } catch (e: Exception) {
            // Failed to save cache
        }
    }

    // Override save methods to persist to disk
    override suspend fun save(room: TodoRoom) {
        mutex.withLock {
            cache[room.roomId] = room
            lastSyncTimestamp = System.currentTimeMillis()
            saveToDisk()
        }
    }

    override suspend fun saveAll(rooms: List<TodoRoom>) {
        mutex.withLock {
            rooms.forEach { room ->
                cache[room.roomId] = room
            }
            lastSyncTimestamp = System.currentTimeMillis()
            saveToDisk()
        }
    }

    override suspend fun remove(roomId: String) {
        mutex.withLock {
            cache.remove(roomId)
            saveToDisk()
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            cache.clear()
            lastSyncTimestamp = 0
            saveToDisk()
        }
    }

    /**
     * Data class for serializing cache to disk
     */
    @kotlinx.serialization.Serializable
    private data class TodoCacheData(
        val rooms: List<TodoRoom>,
        val lastSyncTimestamp: Long
    )
}
