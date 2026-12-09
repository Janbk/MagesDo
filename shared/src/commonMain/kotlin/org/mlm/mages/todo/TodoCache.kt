package org.mlm.mages.todo

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Simple in-memory cache for todo rooms.
 * This provides offline support and faster access to todo data.
 */
open class TodoCache {
    protected val mutex = Mutex()
    protected val cache = mutableMapOf<String, TodoRoom>()
    protected var lastSyncTimestamp: Long = 0

    /**
     * Save a todo room to cache
     */
    open suspend fun save(room: TodoRoom) {
        mutex.withLock {
            cache[room.roomId] = room
            lastSyncTimestamp = Clock.System.now().toEpochMilliseconds()
        }
    }

    /**
     * Save multiple todo rooms to cache
     */
    open suspend fun saveAll(rooms: List<TodoRoom>) {
        mutex.withLock {
            rooms.forEach { room ->
                cache[room.roomId] = room
            }
            lastSyncTimestamp = Clock.System.now().toEpochMilliseconds()
        }
    }

    /**
     * Get a todo room from cache
     */
    suspend fun get(roomId: String): TodoRoom? {
        return mutex.withLock {
            cache[roomId]
        }
    }

    /**
     * Get all todo rooms from cache
     */
    suspend fun getAll(): List<TodoRoom> {
        return mutex.withLock {
            cache.values.toList()
        }
    }

    /**
     * Remove a todo room from cache
     */
    open suspend fun remove(roomId: String) {
        mutex.withLock {
            cache.remove(roomId)
        }
    }

    /**
     * Clear all cached data
     */
    open suspend fun clear() {
        mutex.withLock {
            cache.clear()
        }
    }

    /**
     * Get the timestamp of the last sync
     */
    suspend fun getLastSyncTimestamp(): Long {
        return mutex.withLock {
            lastSyncTimestamp
        }
    }

    /**
     * Check if cache is stale (older than 5 minutes)
     */
    suspend fun isStale(): Boolean {
        val lastSync = getLastSyncTimestamp()
        val now = Clock.System.now().toEpochMilliseconds()
        return (now - lastSync) > 300000 // 5 minutes
    }
}
