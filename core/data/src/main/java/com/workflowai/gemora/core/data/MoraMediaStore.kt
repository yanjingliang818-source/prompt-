package com.workflowai.gemora.core.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Owns all user-selected Mora media.  Picker Uris are never persisted: they are
 * copied into a short-lived staging session and only a relative app-private
 * path is committed to Room after the Mora save succeeds.
 */
class MoraMediaStore(context: Context) {
    enum class Kind { AVATAR, BACKGROUND }

    data class CommitResult(
        val avatarPath: String?,
        val backgroundPath: String?,
        val replacedPaths: List<String>,
        val createdPaths: List<String> = emptyList(),
    )

    private val appContext = context.applicationContext
    private val mediaRoot = File(appContext.filesDir, MEDIA_DIRECTORY)
    private val stagingRoot = File(appContext.cacheDir, STAGING_DIRECTORY)
    private val resolver: ContentResolver = appContext.contentResolver

    init {
        mediaRoot.mkdirs()
        stagingRoot.mkdirs()
        // Staging is deliberately disposable.  A process that was killed while
        // editing must not keep private photos forever.
        stagingRoot.listFiles().orEmpty()
            .filter { System.currentTimeMillis() - it.lastModified() > STAGING_TTL_MS }
            .forEach(::deleteRecursively)
    }

    fun createSession(): String {
        val id = UUID.randomUUID().toString()
        File(stagingRoot, id).mkdirs()
        return id
    }

    /** Copies the selected Uri and returns an opaque staging token. */
    fun stage(sessionId: String, kind: Kind, uri: Uri): String {
        val session = safeSession(sessionId)
        val extension = extensionFor(uri)
        val file = File(session, "${kind.name.lowercase()}-${UUID.randomUUID()}$extension")
        val input = resolver.openInputStream(uri) ?: throw IOException("无法读取所选图片")
        input.use { source -> file.outputStream().use { target -> source.copyTo(target, BUFFER_SIZE) } }
        if (file.length() <= 0L || file.length() > MAX_SOURCE_BYTES) {
            file.delete()
            throw IOException("图片为空或超过 25MB 限制")
        }
        return "@$STAGE_PREFIX/$sessionId/${file.name}"
    }

    /**
     * Moves staged files into a versioned product directory.  Callers should
     * update Room with the returned paths and then call [deletePaths] for old
     * files.  If Room fails, [deletePaths] can remove the newly committed files.
     */
    fun commit(
        sessionId: String,
        moraId: String,
        avatarToken: String?,
        backgroundToken: String?,
        removeAvatar: Boolean,
        removeBackground: Boolean,
        oldAvatarPath: String?,
        oldBackgroundPath: String?,
    ): CommitResult {
        val destination = File(mediaRoot, moraId).apply { mkdirs() }
        val replaced = mutableListOf<String>()
        var avatar = oldAvatarPath
        var background = oldBackgroundPath
        val newlyCommitted = mutableListOf<String>()
        try {
            if (removeAvatar) {
                avatar = null
                oldAvatarPath?.let(replaced::add)
            } else if (avatarToken?.startsWith("@$STAGE_PREFIX/") == true) {
                avatar = moveToken(sessionId, avatarToken, destination, Kind.AVATAR)
                newlyCommitted += avatar
                oldAvatarPath?.takeIf { it != avatar }?.let(replaced::add)
            }
            if (removeBackground) {
                background = null
                oldBackgroundPath?.let(replaced::add)
            } else if (backgroundToken?.startsWith("@$STAGE_PREFIX/") == true) {
                background = moveToken(sessionId, backgroundToken, destination, Kind.BACKGROUND)
                newlyCommitted += background
                oldBackgroundPath?.takeIf { it != background }?.let(replaced::add)
            }
            return CommitResult(avatar, background, replaced, newlyCommitted)
        } catch (error: Exception) {
            deletePaths(newlyCommitted)
            throw error
        } finally {
            discard(sessionId)
        }
    }

    fun discard(sessionId: String?) {
        if (sessionId.isNullOrBlank()) return
        val candidate = File(stagingRoot, sessionId)
        if (candidate.canonicalFile.parentFile == stagingRoot.canonicalFile) deleteRecursively(candidate)
    }

    /** Removes one uncommitted selection while keeping the editor session alive. */
    fun discardToken(sessionId: String, token: String?) {
        if (token?.startsWith("@$STAGE_PREFIX/") != true) return
        runCatching { stagedFile(sessionId, token) }.getOrNull()?.delete()
    }

    fun deletePaths(paths: Iterable<String>) {
        paths.forEach { relative ->
            val file = resolve(relative) ?: return@forEach
            deleteIfInsideRoot(file)
        }
    }

    fun deleteMora(moraId: String) {
        val directory = File(mediaRoot, moraId)
        if (directory.canonicalFile.parentFile == mediaRoot.canonicalFile) deleteRecursively(directory)
    }

    fun resolve(relativePath: String?): File? {
        if (relativePath.isNullOrBlank() || relativePath.startsWith("@")) return null
        val file = File(appContext.filesDir, relativePath)
        return file.takeIf {
            runCatching { it.canonicalFile.path.startsWith(mediaRoot.canonicalFile.path + File.separator) }.getOrDefault(false)
        }
    }

    private fun moveToken(sessionId: String, token: String, destination: File, kind: Kind): String {
        val source = stagedFile(sessionId, token)
        if (!source.exists()) throw IOException("暂存图片不存在")
        val extension = source.extension.takeIf(String::isNotBlank)?.let { ".$it" } ?: ".img"
        val target = File(destination, "${kind.name.lowercase()}-${UUID.randomUUID()}$extension")
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = false)
            source.delete()
        }
        return "$MEDIA_DIRECTORY/${destination.name}/${target.name}"
    }

    private fun stagedFile(sessionId: String, token: String): File {
        val relative = token.removePrefix("@$STAGE_PREFIX/")
        val parts = relative.split('/', '\\')
        if (parts.size != 2 || parts[0] != sessionId || parts[1].contains("..")) {
            throw IOException("无效的暂存图片")
        }
        val file = File(safeSession(sessionId), parts[1])
        if (file.canonicalFile.parentFile != safeSession(sessionId).canonicalFile) throw IOException("无效的暂存图片")
        return file
    }

    private fun safeSession(sessionId: String): File {
        require(sessionId.matches(SESSION_PATTERN)) { "无效的媒体会话" }
        return File(stagingRoot, sessionId).apply { mkdirs() }
    }

    private fun extensionFor(uri: Uri): String = when (resolver.getType(uri)?.lowercase()) {
        "image/png" -> ".png"
        "image/webp" -> ".webp"
        "image/heic", "image/heif" -> ".heic"
        else -> ".jpg"
    }

    private fun deleteIfInsideRoot(file: File) {
        if (runCatching { file.canonicalFile.path.startsWith(mediaRoot.canonicalFile.path + File.separator) }.getOrDefault(false)) {
            file.delete()
        }
    }

    private fun deleteRecursively(file: File) {
        file.listFiles().orEmpty().forEach(::deleteRecursively)
        file.delete()
    }

    companion object {
        private const val MEDIA_DIRECTORY = "mora-media"
        private const val STAGING_DIRECTORY = "mora-media-staging"
        private const val STAGE_PREFIX = "stage"
        private const val MAX_SOURCE_BYTES = 25L * 1024L * 1024L
        private const val BUFFER_SIZE = 32 * 1024
        private const val STAGING_TTL_MS = 24L * 60L * 60L * 1_000L
        private val SESSION_PATTERN = Regex("[0-9a-fA-F-]{36}")
    }
}
