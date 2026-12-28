package com.jm.sillydroid.data.update

import com.jm.sillydroid.core.model.update.AppUpdateRequestConfig
import com.jm.sillydroid.core.model.update.AvailableAppRelease
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal object SiteLatestReleaseParser {
    /**
     * 同时兼容两类更新元数据来源：
     * 1. 站点 latest.json 契约（JSONObject，含 status.code == ready）
     * 2. GitHub Releases API 契约（JSONArray `/releases` 或单个 Release JSONObject）
     */
    fun parseLatestAvailableRelease(
        latestReleaseState: JSONObject,
        config: AppUpdateRequestConfig
    ): AvailableAppRelease? {
        if (latestReleaseState.has("tag_name") && latestReleaseState.has("assets")) {
            return parseGitHubReleaseObject(
                release = latestReleaseState,
                config = config,
                fetchJsonObject = null
            )
        }

        val statusCode = latestReleaseState.optJSONObject("status")?.optString("code")?.trim().orEmpty()
        if (!statusCode.equals("ready", ignoreCase = true)) {
            return null
        }

        val release = latestReleaseState.optJSONObject("release") ?: return null
        if (!release.optString("buildType").trim().equals(config.buildType, ignoreCase = true)) {
            return null
        }

        val releaseTag = release.optString("tag").trim()
        val releaseTitle = release.optString("title").trim().ifBlank { releaseTag }
        val versionName = release.optString("versionName").trim()
        val hostVersion = release.optString("hostVersion").trim()
        val releaseNotesMarkdown = release.optTrimmedStringOrNull("notesMarkdown")
        val apk = release.optJSONObject("apk") ?: return null
        val apkAssetName = apk.optString("assetName").trim()
        val apkDownloadUrl = apk.optString("downloadUrl").trim()
        val apkSha256 = apk.optString("sha256").trim().lowercase(Locale.US)
        if (
            releaseTag.isBlank() ||
            releaseTitle.isBlank() ||
            versionName.isBlank() ||
            hostVersion.isBlank() ||
            apkAssetName.isBlank() ||
            apkDownloadUrl.isBlank() ||
            apkSha256.length != 64 ||
            !isAcceptableVersion(versionName, config)
        ) {
            return null
        }

        return AvailableAppRelease(
            releaseTag = releaseTag,
            releaseTitle = releaseTitle,
            versionName = versionName,
            hostVersion = hostVersion,
            releaseNotesMarkdown = releaseNotesMarkdown,
            apkAssetName = apkAssetName,
            apkDownloadUrl = apkDownloadUrl,
            apkSha256 = apkSha256
        )
    }

    fun parseGitHubReleasesArray(
        releases: JSONArray,
        config: AppUpdateRequestConfig,
        fetchJsonObject: (String) -> JSONObject
    ): AvailableAppRelease? {
        for (index in 0 until releases.length()) {
            val item = releases.optJSONObject(index) ?: continue
            if (item.optBoolean("draft", false)) {
                continue
            }
            val parsed = parseGitHubReleaseObject(
                release = item,
                config = config,
                fetchJsonObject = fetchJsonObject
            )
            if (parsed != null) {
                return parsed
            }
        }
        return null
    }

    fun parseGitHubReleaseObject(
        release: JSONObject,
        config: AppUpdateRequestConfig,
        fetchJsonObject: ((String) -> JSONObject)?
    ): AvailableAppRelease? {
        if (release.optBoolean("draft", false)) {
            return null
        }
        val assets = release.optJSONArray("assets") ?: return null
        var metadataUrl: String? = null
        val assetDownloadUrls = linkedMapOf<String, String>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val downloadUrl = asset.optString("browser_download_url").trim()
            if (name.isBlank() || downloadUrl.isBlank()) {
                continue
            }
            assetDownloadUrls[name] = downloadUrl
            if (metadataUrl == null && name.endsWith(".update.json", ignoreCase = true)) {
                metadataUrl = downloadUrl
            }
        }

        val resolvedMetadataUrl = metadataUrl ?: return null
        val metadata = fetchJsonObject?.let { loader ->
            runCatching { loader(resolvedMetadataUrl) }.getOrNull()
        } ?: return null

        val metaBuildType = metadata.optString("build_type").trim()
        if (metaBuildType.isNotBlank() && !metaBuildType.equals(config.buildType, ignoreCase = true)) {
            return null
        }

        val releaseTag = metadata.optString("release_tag").trim()
            .ifBlank { release.optString("tag_name").trim() }
        val releaseTitle = release.optString("name").trim().ifBlank { releaseTag }
        val versionName = metadata.optString("version_name").trim()
        val hostVersion = metadata.optString("host_version").trim()
        val apkAssetName = metadata.optString("apk_asset_name").trim()
        val apkDownloadUrl = assetDownloadUrls[apkAssetName].orEmpty()
        val apkSha256 = metadata.optString("apk_sha256").trim().lowercase(Locale.US)
        val releaseNotesMarkdown = sanitizeGitHubReleaseBody(release.optTrimmedStringOrNull("body"))

        if (
            releaseTag.isBlank() ||
            releaseTitle.isBlank() ||
            versionName.isBlank() ||
            hostVersion.isBlank() ||
            apkAssetName.isBlank() ||
            apkDownloadUrl.isBlank() ||
            apkSha256.length != 64 ||
            !isAcceptableVersion(versionName, config)
        ) {
            return null
        }

        return AvailableAppRelease(
            releaseTag = releaseTag,
            releaseTitle = releaseTitle,
            versionName = versionName,
            hostVersion = hostVersion,
            releaseNotesMarkdown = releaseNotesMarkdown,
            apkAssetName = apkAssetName,
            apkDownloadUrl = apkDownloadUrl,
            apkSha256 = apkSha256
        )
    }

    private fun isAcceptableVersion(candidateVersion: String, config: AppUpdateRequestConfig): Boolean {
        if (config.allowCurrentVersion) {
            return compareVersionNames(candidateVersion, config.currentVersionName) >= 0
        }
        return compareVersionNames(candidateVersion, config.currentVersionName) > 0
    }

    private fun sanitizeGitHubReleaseBody(rawBody: String?): String? {
        val body = rawBody?.trim()?.ifBlank { null } ?: return null
        val cleaned = body.replace(
            Regex("(?ms)^## (?:SillyDroid|心栈(?: Lite)?) Android APK[ \\t]*\\n.*?(?=^## |\\Z)"),
            ""
        ).trim()
        return cleaned.ifBlank { null }
    }

    private fun JSONObject.optTrimmedStringOrNull(name: String): String? {
        return (opt(name) as? String)?.trim()?.ifBlank { null }
    }

    internal fun compareVersionNames(left: String, right: String): Int {
        val leftTokens = left.split(Regex("[^0-9A-Za-z]+"))
            .filter { token -> token.isNotBlank() }
        val rightTokens = right.split(Regex("[^0-9A-Za-z]+"))
            .filter { token -> token.isNotBlank() }
        val maxSize = maxOf(leftTokens.size, rightTokens.size)
        for (index in 0 until maxSize) {
            val leftToken = leftTokens.getOrElse(index) { "0" }
            val rightToken = rightTokens.getOrElse(index) { "0" }
            val leftNumber = leftToken.toIntOrNull()
            val rightNumber = rightToken.toIntOrNull()
            val comparison = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> 1
                rightNumber != null -> -1
                else -> leftToken.compareTo(rightToken, ignoreCase = true)
            }
            if (comparison != 0) {
                return comparison
            }
        }
        return 0
    }
}
