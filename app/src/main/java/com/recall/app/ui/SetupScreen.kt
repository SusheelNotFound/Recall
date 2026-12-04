package com.recall.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.recall.app.Prefs
import com.recall.app.data.RecallDb
import com.recall.app.scanNow
import kotlinx.coroutines.delay

@Composable
fun SetupScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val photoPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
                    else Manifest.permission.READ_EXTERNAL_STORAGE

    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val notifOk = remember(tick) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    var photosOk by remember(tick) {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, photoPerm) == PackageManager.PERMISSION_GRANTED)
    }
    val askPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        photosOk = it; if (it) scanNow(ctx)
    }

    var key by remember { mutableStateOf(Prefs.apiKey(ctx)) }
    var model by remember { mutableStateOf(Prefs.model(ctx)) }
    var scanAll by remember { mutableStateOf(Prefs.scanAll(ctx)) }

    var shots by remember { mutableIntStateOf(0) }
    var notifs by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val db = RecallDb.get(ctx)
        while (true) { shots = db.shots().count(); notifs = db.notifs().count(); delay(2000) }
    }

    Scaffold { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Set up Recall", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Everything is read and stored on this phone. Only the bits relevant to your question get sent to the AI.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            Step("1. Let me read notifications", notifOk, "Open settings") {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            Step("2. Let me read your screenshots", photosOk, "Allow") { askPhotos.launch(photoPerm) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = scanAll, onCheckedChange = { scanAll = it; Prefs.setScanAll(ctx, it); scanNow(ctx) })
                Spacer(Modifier.width(10.dp))
                Text("Also scan normal photos (slower)")
            }

            Text("3. Gemini API key", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true)
            TextButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
            }) { Text("Get a free key →") }
            OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true)

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("📸 $shots images read", fontWeight = FontWeight.SemiBold)
                    Text("🔔 $notifs notifications saved", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { scanNow(ctx) }) { Text("Scan now") }
                }
            }

            Button(
                onClick = { Prefs.setApiKey(ctx, key); Prefs.setModel(ctx, model.ifBlank { "gemini-flash-latest" }); onDone() },
                enabled = key.isNotBlank(), modifier = Modifier.fillMaxWidth()
            ) { Text("Start chatting") }
        }
    }
}

@Composable
private fun Step(label: String, ok: Boolean, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f))
        if (!ok) OutlinedButton(onClick = onClick) { Text(action) }
    }
}
