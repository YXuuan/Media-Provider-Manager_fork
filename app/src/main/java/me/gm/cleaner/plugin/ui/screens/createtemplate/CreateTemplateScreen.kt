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

package me.gm.cleaner.plugin.ui.screens.createtemplate

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.MediaStore.Files.FileColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.gm.cleaner.plugin.R
import me.gm.cleaner.plugin.model.FilterPathDisplay
import me.gm.cleaner.plugin.model.Template
import me.gm.cleaner.plugin.model.TemplateEditor
import me.gm.cleaner.plugin.ui.components.AppIcon
import me.gm.cleaner.plugin.ui.components.PreferenceGroup
import me.gm.cleaner.plugin.ui.components.SecondaryTopBar
import me.gm.cleaner.plugin.ui.components.SectionHeader
import me.gm.cleaner.plugin.ui.module.BinderViewModel
import me.gm.cleaner.plugin.ui.screens.templating.hookOperationLabel
import me.gm.cleaner.plugin.ui.screens.templating.mediaTypeLabel
import me.gm.cleaner.plugin.util.collatorComparator
import java.io.File

private const val MEDIA_TYPE_PLAYLIST = 4

@SuppressLint("InlinedApi")
private val SUPPORTED_MEDIA_TYPES = listOf(
    MEDIA_TYPE_PLAYLIST,
    FileColumns.MEDIA_TYPE_SUBTITLE,
    FileColumns.MEDIA_TYPE_AUDIO,
    FileColumns.MEDIA_TYPE_VIDEO,
    FileColumns.MEDIA_TYPE_IMAGE,
    FileColumns.MEDIA_TYPE_DOCUMENT,
    FileColumns.MEDIA_TYPE_NONE,
)

private data class PickableApp(
    val packageName: String,
    val label: String,
    val packageInfo: PackageInfo?,
    val isSystemApp: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTemplateScreen(
    originalTemplateName: String?,
    templateName: String?,
    hookOperation: List<String>?,
    packageNames: List<String>?,
    permittedMediaTypes: List<String>?,
    filterPaths: List<String>?,
    applyToAllApps: Boolean = false,
    albumMode: String? = null,
    albumPaths: List<String>? = null,
    onNavigateBack: () -> Unit,
    binderViewModel: BinderViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isEditing = originalTemplateName != null
    val initialOperations = hookOperation ?: listOf("query", "insert")
    val initialPackageNames = packageNames?.distinct().orEmpty()
    val initialMediaTypes = permittedMediaTypes?.mapNotNull { it.toIntOrNull() }.orEmpty()
    val initialPaths = filterPaths?.distinct().orEmpty()
    val initialAlbumMode = albumMode.takeIf {
        it == Template.ALBUM_MODE_BLACKLIST || it == Template.ALBUM_MODE_WHITELIST
    }
    val initialAlbumPaths = albumPaths?.distinct().orEmpty()
    var name by rememberSaveable { mutableStateOf(templateName.orEmpty()) }
    var selectedOperations by rememberSaveable { mutableStateOf(initialOperations) }
    var selectedPackageNames by rememberSaveable { mutableStateOf(initialPackageNames) }
    var selectedMediaTypes by rememberSaveable { mutableStateOf(initialMediaTypes) }
    var selectedFilterPaths by rememberSaveable { mutableStateOf(initialPaths) }
    var selectedApplyToAllApps by rememberSaveable { mutableStateOf(applyToAllApps) }
    var selectedAlbumMode by rememberSaveable { mutableStateOf<String?>(initialAlbumMode) }
    var selectedAlbumPaths by rememberSaveable { mutableStateOf(initialAlbumPaths) }
    var isSaving by remember { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showAppPickerDialog by rememberSaveable { mutableStateOf(false) }
    var showAlbumPickerDialog by rememberSaveable { mutableStateOf(false) }
    var pathEditorOpen by rememberSaveable { mutableStateOf(false) }
    var editingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pathInput by rememberSaveable { mutableStateOf("") }
    var errorResource by remember { mutableStateOf<Int?>(null) }
    val errorMessage = errorResource?.let { stringResource(it) }
    val pickerFailureMessage = stringResource(R.string.path_picker_failed)
    LaunchedEffect(errorMessage) {
        errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    val hasChanges = name != templateName.orEmpty() ||
        selectedOperations.toSet() != initialOperations.toSet() ||
        selectedPackageNames.toSet() != initialPackageNames.toSet() ||
        selectedMediaTypes.toSet() != initialMediaTypes.toSet() ||
        selectedFilterPaths != initialPaths ||
        selectedApplyToAllApps != applyToAllApps ||
        selectedAlbumMode != initialAlbumMode ||
        selectedAlbumPaths != initialAlbumPaths
    val requestBack: () -> Unit = {
        if (!isSaving) {
            if (hasChanges) showDiscardDialog = true else onNavigateBack()
        }
    }
    BackHandler { requestBack() }

    val hookOperations = listOf("query", "insert")
    val openDocumentTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val path = runCatching { treeUriToFile(uri, context)?.path }.getOrNull()
        if (path == null) {
            scope.launch { snackbarHostState.showSnackbar(pickerFailureMessage) }
            return@rememberLauncherForActivityResult
        }
        selectedFilterPaths = (selectedFilterPaths + path).distinct().sorted()
    }

    fun saveTemplate() {
        if (isSaving) return
        if (name.isBlank() || selectedOperations.isEmpty()) {
            errorResource = R.string.template_save_validation
            return
        }
        if (!selectedApplyToAllApps && selectedPackageNames.isEmpty()) {
            errorResource = R.string.template_save_apps_validation
            return
        }
        val normalizedApps = selectedPackageNames.ifEmpty { null }
        val normalizedAlbumPaths = selectedAlbumPaths.distinct().ifEmpty { null }
        val draft = Template(
            templateName = name.trim(),
            hookOperation = selectedOperations,
            applyToApp = if (selectedApplyToAllApps) null else normalizedApps,
            permittedMediaTypes = selectedMediaTypes.ifEmpty { null },
            filterPath = selectedFilterPaths.ifEmpty { null },
            applyToAllApps = selectedApplyToAllApps,
            albumMode = selectedAlbumMode.takeIf { normalizedAlbumPaths != null },
            albumPaths = normalizedAlbumPaths,
        )
        isSaving = true
        errorResource = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    binderViewModel.updateTemplates { existing ->
                        TemplateEditor.save(existing, originalTemplateName, draft)
                    }
                }
                onNavigateBack()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: TemplateEditor.NameConflict) {
                errorResource = R.string.template_name_exists
            } catch (_: TemplateEditor.MissingTemplate) {
                errorResource = R.string.template_missing
            } catch (_: Exception) {
                errorResource = R.string.template_save_failed
            } finally {
                isSaving = false
            }
        }
    }

    Scaffold(
        topBar = {
            SecondaryTopBar(
                title = if (isEditing) {
                    stringResource(R.string.edit_template_title)
                } else {
                    stringResource(R.string.create_template_title)
                },
                onNavigateBack = requestBack,
                actions = {
                    TextButton(onClick = { saveTemplate() }, enabled = !isSaving) {
                        Text(stringResource(if (isSaving) R.string.saving else R.string.save))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            errorResource?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            Text(
                if (selectedApplyToAllApps) {
                    stringResource(R.string.template_scope_hint_all)
                } else {
                    stringResource(R.string.template_scope_hint, selectedPackageNames.size)
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = stringResource(R.string.template_name_title))
                PreferenceGroup(contentPadding = PaddingValues(16.dp)) {
                    OutlinedTextField(
                        enabled = !isSaving,
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.template_name_title)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = stringResource(R.string.apply_to_app_title))
                PreferenceGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSaving && !selectedApplyToAllApps) {
                                showAppPickerDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.select_apps),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = if (selectedApplyToAllApps) {
                                    stringResource(R.string.all_apps_scope)
                                } else {
                                    stringResource(R.string.apps_selected_count, selectedPackageNames.size)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    TemplateToggleRow(
                        enabled = !isSaving,
                        checked = selectedApplyToAllApps,
                        label = stringResource(R.string.apply_to_all_apps),
                        supporting = stringResource(R.string.apply_to_all_apps_summary),
                        onClick = { selectedApplyToAllApps = !selectedApplyToAllApps },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = stringResource(R.string.album_visibility_title),
                    supporting = stringResource(R.string.album_scope_hint),
                )
                PreferenceGroup {
                    val albumModes = listOf(
                        null to R.string.album_mode_none,
                        Template.ALBUM_MODE_BLACKLIST to R.string.album_mode_blacklist,
                        Template.ALBUM_MODE_WHITELIST to R.string.album_mode_whitelist,
                    )
                    albumModes.forEachIndexed { index, (mode, labelRes) ->
                        TemplateToggleRow(
                            enabled = !isSaving,
                            checked = selectedAlbumMode == mode,
                            label = stringResource(labelRes),
                            onClick = {
                                selectedAlbumMode = mode
                                if (mode == null) selectedAlbumPaths = emptyList()
                            },
                        )
                        if (index != albumModes.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                    if (selectedAlbumMode != null) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isSaving) { showAlbumPickerDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.select_albums),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.albums_selected_count, selectedAlbumPaths.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = stringResource(R.string.hook_operation_title))
                PreferenceGroup {
                    hookOperations.forEachIndexed { index, operation ->
                        TemplateToggleRow(
                            enabled = !isSaving,
                            checked = operation in selectedOperations,
                            label = hookOperationLabel(context, operation),
                            onClick = {
                                selectedOperations = if (operation in selectedOperations) {
                                    selectedOperations - operation
                                } else {
                                    selectedOperations + operation
                                }
                            },
                        )
                        if (index != hookOperations.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = stringResource(R.string.filter_path_title),
                    supporting = stringResource(R.string.filter_paths_hint),
                )
                PreferenceGroup {
                    PathPickerRow(
                        title = stringResource(R.string.add_path),
                        onClick = { if (!isSaving) openDocumentTreeLauncher.launch(null) },
                    )
                    TextButton(enabled = !isSaving, onClick = {
                        editingPath = null
                        pathInput = ""
                        pathEditorOpen = true
                    }) { Text(stringResource(R.string.enter_path)) }
                    if (selectedFilterPaths.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    selectedFilterPaths.forEachIndexed { index, path ->
                        FilterPathRow(
                            enabled = !isSaving,
                            path = path,
                            onEdit = {
                                editingPath = path
                                pathInput = path
                                pathEditorOpen = true
                            },
                            onRemove = {
                                selectedFilterPaths = selectedFilterPaths.filterNot { it == path }
                            },
                        )
                        if (index != selectedFilterPaths.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = stringResource(R.string.permitted_media_types_title),
                    supporting = stringResource(R.string.media_types_hint),
                )
                PreferenceGroup {
                    SUPPORTED_MEDIA_TYPES.forEachIndexed { index, value ->
                        TemplateToggleRow(
                            enabled = !isSaving,
                            checked = value in selectedMediaTypes,
                            label = mediaTypeLabel(context, value),
                            onClick = {
                                selectedMediaTypes = if (value in selectedMediaTypes) {
                                    selectedMediaTypes - value
                                } else {
                                    selectedMediaTypes + value
                                }
                            },
                        )
                        if (index != SUPPORTED_MEDIA_TYPES.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAppPickerDialog) {
        TargetAppPickerDialog(
            binderViewModel = binderViewModel,
            initialSelection = selectedPackageNames.toSet(),
            onDismiss = { showAppPickerDialog = false },
            onConfirm = { updated ->
                selectedPackageNames = updated.sorted()
                showAppPickerDialog = false
            },
        )
    }

    if (showAlbumPickerDialog) {
        AlbumPickerDialog(
            binderViewModel = binderViewModel,
            initialSelection = selectedAlbumPaths.toSet(),
            onDismiss = { showAlbumPickerDialog = false },
            onConfirm = { updated ->
                selectedAlbumPaths = updated.sorted()
                showAlbumPickerDialog = false
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes)) },
            text = { Text(stringResource(R.string.quit_without_save)) },
            confirmButton = {
                TextButton(onClick = { showDiscardDialog = false; onNavigateBack() }) {
                    Text(stringResource(R.string.discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (pathEditorOpen) {
        AlertDialog(
            onDismissRequest = { pathEditorOpen = false },
            title = { Text(stringResource(R.string.edit_path)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = { pathInput = it },
                        label = { Text(stringResource(R.string.absolute_path)) },
                        singleLine = true,
                        isError = pathInput.isNotEmpty() && !pathInput.startsWith("/"),
                    )
                    Text(stringResource(R.string.path_exact_hint), style = MaterialTheme.typography.bodySmall)
                    PathCharacterWarning(pathInput)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pathInput.startsWith("/") && !isSaving,
                    onClick = {
                        selectedFilterPaths = (selectedFilterPaths.filterNot { it == editingPath } + pathInput)
                            .distinct().sorted()
                        pathEditorOpen = false
                    },
                ) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pathEditorOpen = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun TargetAppPickerDialog(
    binderViewModel: BinderViewModel,
    initialSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var hideSystemApps by remember { mutableStateOf(true) }
    var draftSelection by remember(initialSelection) { mutableStateOf(initialSelection) }

    val allApps by produceState<List<PickableApp>?>(
        initialValue = null,
        key1 = binderViewModel,
        key2 = initialSelection,
    ) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val installed = if (binderViewModel.pingBinder()) {
                binderViewModel.getInstalledPackages(0)
            } else {
                emptyList()
            }
            val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            val installedByPkg = installed.associateBy { it.packageName }
            val result = mutableListOf<PickableApp>()
            installed.forEach { pi ->
                val appInfo = pi.applicationInfo
                val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: pi.packageName
                val isSystem = ((appInfo?.flags ?: 0) and systemFlags) != 0
                result += PickableApp(
                    packageName = pi.packageName,
                    label = label,
                    packageInfo = pi,
                    isSystemApp = isSystem,
                )
            }
            initialSelection.forEach { pkg ->
                if (pkg !in installedByPkg) {
                    result += PickableApp(
                        packageName = pkg,
                        label = pkg,
                        packageInfo = null,
                        isSystemApp = false,
                    )
                }
            }
            result.sortedWith(collatorComparator { it.label })
        }
    }

    val filteredApps = remember(allApps, searchQuery, hideSystemApps, draftSelection) {
        val list = allApps ?: return@remember emptyList()
        val query = searchQuery.trim()
        list.filter { app ->
            val keepBySystem = !hideSystemApps || !app.isSystemApp || app.packageName in draftSelection
            val keepByQuery = query.isEmpty() ||
                app.label.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            keepBySystem && keepByQuery
        }.sortedByDescending { it.packageName in draftSelection }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.select_apps)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { hideSystemApps = !hideSystemApps }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = hideSystemApps,
                        onCheckedChange = null,
                    )
                    Text(
                        text = stringResource(R.string.hide_system_apps),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        enabled = allApps != null,
                        onClick = {
                            draftSelection = allApps.orEmpty().map { it.packageName }.toSet() + draftSelection
                        },
                    ) { Text(stringResource(R.string.select_all)) }
                    TextButton(onClick = { draftSelection = emptySet() }) {
                        Text(stringResource(R.string.clear_selection))
                    }
                }
                when {
                    allApps == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    filteredApps.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.no_apps_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                        ) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val selected = app.packageName in draftSelection
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            draftSelection = if (selected) {
                                                draftSelection - app.packageName
                                            } else {
                                                draftSelection + app.packageName
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AppIcon(
                                        packageInfo = app.packageInfo,
                                        modifier = Modifier.size(32.dp),
                                        fallbackIcon = Icons.Outlined.Apps,
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp),
                                    ) {
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draftSelection) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun AlbumPickerDialog(
    binderViewModel: BinderViewModel,
    initialSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var draftSelection by remember(initialSelection) { mutableStateOf(initialSelection) }
    var manualPath by remember { mutableStateOf("") }

    val albums by produceState<List<String>?>(initialValue = null, key1 = binderViewModel) {
        value = withContext(Dispatchers.IO) { binderViewModel.getMediaAlbumPaths() }
    }
    val knownAlbums = remember(albums, draftSelection) {
        (albums.orEmpty() + draftSelection).distinct().sortedWith(collatorComparator { it })
    }
    val filteredAlbums = remember(knownAlbums, searchQuery) {
        val query = searchQuery.trim()
        knownAlbums.filter { path -> query.isEmpty() || path.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.select_albums)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        enabled = albums != null,
                        onClick = { draftSelection = knownAlbums.toSet() },
                    ) { Text(stringResource(R.string.select_all)) }
                    TextButton(onClick = { draftSelection = emptySet() }) {
                        Text(stringResource(R.string.clear_selection))
                    }
                }
                when {
                    albums == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    filteredAlbums.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.no_albums_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                        ) {
                            items(filteredAlbums, key = { it }) { path ->
                                val selected = path in draftSelection
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            draftSelection = if (selected) {
                                                draftSelection - path
                                            } else {
                                                draftSelection + path
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = selected, onCheckedChange = null)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 8.dp),
                                    ) {
                                        Text(
                                            text = path.substringAfterLast('/').ifBlank { path },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = path,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualPath,
                        onValueChange = { manualPath = it },
                        label = { Text(stringResource(R.string.add_album_path)) },
                        placeholder = { Text(stringResource(R.string.album_path_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        isError = manualPath.isNotEmpty() && !manualPath.startsWith("/"),
                    )
                    TextButton(
                        enabled = manualPath.trim().startsWith("/"),
                        onClick = {
                            val normalized = File(manualPath.trim()).normalize().path
                                .trimEnd(File.separatorChar).ifEmpty { "/" }
                            draftSelection = draftSelection + normalized
                            manualPath = ""
                        },
                    ) { Text(stringResource(R.string.add_path)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draftSelection) }) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun PathPickerRow(
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun FilterPathRow(
    enabled: Boolean,
    path: String,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = path,
                style = MaterialTheme.typography.bodyMedium,
            )
            PathCharacterWarning(path)
        }
        IconButton(onClick = onEdit, enabled = enabled) {
            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_path))
        }
        IconButton(onClick = onRemove, enabled = enabled) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun TemplateToggleRow(
    enabled: Boolean,
    checked: Boolean,
    label: String,
    supporting: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            enabled = enabled,
            checked = checked,
            onCheckedChange = null,
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PathCharacterWarning(path: String) {
    val revealed = remember(path) { FilterPathDisplay.revealed(path) }
    if (revealed != path) {
        Text(
            stringResource(R.string.path_invisible_warning, revealed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}
