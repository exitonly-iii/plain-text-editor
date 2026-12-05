package com.example.plaintexteditor.data.draft

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 草稿仓库：把“还没保存的修改”写进应用私有目录的 drafts 文件夹里。
 *
 * 为什么用哈希当文件名：原文件路径里可能有中文、空格、很长的目录名，
 * 直接拿来当文件名会出问题；SHA-256 出来的定长字符串最稳，还不会重名。
 *
 * 除了内容文件（<hash>.draft），还会写一个同名 .path 文件记住原始路径。
 * 这样工作区可以列出“哪些文件有未保存草稿”，并在重命名 / 删除时一起迁移或清理。
 *
 * @param legacyDirectory 旧版本把草稿放在缓存目录里；这里保留只读兼容，
 *                        读到旧草稿时仍能恢复，下一次保存会自动写到新位置。
 */
class DraftStore(
    private val draftDirectory: File,
    private val legacyDirectory: File? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    /** 把当前内容写成草稿（会覆盖上一个同名草稿） */
    suspend fun save(path: String, content: String): Result<Unit> = io {
        draftDirectory.mkdirs()
        val normalized = normalize(path)
        draftFile(normalized).writeText(content)
        // 记住原始路径，供“工作区里的未保存星号”和重命名迁移使用
        pathFile(normalized).writeText(normalized)
    }

    /** 读草稿；没有草稿时返回 null（不是错误） */
    suspend fun read(path: String): Result<String?> = io {
        val normalized = normalize(path)
        val primary = draftFile(normalized)
        when {
            primary.isFile -> primary.readText()
            else -> {
                val legacy = legacyDirectory?.let { File(it, hashName(normalized) + DRAFT_SUFFIX) }
                if (legacy?.isFile == true) legacy.readText() else null
            }
        }
    }

    /** 删草稿（用户保存了、或者选择放弃时调用） */
    suspend fun delete(path: String): Result<Unit> = io {
        deleteBlocking(normalize(path))
    }

    /** 有没有这个文件的草稿 */
    suspend fun exists(path: String): Boolean = io {
        val normalized = normalize(path)
        draftFile(normalized).isFile ||
            legacyDirectory?.let { File(it, hashName(normalized) + DRAFT_SUFFIX).isFile } == true
    }.getOrDefault(false)

    /** 列出所有有草稿的文件路径（工作区用星号标出“未保存”） */
    suspend fun listPaths(): Result<Set<String>> = io {
        val directory = draftDirectory
        if (!directory.isDirectory) {
            emptySet()
        } else {
            directory.listFiles { file -> file.isFile && file.name.endsWith(PATH_SUFFIX) }
                ?.mapNotNull { file ->
                    val path = runCatching { file.readText().trim() }.getOrNull().orEmpty()
                    if (path.isNotEmpty() && draftFile(path).isFile) path else null
                }
                ?.toSet()
                .orEmpty()
        }
    }

    /**
     * 文件 / 文件夹改名后，把草稿一起搬到新路径。
     * 文件夹改名时，它下面所有草稿都会按前缀迁移。
     */
    suspend fun migrate(oldPath: String, newPath: String): Result<Unit> = io {
        val oldPrefix = normalize(oldPath)
        val newPrefix = normalize(newPath)
        if (oldPrefix.isEmpty() || oldPrefix == newPrefix) {
            return@io
        }

        val directory = draftDirectory
        directory.listFiles { file -> file.isFile && file.name.endsWith(PATH_SUFFIX) }
            ?.forEach { pathSidecar ->
                val path = runCatching { pathSidecar.readText().trim() }.getOrNull().orEmpty()
                if (path != oldPrefix && !path.startsWith("$oldPrefix/")) return@forEach

                val source = draftFile(path)
                if (!source.isFile) return@forEach

                val targetPath = if (path == oldPrefix) {
                    newPrefix
                } else {
                    newPrefix + path.removePrefix(oldPrefix)
                }
                draftFile(targetPath).writeText(source.readText())
                pathFile(targetPath).writeText(targetPath)
                source.delete()
                pathSidecar.delete()
            }
        Unit
    }

    /** 删除某个文件 / 文件夹下面的所有草稿（删除文件时调用） */
    suspend fun deleteUnder(path: String): Result<Unit> = io {
        val prefix = normalize(path)
        if (prefix.isEmpty()) {
            return@io
        }
        draftDirectory.listFiles { file -> file.isFile && file.name.endsWith(PATH_SUFFIX) }
            ?.forEach { pathFile ->
                val path = runCatching { pathFile.readText().trim() }.getOrNull().orEmpty()
                if (path == prefix || path.startsWith("$prefix/")) {
                    draftFile(path).delete()
                    pathFile.delete()
                }
            }
        Unit
    }

    // ======================================================================
    // 内部工具
    // ======================================================================

    private fun draftFile(path: String): File =
        File(draftDirectory, hashName(path) + DRAFT_SUFFIX)

    private fun pathFile(path: String): File =
        File(draftDirectory, hashName(path) + PATH_SUFFIX)

    private fun deleteBlocking(path: String) {
        draftFile(path).delete()
        pathFile(path).delete()
        legacyDirectory?.let { directory ->
            File(directory, hashName(path) + DRAFT_SUFFIX).delete()
        }
    }

    private fun normalize(path: String): String =
        path.trim().replace('\\', '/').trim('/')

    private fun hashName(path: String): String = sha256(normalize(path))

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }
    }

    private suspend fun <T> io(block: suspend () -> T): Result<T> = withContext(ioDispatcher) {
        try {
            Result.success(block())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Result.failure(throwable)
        }
    }

    private companion object {
        const val DRAFT_SUFFIX = ".draft"
        const val PATH_SUFFIX = ".path"
    }
}
