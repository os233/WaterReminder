package com.example.waterreminder.data.remote

import android.content.SharedPreferences

/** 只保存可重新核对的身份，永远不持久化「已通过校验」标志。 */
internal data class UpdateDownloadSession(
    val id: Long,
    val file: String,
    val code: Int,
    val version: String,
    val digest: String,
    val started: Long
) {
    val url get() = officialApkUrl(version)

    internal fun owns(rowId: Long, source: String?, localPath: String?, target: String, pending: Boolean): Boolean =
        (id < 0 || rowId == id) && source == url &&
            (localPath == target || (pending && localPath == null && id >= 0))

    fun save(prefs: SharedPreferences): Boolean =
        prefs.edit().putLong("id", id).putString("file", file)
            .putInt("code", code).putString("name", version).putString("sha", digest)
            .putLong("started", started).commit()

    companion object {
        fun load(prefs: SharedPreferences): UpdateDownloadSession? {
            val file = prefs.getString("file", null) ?: return null
            val name = prefs.getString("name", null) ?: return null
            val sha = prefs.getString("sha", null) ?: return null
            if (!file.matches(Regex("water-[a-f0-9-]{36}[.]apk")) ||
                !isOfficialApk(name, officialApkUrl(name)) || !validDigest(sha)
            ) return null
            return UpdateDownloadSession(
                prefs.getLong("id", -1), file, prefs.getInt("code", 0), name,
                sha, prefs.getLong("started", 0)
            )
        }
    }
}

internal sealed interface DownloadState {
    data object Idle : DownloadState
    data object Downloading : DownloadState
    data object Ready : DownloadState
    data object Verifying : DownloadState
    data class Problem(val message: String) : DownloadState
}

internal fun packageMatches(
    session: UpdateDownloadSession, expectedPackage: String, archivePackage: String?,
    archiveCode: Long?, installedCode: Long, archiveVersion: String?
): Boolean = archivePackage == expectedPackage && archiveCode == session.code.toLong() &&
    archiveCode > installedCode && archiveVersion == session.version
