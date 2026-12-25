package edu.amrita.allinone.data

import android.content.Context
import edu.amrita.allinone.model.normalizeAumsCode
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Offline Amrita B.Tech & M.Tech course-code → title lookup (7,165 codes).
 * Catalog compiled by ash0729/amrita-attendance (MIT License) from published Amrita curricula.
 */
object CourseCatalog {
    @Volatile
    private var cache: Map<String, String>? = null

    fun warmUp(context: Context) {
        if (cache != null) return
        synchronized(this) {
            if (cache != null) return
            val map = HashMap<String, String>(8192)
            try {
                context.assets.open("course-lookup.json").use { stream ->
                    BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
                        val raw = reader.readText()
                        val obj = JSONObject(raw)
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = obj.optString(k).trim()
                            if (v.isNotEmpty()) map[k] = v
                        }
                    }
                }
            } catch (_: Exception) {
                // Non-fatal: portal/AUMS titles still work if catalog asset is unavailable.
            }
            cache = map
        }
    }

    /** Returns the catalog title for [rawCode], or null if not found. */
    fun lookup(rawCode: String?): String? {
        val code = normalizeAumsCode(rawCode)
        if (code.isEmpty()) return null
        return cache?.get(code)
    }

    /** Resolves official title first, falling back to the offline catalog, then the code itself. */
    fun resolveTitle(rawCode: String?, officialTitle: String?): String {
        val cleanOfficial = officialTitle?.trim().orEmpty()
        val code = normalizeAumsCode(rawCode)
        if (cleanOfficial.isNotEmpty() && !cleanOfficial.equals(code, ignoreCase = true)) {
            return cleanOfficial
        }
        return lookup(code) ?: cleanOfficial.ifBlank { code }
    }
}
