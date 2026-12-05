package com.violinsheet.android

import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.violinsheet.core.data.sheetPdf
import com.violinsheet.core.pdf.openPdf
import com.violinsheet.feature.settings.SettingsScreen
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.AnnotationBar
import com.violinsheet.feature.annotation.AnnotationOverlay
import com.violinsheet.feature.annotation.ToolPanelState
import com.violinsheet.feature.annotation.closesToolPanel
import com.violinsheet.feature.annotation.text.endTyping
import com.violinsheet.feature.annotation.text.isTyping
import com.violinsheet.feature.annotation.text.typedLine
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.violinsheet.feature.annotation.Panel
import androidx.compose.ui.Modifier
import com.violinsheet.feature.viewer.SheetListScreen
import com.violinsheet.feature.viewer.SheetListViewModel
import com.violinsheet.feature.viewer.SheetScreen
import com.violinsheet.feature.viewer.SheetViewModel

private val PDF_MIME_TYPES = arrayOf("application/pdf")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 15+ is edge-to-edge already, and calling it there would lighten today's navigation bar scrim.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            enableEdgeToEdge(SystemBarStyle.dark(Color.BLACK), SystemBarStyle.dark(Color.BLACK))
        }
        super.onCreate(savedInstanceState)
        val app = application as ViolinSheetApp
        setContent {
            val nav = rememberNavController()
            // The bar's measured height, kept across Sheets (null until the first is measured): the Pages wait for it.
            var barHeight by remember { mutableStateOf<Int?>(null) }
            MaterialTheme {
              Box(Modifier.fillMaxSize()) {
                NavHost(nav, startDestination = "sheets") {
                    composable("sheets") {
                        val viewModel = viewModel { SheetListViewModel(app.sheetRepository) }
                        val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                            if (uri != null) viewModel.import { app.sheetImporter.import(uri) }
                        }
                        // Saved, because Android can recreate the activity (or the process) while the picker is open.
                        var reattachId by rememberSaveable { mutableStateOf<Long?>(null) }
                        val reattachPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                            val sheetId = reattachId
                            reattachId = null
                            if (uri != null && sheetId != null) viewModel.reattach { app.sheetImporter.reattach(sheetId, uri) }
                        }
                        SheetListScreen(
                            viewModel,
                            onImport = { importPicker.launch(PDF_MIME_TYPES) },
                            onOpen = { nav.navigate("sheet/${it.id}/${Uri.encode(it.pdfFile)}/${Uri.encode(it.name)}") },
                            onReattach = {
                                reattachId = it.id
                                reattachPicker.launch(PDF_MIME_TYPES)
                            },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("settings") {
                        SettingsScreen(app.settingsRegistry, app.settingsStore, onBack = { nav.popBackStack() })
                    }
                    composable("sheet/{id}/{pdfFile}/{name}") { entry ->
                        val sheetId = entry.arguments?.getString("id")?.toLongOrNull() ?: 0
                        val pdfFile = entry.arguments?.getString("pdfFile").orEmpty()
                        val sheetName = entry.arguments?.getString("name").orEmpty()
                        // The list only opens Sheets whose PDF exists (a missing one shows the re-import prompt).
                        val viewModel = viewModel { SheetViewModel(openPdf(sheetPdf(app, pdfFile)), app.settingsStore) }
                        val annotations = viewModel {
                            AnnotationViewModel(
                                sheetId, app.inkRepository, app.symbolRepository, app.settingsStore, app.eraserMemory,
                                app.symbolScaleRepository, viewModel::detectStaffSpace, viewModel::samplePaper,
                                app.layerSwitchRepository,
                            )
                        }
                        val panel = remember { ToolPanelState() }
                        BackHandler(enabled = isTyping(annotations)) { annotations.endTyping() }
                        BackHandler(enabled = panel.open == Panel.Link) { panel.close() }
                        val orientation = LocalConfiguration.current.orientation
                        LaunchedEffect(orientation) { annotations.dismissLink() }
                        SheetScreen(
                            viewModel,
                            sheetName = sheetName,
                            overlay = { placements -> AnnotationOverlay(annotations, placements) },
                            toolbar = { AnnotationBar(annotations, panel) { barHeight = it } },
                            toolbarHeight = barHeight,
                            // A middle tap with the panel open only closes it; the selection stays (SPECS: The panel).
                            onFingerTap = { atEdge, position ->
                                val onLink = annotations.linkAt(position) != null
                                panel.fingerTapped(atEdge, annotations.isTyping, onLink) ||
                                    annotations.onFingerTap(atEdge, position)
                            },
                            onFingerNavigate = {
                                annotations.dismissLink()
                                panel.fingerNavigated()
                            },
                            onFingerPan = { annotations.dismissLink() },
                            keepVisible = typedLine(annotations),
                            modifier = Modifier.closesToolPanel(panel),
                        )
                    }
                }
                TestingBanner()
              }
            }
        }
    }
}
