package com.ferris.browser.engine

import android.content.Context
import com.ferris.browser.Storage
import com.ferris.browser.core.RrfCore
import org.json.JSONObject

/**
 * Extensions.
 *
 * A bundled extension is a folder in `assets/ext/<id>/` with a real
 * `manifest.json`, a popup page and content scripts. The host parses the JSON (that
 * is platform work), hands the core a flat manifest wire, and the core decides
 * whether the manifest is legal, what risk it carries, and — per page — which
 * content scripts may run. Nothing about permissions is hard-coded in Kotlin.
 */
class Extensions(private val context: Context, private val storage: Storage) {

    data class Entry(
        val id: String,
        val name: String,
        val version: String,
        val risk: String,
        val popup: String,
        val description: String,
        val manifestWire: String,
        val permissions: List<String>,
        val hosts: List<String>,
    ) {
        val bundled: Boolean get() = id.startsWith("rrf.")
    }

    private val catalogueCache = LinkedHashMap<String, Entry>()

    /** Every extension shipped in the APK, with the core's verdict attached. */
    fun catalogue(): List<Entry> {
        if (catalogueCache.isNotEmpty()) return catalogueCache.values.toList()
        val root = context.assets
        val ids = try {
            root.list("ext")?.filter { !it.endsWith(".js") && !it.endsWith(".txt") } ?: emptyList()
        } catch (t: Throwable) {
            emptyList()
        }
        for (id in ids) {
            val entry = load(id) ?: continue
            catalogueCache[id] = entry
        }
        return catalogueCache.values.toList()
    }

    private fun load(id: String): Entry? {
        val json = try {
            context.assets.open("ext/$id/manifest.json").bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            return null
        }
        val manifest = try {
            JSONObject(json)
        } catch (t: Throwable) {
            return null
        }
        val name = manifest.optString("name", id)
        val version = manifest.optString("version", "1.0")
        val mv = manifest.optString("manifest_version", "3")
        val description = manifest.optString("description", "")

        val permissions = mutableListOf<String>()
        manifest.optJSONArray("permissions")?.let { arr ->
            for (i in 0 until arr.length()) permissions.add(arr.optString(i))
        }
        val hosts = mutableListOf<String>()
        manifest.optJSONArray("host_permissions")?.let { arr ->
            for (i in 0 until arr.length()) hosts.add(arr.optString(i))
        }

        val popup = manifest.optJSONObject("action")?.optString("default_popup", "") ?: ""

        var contentJs = ""
        var contentCss = ""
        val matches = mutableListOf<String>()
        var runAt = "document_idle"
        manifest.optJSONArray("content_scripts")?.let { scripts ->
            val first = scripts.optJSONObject(0)
            if (first != null) {
                first.optJSONArray("js")?.let { arr ->
                    contentJs = (0 until arr.length()).joinToString(",") { arr.optString(it) }
                }
                first.optJSONArray("css")?.let { arr ->
                    contentCss = (0 until arr.length()).joinToString(",") { arr.optString(it) }
                }
                first.optJSONArray("matches")?.let { arr ->
                    for (i in 0 until arr.length()) matches.add(arr.optString(i))
                }
                runAt = first.optString("run_at", "document_idle")
            }
        }

        // The flat wire the core validates. Keys it does not know are ignored.
        val wire = buildString {
            appendLine("id=$id")
            appendLine("name=$name")
            appendLine("version=$version")
            appendLine("manifest_version=$mv")
            appendLine("permissions=${permissions.joinToString(",").lowercase()}")
            appendLine("hosts=${hosts.joinToString("|")}")
            appendLine("popup=$popup")
            appendLine("content_js=$contentJs")
            appendLine("content_css=$contentCss")
            appendLine("matches=${matches.joinToString("|")}")
            appendLine("run_at=$runAt")
        }.trim()

        val summary = RrfCore.summary(wire)
        val fields = summary.split("\t")
        val ok = fields.getOrNull(0) == "ok"
        val risk = if (ok) fields.getOrNull(4) ?: "medium" else "invalid"
        val validPopup = if (ok) fields.getOrNull(6) ?: popup else popup

        return Entry(
            id = id,
            name = name,
            version = version,
            risk = risk,
            popup = validPopup,
            description = description,
            manifestWire = wire,
            permissions = permissions,
            hosts = hosts,
        )
    }

    fun installed(): List<Entry> = catalogue().filter { storage.installedIds().contains(it.id) }

    fun isInstalled(id: String): Boolean = storage.installedIds().contains(id)

    fun install(id: String) {
        storage.install(id)
    }

    fun uninstall(id: String) {
        storage.uninstall(id)
    }

    /** Manifests of installed extensions, `---`-separated, for injection planning. */
    fun manifestsWire(): String {
        if (!storage.extensionsEnabled) return ""
        return installed().joinToString("\n---\n") { it.manifestWire }
    }

    fun popupFor(id: String): String? {
        val entry = catalogue().firstOrNull { it.id == id } ?: return null
        if (entry.popup.isBlank()) return null
        return "file:///android_asset/ext/$id/${entry.popup}"
    }

    fun assetPath(id: String, file: String): String = "ext/$id/$file"

    fun readAsset(path: String): String = try {
        context.assets.open(path).bufferedReader().use { it.readText() }
    } catch (t: Throwable) {
        ""
    }

    /** The `chrome.*` shim injected before any content script. */
    fun shim(): String = readAsset("ext/shim.js")

    /** `content.js,other.js` from a manifest field. */
    fun assetsFor(id: String, field: String): List<String> =
        field.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /** May this extension touch this URL? Decided by the core, not here. */
    fun canAccess(entry: Entry, url: String): Boolean =
        entry.hosts.any { RrfCore.matchPattern(it, url) }

    /** Content scripts the core says should run on this page. */
    fun injectionsFor(url: String): List<RrfCore.Injection> =
        RrfCore.injections(url, manifestsWire())
}
