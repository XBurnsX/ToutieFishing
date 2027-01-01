package com.toutie.fishing.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupScreen(viewModel: BackupViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsState()
    var pendingRestore by rememberSaveable { mutableStateOf<String?>(null) }
    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) viewModel.export(uri)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) pendingRestore = uri.toString()
    }

    LaunchedEffect(ui.restoreDone) { if (ui.restoreDone) viewModel.restart() }

    pendingRestore?.let { u ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restaurer cette sauvegarde?") },
            text = { Text("Tout ce qui est dans l'app maintenant (sessions, prises, spots, équipement, photos) sera remplacé par le contenu de la sauvegarde. L'app va redémarrer. Si tu veux garder l'état actuel, fais d'abord « Sauvegarder maintenant » sous un autre nom.") },
            confirmButton = { TextButton(onClick = { pendingRestore = null; viewModel.restore(Uri.parse(u)) }) { Text("Remplacer", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Annuler") } },
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Sauvegarde complète", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        Text(
            "Un seul fichier avec tout: sessions, prises, spots, équipement, photos et le coffre de Toutie. Garde-le ailleurs que sur ce téléphone (Drive, ordinateur). Il ne contient aucune clé d'accès.",
            modifier = Modifier.padding(top = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val last = ui.lastBackupAt
        if (last > 0L) {
            Text(
                "Dernière sauvegarde: " + SimpleDateFormat("d MMM yyyy · HH:mm", Locale.FRENCH).format(Date(last)),
                modifier = Modifier.padding(top = 16.dp),
                fontWeight = FontWeight.SemiBold,
            )
            if (ui.lastSummary.isNotBlank()) Text(ui.lastSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("Jamais sauvegardé.", modifier = Modifier.padding(top = 16.dp), fontWeight = FontWeight.SemiBold, color = Color(0xFFFFB74D))
        }
        Button(
            onClick = { saveLauncher.launch("ToutieFishing_$stamp.zip") },
            enabled = !ui.busy,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp).height(52.dp),
        ) { Text("Sauvegarder maintenant", fontWeight = FontWeight.Bold) }
        OutlinedButton(
            onClick = { openLauncher.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
            enabled = !ui.busy,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
        ) { Text("Restaurer une sauvegarde") }
        if (ui.busy) Text("En cours…", modifier = Modifier.padding(top = 16.dp))
        ui.message?.let {
            Text(
                it,
                modifier = Modifier.padding(top = 16.dp),
                color = if (ui.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
