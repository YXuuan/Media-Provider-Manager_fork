package me.gm.cleaner.plugin.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatesTest {
    @Test
    fun selectsTemplatesWithoutLoadingHookClassesInTheStandaloneApp() {
        val templates = Templates("""[
            {"template_name":"photos","hook_operation":["query"],"apply_to_app":["test.photos"]},
            {"template_name":"downloads","hook_operation":["insert"],"apply_to_app":["test.downloads"]}
        ]""")
        assertEquals(listOf("photos"), templates.getFilteredTemplates("query", "test.photos").map { it.templateName })
        assertEquals(listOf("downloads"), templates.getFilteredTemplates("insert", "test.downloads").map { it.templateName })
        assertTrue(templates.getFilteredTemplates("insert", "test.photos").isEmpty())
        assertTrue(templates.getFilteredTemplates("query", "test.downloads").isEmpty())
    }


    @Test
    fun parsesAndAppliesPathRules() {
        val templates = Templates(
            """[
                {
                  "template_name": "private pictures",
                  "hook_operation": ["query"],
                  "apply_to_app": ["com.example.reader"],
                  "permitted_media_types": null,
                  "filter_path": ["/storage/emulated/0/Pictures/Private"]
                }
            ]""".trimIndent(),
        )

        assertTrue(
            templates.shouldIntercept(
                templates.values,
                "/storage/emulated/0/Pictures/Private/photo.jpg",
                "image/jpeg",
            ),
        )
        assertFalse(
            templates.shouldIntercept(
                templates.values,
                "/storage/emulated/0/Pictures/Public/photo.jpg",
                "image/jpeg",
            ),
        )
    }

    @Test
    fun mediaTypeRulesFailOpenWhenMimeTypeIsUnavailable() {
        val template = Template(
            templateName = "images only",
            hookOperation = listOf("query"),
            applyToApp = listOf("com.example.reader"),
            permittedMediaTypes = listOf(1),
            filterPath = null,
        )
        val templates = Templates(null)

        assertFalse(templates.shouldIntercept(listOf(template), null, "image/jpeg"))
        assertTrue(templates.shouldIntercept(listOf(template), null, "video/mp4"))
        assertFalse(templates.shouldIntercept(listOf(template), null, null))
    }

    @Test
    fun combinesPermittedTypesAcrossTemplatesAsAUnion() {
        val images = Template(
            templateName = "images",
            hookOperation = listOf("query"),
            applyToApp = listOf("com.example.reader"),
            permittedMediaTypes = listOf(1),
            filterPath = null,
        )
        val videos = images.copy(
            templateName = "videos",
            permittedMediaTypes = listOf(3),
        )
        val templates = Templates(null)

        assertFalse(templates.shouldIntercept(listOf(images, videos), null, "image/jpeg"))
        assertFalse(templates.shouldIntercept(listOf(images, videos), null, "video/mp4"))
        assertTrue(templates.shouldIntercept(listOf(images, videos), null, "audio/mpeg"))
    }

    @Test
    fun allPermittedTypesAreNeutralWhenCombinedWithARestriction() {
        val unrestricted = Template(
            templateName = "path policy",
            hookOperation = listOf("query"),
            applyToApp = listOf("com.example.reader"),
            permittedMediaTypes = (0..6).toList(),
            filterPath = listOf("/storage/emulated/0/Private"),
        )
        val images = unrestricted.copy(
            templateName = "images",
            permittedMediaTypes = listOf(1),
            filterPath = null,
        )
        val templates = Templates(null)

        assertFalse(templates.shouldIntercept(listOf(unrestricted, images), null, "image/jpeg"))
        assertTrue(templates.shouldIntercept(listOf(unrestricted, images), null, "video/mp4"))
    }

    @Test
    fun rejectsDuplicateNamesAndUnsupportedOperations() {
        assertThrows(IllegalArgumentException::class.java) {
            Templates(
                """[
                    {"template_name":"same","hook_operation":["query"]},
                    {"template_name":"same","hook_operation":["insert"]}
                ]""".trimIndent(),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            Templates(
                """[
                    {"template_name":"delete rule","hook_operation":["delete"]}
                ]""".trimIndent(),
            )
        }
    }

    @Test
    fun appliesAllAppsTemplateToPackagesInstalledLater() {
        val templates = Templates(
            """[
                {"template_name":"global","hook_operation":["query"],"apply_to_all_apps":true}
            ]""".trimIndent(),
        )
        assertEquals(listOf("global"), templates.getFilteredTemplates("query", "com.example.future").map { it.templateName })
        assertTrue(templates.getFilteredTemplates("insert", "com.example.future").isEmpty())
    }

    @Test
    fun albumBlacklistHidesSelectedAlbumsAndWhitelistShowsOnlySelectedAlbums() {
        val blacklist = Template(
            templateName = "hide private",
            hookOperation = listOf("query"),
            applyToApp = listOf("com.example.reader"),
            permittedMediaTypes = null,
            filterPath = null,
            albumMode = Template.ALBUM_MODE_BLACKLIST,
            albumPaths = listOf("/storage/emulated/0/Pictures/Private"),
        )
        val whitelist = blacklist.copy(
            templateName = "only camera",
            albumMode = Template.ALBUM_MODE_WHITELIST,
            albumPaths = listOf("/storage/emulated/0/DCIM/Camera"),
        )
        val templates = Templates(null)

        assertTrue(templates.shouldIntercept(listOf(blacklist), "/storage/emulated/0/Pictures/Private/a.jpg", "image/jpeg"))
        assertFalse(templates.shouldIntercept(listOf(blacklist), "/storage/emulated/0/DCIM/Camera/a.jpg", "image/jpeg"))
        assertFalse(templates.shouldIntercept(listOf(whitelist), "/storage/emulated/0/DCIM/Camera/a.jpg", "image/jpeg"))
        assertTrue(templates.shouldIntercept(listOf(whitelist), "/storage/emulated/0/Pictures/Private/a.jpg", "image/jpeg"))
        assertFalse(templates.shouldIntercept(listOf(whitelist), null, "image/jpeg"))
    }

    @Test
    fun laterTemplateOverridesEarlierTemplateFieldByField() {
        val first = Template(
            templateName = "first",
            hookOperation = listOf("query"),
            applyToApp = listOf("com.example.app"),
            permittedMediaTypes = listOf(1),
            filterPath = null,
            albumMode = Template.ALBUM_MODE_BLACKLIST,
            albumPaths = listOf("/storage/emulated/0/Private"),
        )
        val second = first.copy(
            templateName = "second",
            permittedMediaTypes = emptyList(),
            albumMode = Template.ALBUM_MODE_NONE,
            albumPaths = null,
        )
        val templates = Templates(Template.GSON.toJson(listOf(first, second)))

        val effective = templates.getFilteredTemplates("query", "com.example.app").single()
        assertEquals(emptyList<Int>(), effective.permittedMediaTypes)
        assertEquals(Template.ALBUM_MODE_NONE, effective.albumMode)
        assertFalse(templates.shouldIntercept(listOf(effective), "/storage/emulated/0/Private/a.jpg", "image/jpeg"))
        assertFalse(templates.shouldIntercept(listOf(effective), "/a.jpg", "image/jpeg"))
    }

    @Test
    fun rejectsMalformedDocuments() {
        assertThrows(RuntimeException::class.java) { Templates("not json") }
        assertThrows(IllegalArgumentException::class.java) { Templates("null") }
        assertThrows(IllegalArgumentException::class.java) {
            Templates("""[{"template_name":"bad","hook_operation":["query"],"album_mode":"grey"}]""")
        }
    }
}
