package com.riyadm.apkrepacker.legal

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The legal notices bundled in the APK, read from `assets/third_party/`. The build generates that
 * folder from the repository's `third_party/` catalog (see `third_party/README.md` and the
 * `generate*ThirdPartyNotices` tasks in app/build.gradle), and fails when a dependency, jar or
 * native library has no entry, so this screen always matches what the APK really contains.
 */
data class ThirdPartyNotices(
    val project: Project,
    val components: List<Component>,
) {

    /** The app itself: its own license, copyright lines and the GPL modification notice. */
    data class Project(
        val name: String,
        val copyright: List<String>,
        val notice: String,
        val modified: String?,
        val repository: String,
        val license: License,
    )

    data class Component(
        val id: String,
        val name: String,
        val version: String?,
        val kind: Kind,
        val url: String?,
        val sourceUrl: String?,
        val copyright: List<String>,
        val licenses: List<License>,
        val licenseNote: String?,
        val notices: List<Notice>,
        val modified: String?,
        val obligations: String?,
    )

    /** [file] is a path relative to `assets/third_party/`. */
    data class License(val spdx: String, val name: String, val file: String)

    /** A NOTICE or attribution file the component ships; [file] is relative to `assets/third_party/`. */
    data class Notice(val name: String, val file: String)

    /** How a component got into the app; also the order of the sections on screen. */
    enum class Kind(val key: String) {
        LIBRARY("library"),
        SOURCE("source"),
        NATIVE("native"),
        ASSET("asset"),
        TOOLCHAIN("toolchain");

        companion object {
            fun of(key: String): Kind = entries.firstOrNull { it.key == key } ?: LIBRARY
        }
    }

    companion object {
        const val ASSET_DIR = "third_party"
        private const val INDEX = "$ASSET_DIR/index.json"

        /** Reads the index. Call off the main thread. */
        fun load(context: Context): ThirdPartyNotices {
            val json = context.assets.open(INDEX).bufferedReader().use { JSONObject(it.readText()) }
            val project = json.getJSONObject("project").let { p ->
                Project(
                    name = p.getString("name"),
                    copyright = p.optJSONArray("copyright").strings(),
                    notice = p.getString("notice"),
                    modified = p.optStringOrNull("modified"),
                    repository = p.getString("repository"),
                    license = p.getJSONObject("license").toLicense(),
                )
            }
            val components = json.getJSONArray("components").objects().map { c ->
                Component(
                    id = c.getString("id"),
                    name = c.getString("name"),
                    version = c.optStringOrNull("version"),
                    kind = Kind.of(c.optString("kind")),
                    url = c.optStringOrNull("url"),
                    sourceUrl = c.optStringOrNull("sourceUrl"),
                    copyright = c.optJSONArray("copyright").strings(),
                    licenses = c.getJSONArray("licenses").objects().map { it.toLicense() },
                    licenseNote = c.optStringOrNull("licenseNote"),
                    notices = c.optJSONArray("notices")?.objects().orEmpty().map { Notice(it.getString("name"), it.getString("file")) },
                    modified = c.optStringOrNull("modified"),
                    obligations = c.optStringOrNull("obligations"),
                )
            }
            return ThirdPartyNotices(project, components)
        }

        /** The complete text of a license or notice file. Call off the main thread. */
        fun readText(context: Context, file: String): String =
            context.assets.open("$ASSET_DIR/$file").bufferedReader().use { it.readText() }

        private fun JSONObject.toLicense() = License(getString("spdx"), getString("name"), getString("file"))

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else List(length()) { getString(it) }

        private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
    }
}
