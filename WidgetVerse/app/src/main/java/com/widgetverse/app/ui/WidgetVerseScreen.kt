package com.widgetverse.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.widgetverse.app.R
import com.widgetverse.app.data.WidgetDesignEntity

private data class SampleEntry(val fileName: String, val label: String)

private val BUILTIN_SAMPLES = listOf(
    SampleEntry("clock_with_quote.wvjson", "Clock + Quote"),
    SampleEntry("battery_status.wvjson", "AMOLED Battery"),
    SampleEntry("fusion_three_modules.wvjson", "3-Module Fusion")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetVerseScreen(
    viewModel: MainViewModel,
    onPickImportFile: () -> Unit,
    onShareDesign: (WidgetDesignEntity) -> Unit,
    onExportDesignToFile: (WidgetDesignEntity) -> Unit
) {
    val designs by viewModel.savedDesigns.collectAsState()
    val pendingPreview by viewModel.pendingPreview.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val showManualPinGuide by viewModel.showManualPinGuide.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissStatus()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Widgets, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPickImportFile()
                        },
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.import_widget_file))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.sample_files),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BUILTIN_SAMPLES) { sample ->
                        AssistChip(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.openSampleFile(sample.fileName)
                            },
                            label = { Text(sample.label) },
                            leadingIcon = {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.my_designs),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (designs.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "No saved widgets yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap a sample above or import a .wvjson file from your phone or WhatsApp.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                items(designs, key = { it.id }) { design ->
                    SavedDesignCard(
                        design = design,
                        onPreview = { viewModel.previewSavedDesign(design) },
                        onPin = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.addSavedDesignToHomeScreen(design)
                        },
                        onShare = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShareDesign(design)
                        },
                        onExport = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExportDesignToFile(design)
                        },
                        onDelete = { viewModel.deleteDesign(design) }
                    )
                }
            }
        }
    }

    pendingPreview?.let { preview ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val activeDoc = preview.activeDocument
        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissPreview() },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (preview.widgets.size > 1) {
                    Text(
                        text = preview.bundleName?.ifBlank { null } ?: "Widget Pack (${preview.widgets.size} widgets)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(preview.widgets) { idx, w ->
                            FilterChip(
                                selected = idx == preview.selectedIndex,
                                onClick = { viewModel.selectPreviewIndex(idx) },
                                label = { Text("${idx + 1}. ${w.name}", maxLines = 1) }
                            )
                        }
                    }
                }

                Text(
                    text = activeDoc.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${preview.sourceLabel} • ${activeDoc.kind.uppercase()} • ${activeDoc.size.columns}x${activeDoc.size.rows} • ${activeDoc.style.pack}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                activeDoc.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(text = desc, style = MaterialTheme.typography.bodyMedium)
                }

                WidgetPreviewCard(document = activeDoc)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.savePendingDesign()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (preview.widgets.size > 1) "Save All (${preview.widgets.size})"
                            else stringResource(R.string.save_design)
                        )
                    }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.saveAndAddToHomeScreen()
                        },
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.add_to_home_screen))
                    }
                }
            }
        }
    }

    errorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            title = { Text("Cannot open widget file") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) {
                    Text("OK")
                }
            }
        )
    }

    if (showManualPinGuide) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissManualPinGuide() },
            title = { Text("Add Widget Manually") },
            text = {
                Text(
                    "Your launcher does not allow automatic widget pinning.\n\n" +
                        "1. Long-press an empty spot on your home screen.\n" +
                        "2. Tap Widgets.\n" +
                        "3. Find WidgetVerse and drag it to your home screen."
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissManualPinGuide() }) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun SavedDesignCard(
    design: WidgetDesignEntity,
    onPreview: () -> Unit,
    onPin: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onPreview,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = design.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${design.kind.uppercase()} • ${design.columns}x${design.rows} • ${design.stylePack}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete ${design.name}")
                }
            }

            if (design.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = design.description, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onPin, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", maxLines = 1)
                }
                FilledTonalButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", maxLines = 1)
                }
                OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export", maxLines = 1)
                }
            }
        }
    }
}
