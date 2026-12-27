package com.widgetverse.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.widgetverse.app.ui.MainViewModel
import com.widgetverse.app.ui.WidgetVerseScreen

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var pendingExportDesignId: String? = null

    private val openFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.handleIncomingUri(uri, "Imported file")
        }
    }

    private val exportFileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.widgetverse+json")
    ) { uri ->
        val id = pendingExportDesignId
        pendingExportDesignId = null
        if (uri != null && id != null) {
            viewModel.exportToSafUri(id, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleViewIntent(intent)

        setContent {
            WidgetVerseTheme {
                WidgetVerseScreen(
                    viewModel = viewModel,
                    onPickImportFile = {
                        openFileLauncher.launch(
                            arrayOf(
                                "application/vnd.widgetverse+json",
                                "application/json",
                                "application/octet-stream",
                                "*/*"
                            )
                        )
                    },
                    onShareDesign = { design ->
                        viewModel.prepareShareUri(design.id) { shareUri ->
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/vnd.widgetverse+json"
                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                putExtra(Intent.EXTRA_SUBJECT, "${design.name}.wvjson")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startActivity(Intent.createChooser(sendIntent, "Share ${design.name}.wvjson"))
                        }
                    },
                    onExportDesignToFile = { design ->
                        pendingExportDesignId = design.id
                        val safeName = design.name
                            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            .trim('_')
                            .ifEmpty { "widget" }
                        exportFileLauncher.launch("$safeName.wvjson")
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            viewModel.handleIncomingUri(uri, "Opened .wvjson file")
        }
    }
}

@Composable
private fun WidgetVerseTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
