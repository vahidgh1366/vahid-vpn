package io.github.m4hdisa.bridge.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.m4hdisa.bridge.AppModel
import io.github.m4hdisa.bridge.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * The panel's startup announcement. Title/body/buttons come from the remote config; only
 * sanitized https/tg links are ever opened, and dismissing records the show.
 */
@Composable
fun RemotePopupDialog(model: AppModel) {
    val ann = model.remotePopup ?: return
    val context = LocalContext.current
    var image by remember(ann.imageUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(ann.imageUrl) {
        val url = ann.imageUrl ?: return@LaunchedEffect
        image = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 10_000
                    val bytes = connection.inputStream.use { it.readBytes() }
                    if (bytes.size > 4 * 1024 * 1024) null
                    else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
    }
    fun open(url: String?) {
        if (url != null) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        model.closeRemotePopup()
    }
    Dialog(onDismissRequest = { model.closeRemotePopup() }) {
        val shape = RoundedCornerShape(20.dp)
        Box(Modifier.fillMaxWidth().clip(shape).background(Bridge.popover)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                image?.let {
                    Image(
                        it, contentDescription = null,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.height(16.dp))
                }
                if (ann.title.isNotEmpty()) {
                    Text(ann.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                }
                if (ann.body.isNotEmpty()) {
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        Text(ann.body, style = MaterialTheme.typography.bodyMedium, color = Bridge.mutedForeground, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (ann.primaryUrl != null && ann.primaryText.isNotEmpty()) {
                        Button(
                            onClick = { open(ann.primaryUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = Bridge.brand, contentColor = Color.White),
                            shape = ItemShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(ann.primaryText) }
                    }
                    if (ann.secondaryUrl != null && ann.secondaryText.isNotEmpty()) {
                        Button(
                            onClick = { open(ann.secondaryUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = Bridge.muted, contentColor = Bridge.foreground),
                            shape = ItemShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(ann.secondaryText) }
                    }
                    TextButton(onClick = { model.closeRemotePopup() }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.close), color = Bridge.foreground)
                    }
                }
            }
        }
    }
}
