package org.mlm.mages.platform

/** Read a UTF-8 text file, returning null if it does not exist or cannot be read. */
expect suspend fun readTextFileOrNull(path: String): String?

/** Write a UTF-8 text file, creating parent directories as needed. */
expect suspend fun writeTextFile(path: String, content: String)

/** Synchronously check whether a file exists at the given path. */
expect fun fileExists(path: String): Boolean
