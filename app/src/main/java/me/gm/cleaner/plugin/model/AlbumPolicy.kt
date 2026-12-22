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

import me.gm.cleaner.plugin.xposed.util.FileUtils

/**
 * Shared album visibility rules used by both the Xposed query/insert hooks and unit tests.
 *
 * Blacklist entries (plain `filter_path` plus albums selected in blacklist mode) hide their
 * directories and descendants. Whitelist entries are unioned across all templates so a second
 * whitelist template never cancels the first; when any whitelist exists, only files inside those
 * directories remain visible.
 */
object AlbumPolicy {
    fun blacklistPaths(templates: List<Template>): List<String> = templates.asSequence()
        .flatMap { template ->
            val explicit = template.filterPath.orEmpty().asSequence()
            val albums = if (template.albumMode == Template.ALBUM_MODE_BLACKLIST) {
                template.albumPaths.orEmpty().asSequence()
            } else {
                emptySequence()
            }
            (explicit + albums)
        }
        .map(FileUtils::normalizePath)
        .distinct()
        .toList()

    fun whitelistPaths(templates: List<Template>): List<String> = templates.asSequence()
        .filter { it.albumMode == Template.ALBUM_MODE_WHITELIST }
        .flatMap { it.albumPaths.orEmpty().asSequence() }
        .map(FileUtils::normalizePath)
        .distinct()
        .toList()

    fun hasWhitelist(templates: List<Template>): Boolean = whitelistPaths(templates).isNotEmpty()

    fun isAllowed(data: String, templates: List<Template>): Boolean {
        if (blacklistPaths(templates).any { FileUtils.contains(it, data) }) return false
        val whitelist = whitelistPaths(templates)
        return whitelist.isEmpty() || whitelist.any { FileUtils.contains(it, data) }
    }
}
