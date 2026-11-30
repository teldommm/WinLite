package com.winlator.cmod.components

import android.content.Context
import android.util.Log
import com.winlator.cmod.components.offline.OfflineTools
import com.winlator.cmod.core.TarCompressorUtils
import org.json.JSONObject
import java.io.File

/** One installable Windows component from the bundle shipped inside the APK. */
data class LocalComponent(
    val id: String,
    val title: String,
    val description: String,
    val overrides: List<String>,
    val size: Long,
    val legacyAsset: String? = null,
    val legacyFiles: Map<String, String> = emptyMap(),
    val sharedFiles: List<String> = emptyList(),
)

/**
 * The local component bundle: one tar.xz in assets, unpacked into the app's files directory on
 * first use. The catalog also references matching files from the existing wincomponents assets.
 */
object LocalComponents {
    private const val TAG = "LocalComponents"
    private const val ASSET = "components/bundle.tar.xz"
    private const val DIR = "components-bundle"
    private const val MARKER = ".ready"
    private const val SCHEMA = 2

    @Volatile
    private var cached: List<LocalComponent>? = null

    private fun dir(context: Context) = File(context.filesDir, DIR)

    /** The unpacked bundle directory, extracting it from assets first when needed. False on failure. */
    @Synchronized
    fun ensureReady(context: Context): Boolean {
        val root = dir(context)
        val marker = File(root, MARKER)
        val tmp = File(context.cacheDir, "components-bundle.tmp")
        return try {
            if (marker.isFile && marker.readText() == SCHEMA.toString()) return true
            Log.i(TAG, "extracting the component bundle")
            OfflineTools.deleteTree(root)
            check(!root.exists() && root.mkdirs()) { "Could not reset the component cache" }
            cached = null
            context.assets.open(ASSET).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (!TarCompressorUtils.extract(TarCompressorUtils.Type.XZ, tmp, root)) {
                Log.e(TAG, "bundle extraction failed")
                false
            } else {
                marker.writeText(SCHEMA.toString())
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "bundle extraction", e)
            false
        } finally {
            tmp.delete()
        }
    }

    /** All components from the bundle's components.json. Empty when the bundle is not ready. */
    fun list(context: Context): List<LocalComponent> {
        cached?.let { return it }
        if (!ensureReady(context)) return emptyList()
        val json = File(dir(context), "components.json")
        if (!json.isFile) return emptyList()
        return try {
            val catalog = JSONObject(json.readText())
            require(catalog.getInt("schema") == SCHEMA)
            val arr = catalog.getJSONArray("components")
            (0 until arr.length()).map { i ->
                val c = arr.getJSONObject(i)
                LocalComponent(
                    id = c.optString("id"),
                    title = c.optString("title"),
                    description = c.optString("description"),
                    overrides = c.optJSONArray("overrides")?.let { o -> (0 until o.length()).map { k -> o.getString(k) } } ?: emptyList(),
                    size = c.optLong("size"),
                    legacyAsset = c.optString("legacyAsset").ifEmpty { null },
                    legacyFiles = c.optJSONObject("legacyFiles")?.let { files ->
                        files.keys().asSequence().associateWith { files.getString(it) }
                    }.orEmpty(),
                    sharedFiles = c.optJSONArray("sharedFiles")?.let { files ->
                        List(files.length()) { files.getString(it) }
                    }.orEmpty(),
                )
            }.also { cached = it }
        } catch (e: Exception) {
            Log.w(TAG, "components.json", e)
            emptyList()
        }
    }

    /** Resolves every prefix-relative destination before the installer starts writing. */
    fun files(context: Context, component: LocalComponent, staging: File?): Map<String, File> {
        val root = dir(context)
        val local = File(root, component.id)
        val files = OfflineTools.walkFiles(local).associateBy { it.relativeTo(local).invariantSeparatorsPath }.toMutableMap()
        for (path in component.sharedFiles) files[path] = File(root, "shared/$path")
        component.legacyAsset?.let { asset ->
            val temp = requireNotNull(staging)
            val destinations = component.legacyFiles.entries.associate { (target, source) -> source to File(temp, target) }
            val base = temp.absolutePath + File.separator
            val extracted = TarCompressorUtils.extract(
                TarCompressorUtils.Type.ZSTD, context, "wincomponents/$asset.tzst", temp
            ) { file, _ ->
                destinations[file.absolutePath.removePrefix(base).removePrefix("./")]?.also { target ->
                    target.parentFile?.mkdirs()
                }
            }
            check(extracted) { "Could not read Windows component asset: $asset" }
            for (path in component.legacyFiles.keys) files[path] = File(temp, path)
        }
        check(files.isNotEmpty() && files.values.all { it.isFile }) { "Missing files for ${component.id}" }
        return files.toSortedMap()
    }
}
