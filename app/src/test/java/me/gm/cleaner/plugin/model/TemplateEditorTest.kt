package me.gm.cleaner.plugin.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TemplateEditorTest {
    private fun template(name: String) = Template(name, listOf("query"), listOf("example.app"), null, null)

    @Test
    fun renameReplacesOnlyTheOriginalAndKeepsDraftAssignments() {
        val current = template("old").copy(applyToApp = listOf("new.assignment"))
        val other = template("unrelated")
        val draft = template("renamed").copy(applyToApp = listOf("a.app", "b.app"))
        val result = TemplateEditor.save(listOf(current, other), "old", draft)
        assertEquals(listOf(draft, other), result)
    }

    @Test
    fun editCanApplyToAllApps() {
        val current = template("old")
        val draft = current.copy(templateName = "global", applyToApp = null, applyToAllApps = true)
        assertEquals(listOf(draft), TemplateEditor.save(listOf(current), "old", draft))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTemplateWithoutAnyTargetApps() {
        TemplateEditor.save(emptyList(), null, template("none").copy(applyToApp = null))
    }

    @Test(expected = TemplateEditor.NameConflict::class)
    fun prefilledNameCannotOverwriteAnExistingTemplate() {
        TemplateEditor.save(listOf(template("Photos")), null, template("Photos"))
    }

    @Test(expected = TemplateEditor.NameConflict::class)
    fun renameCannotOverwriteAnotherTemplate() {
        TemplateEditor.save(listOf(template("one"), template("two")), "one", template("two"))
    }

    @Test(expected = TemplateEditor.MissingTemplate::class)
    fun deletedTemplateCannotBeResurrectedByAnOldEditor() {
        TemplateEditor.save(emptyList(), "deleted", template("new"))
    }

    @Test
    fun createAppendsWithoutChangingExistingRules() {
        assertEquals(
            listOf(template("one"), template("two")),
            TemplateEditor.save(listOf(template("one")), null, template("two")),
        )
    }
}
