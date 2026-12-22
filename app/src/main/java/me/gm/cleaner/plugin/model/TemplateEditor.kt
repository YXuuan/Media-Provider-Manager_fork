package me.gm.cleaner.plugin.model

/** The original name identifies an edit; a prefilled name is still a new template. */
object TemplateEditor {
    class NameConflict : IllegalArgumentException()
    class MissingTemplate : IllegalStateException()

    fun save(existing: List<Template>, originalName: String?, draft: Template): List<Template> {
        require(draft.templateName.isNotBlank() && draft.hookOperation.isNotEmpty())
        require(draft.applyToAllApps || !draft.applyToApp.isNullOrEmpty()) {
            "Template must target at least one app or all apps"
        }
        if (existing.any { it.templateName == draft.templateName && it.templateName != originalName }) {
            throw NameConflict()
        }
        if (originalName == null) return existing + draft
        if (existing.none { it.templateName == originalName }) throw MissingTemplate()
        return existing.map { if (it.templateName == originalName) draft else it }
    }
}
