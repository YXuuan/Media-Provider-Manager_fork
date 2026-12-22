/*
 * Copyright 2021 Green Mushroom
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package me.gm.cleaner.plugin.model

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import me.gm.cleaner.plugin.xposed.util.MimeUtils
import java.util.concurrent.ConcurrentHashMap

data class Template(
    @field:SerializedName("template_name") val templateName: String,
    @field:SerializedName("hook_operation") val hookOperation: List<String>,
    @field:SerializedName("apply_to_app") val applyToApp: List<String>?,
    @field:SerializedName("permitted_media_types") val permittedMediaTypes: List<Int>?,
    @field:SerializedName("filter_path") val filterPath: List<String>?,
    /** When true, the template applies to every installed app and to apps installed later. */
    @field:SerializedName("apply_to_all_apps") val applyToAllApps: Boolean = false,
    /** "blacklist" hides selected albums; "whitelist" shows only selected albums; null disables album scope. */
    @field:SerializedName("album_mode") val albumMode: String? = null,
    @field:SerializedName("album_paths") val albumPaths: List<String>? = null,
) {
    companion object {
        val GSON: Gson = Gson()
        const val ALBUM_MODE_NONE = "none"
        const val ALBUM_MODE_BLACKLIST = "blacklist"
        const val ALBUM_MODE_WHITELIST = "whitelist"
    }

    /**
     * Later templates override earlier ones for the same app (field-level cascade).
     * null means "inherit from an earlier template"; an empty media-type list or albumMode "none"
     * explicitly clears the earlier restriction.
     */
    internal fun overlaidBy(later: Template): Template = copy(
        permittedMediaTypes = later.permittedMediaTypes ?: permittedMediaTypes,
        filterPath = later.filterPath ?: filterPath,
        albumMode = later.albumMode ?: albumMode,
        albumPaths = if (later.albumMode == ALBUM_MODE_NONE) null else later.albumPaths ?: albumPaths,
    )
}

class Templates(json: String?) {
    private val _values = mutableListOf<Template>()
    val values: List<Template>
        get() = _values

    // Thread-safe cache for filtered templates by (operation, packageName). Every MediaProvider
    // query reads this, so a hit must stay a single map lookup: no access-order bookkeeping here.
    private val filteredCache = ConcurrentHashMap<String, List<Template>>()

    companion object {
        private const val MAX_CACHE_SIZE = 200
        private val ALL_MEDIA_TYPES = (0..6).toSet()
    }

    init {
        if (!json.isNullOrEmpty()) {
            val parsed = Template.GSON.fromJson(json, Array<Template>::class.java)
                ?: throw IllegalArgumentException("Template document must be a JSON array")
            parsed.forEach { template ->
                require(template.templateName.isNotBlank()) { "Template name must not be blank" }
                require(template.hookOperation.isNotEmpty()) { "Template operation must not be empty" }
                require(template.hookOperation.all { it == "query" || it == "insert" }) {
                    "Unsupported template operation"
                }
                require(template.applyToApp?.none { it.isBlank() } != false) {
                    "Application package name must not be blank"
                }
                require(template.permittedMediaTypes?.all { it in 0..6 } != false) {
                    "Unsupported media type"
                }
                require(template.filterPath?.none { it.isBlank() } != false) {
                    "Filter path must not be blank"
                }
                require(
                    template.albumMode == null ||
                        template.albumMode == Template.ALBUM_MODE_NONE ||
                        template.albumMode == Template.ALBUM_MODE_BLACKLIST ||
                        template.albumMode == Template.ALBUM_MODE_WHITELIST,
                ) {
                    "Unsupported album mode"
                }
                require(template.albumPaths?.none { it.isBlank() } != false) {
                    "Album path must not be blank"
                }
            }
            require(parsed.map { it.templateName }.distinct().size == parsed.size) {
                "Template names must be unique"
            }
            _values.addAll(parsed)
        }
    }
    
    /**
     * Clear the cache. Should be called when templates are updated.
     */
    fun clearCache() = filteredCache.clear()

    fun getFilteredTemplates(operation: String, packageName: String): List<Template> {
        require(operation == "query" || operation == "insert") { "Unsupported operation: $operation" }
        val cacheKey = "$operation:$packageName"
        filteredCache[cacheKey]?.let { return it }
        // Later templates override earlier ones field by field; downstream hookers see one effective rule.
        val computed = _values.filter { template ->
            template.hookOperation.contains(operation) &&
                (template.applyToAllApps || template.applyToApp?.contains(packageName) == true)
        }.let { matched ->
            if (matched.isEmpty()) emptyList() else listOf(matched.reduce { acc, later -> acc.overlaidBy(later) })
        }
        // A bounded cache is enough: the key set is (operation x installed package), and dropping all
        // entries at the limit costs one extra filter pass per package instead of an O(n) queue walk
        // on every query.
        if (filteredCache.size >= MAX_CACHE_SIZE) filteredCache.clear()
        filteredCache[cacheKey] = computed
        return computed
    }

    fun shouldIntercept(
        templates: List<Template>,
        data: String?,
        mimeType: String?,
    ): Boolean {
        val permittedTypes = templates.asSequence()
            .map { it.permittedMediaTypes.orEmpty().toSet() }
            .filter { it.isNotEmpty() && it != ALL_MEDIA_TYPES }
            .flatten()
            .toSet()
        val mediaTypeRejected = mimeType != null && permittedTypes.isNotEmpty() &&
            MimeUtils.resolveMediaType(mimeType) !in permittedTypes
        val pathRejected = data != null && !AlbumPolicy.isAllowed(data, templates)
        return mediaTypeRejected || pathRejected
    }
}
