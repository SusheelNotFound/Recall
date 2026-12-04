package com.recall.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.recall.app.ChatVm
import com.recall.app.data.RecallDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val starters = listOf(
    "What did I miss in the last 3 hours?",
    "Who's waiting on a reply?",
    "Find my WiFi password",
    "What's my train PNR?",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: ChatVm, openSetup: () -> Unit) {
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(vm.turns.size, vm.busy) {
        val n = vm.turns.size + if (vm.busy) 1 else 0
        if (n > 0) list.animateScrollToItem(n - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recall", fontWeight = FontWeight.Bold) },
                actions = { IconButton(onClick = openSetup) { Icon(Icons.Default.Settings, "Setup") } }
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding().imePadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    placeholder = { Text("Ask about your phone…") },
                    modifier = Modifier.weight(1f), maxLines = 4, shape = RoundedCornerShape(24.dp)
                )
                IconButton(onClick = { vm.send(input); input = "" }, enabled = !vm.busy && input.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send")
                }
            }
        }
    ) { pad ->
        if (vm.turns.isEmpty()) {
            Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text("Your phone's memory.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("I've read your screenshots and I'm watching your notifications. Ask away.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                starters.forEach { s ->
                    AssistChip(onClick = { vm.send(s) }, label = { Text(s) }, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        } else {
            LazyColumn(Modifier.padding(pad).fillMaxSize(), state = list, contentPadding = PaddingValues(12.dp)) {
                itemsIndexed(vm.turns) { _, t -> Bubble(t.fromUser, t.text, t.shotIds) }
                if (vm.busy) item { Bubble(false, "Digging through your phone…", emptyList()) }
            }
        }
    }
}

@Composable
private fun Bubble(mine: Boolean, text: String, shots: List<Long>) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Surface(
            color = if (mine) c.primary else c.surfaceVariant,
            contentColor = if (mine) c.onPrimary else c.onSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.widthIn(max = 320.dp)
        ) { Text(boldify(text), Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
        if (shots.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState())) {
                shots.forEach { ShotThumb(it) }
            }
        }
    }
}

/** Tiny markdown: turns **bold** into bold, drops stray #'s. */
private fun boldify(s: String): AnnotatedString = buildAnnotatedString {
    val clean = s.replace(Regex("(?m)^#+\\s*"), "")
    val parts = clean.split("**")
    parts.forEachIndexed { i, p -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p) }
}

@Composable
private fun ShotThumb(id: Long) {
    val ctx = LocalContext.current
    val state = produceState<Pair<Uri, Bitmap?>?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val s = RecallDb.get(ctx).shots().get(id) ?: return@withContext null
            val uri = Uri.parse(s.uri)
            uri to try { ctx.contentResolver.loadThumbnail(uri, Size(300, 300), null) } catch (e: Exception) { null }
        }
    }
    val (uri, bmp) = state.value ?: return
    if (bmp == null) return
    Image(
        bmp.asImageBitmap(), "Screenshot",
        contentScale = ContentScale.Crop,
        modifier = Modifier.padding(end = 6.dp).size(110.dp).clip(RoundedCornerShape(12.dp))
            .clickable {
                ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
    )
}
