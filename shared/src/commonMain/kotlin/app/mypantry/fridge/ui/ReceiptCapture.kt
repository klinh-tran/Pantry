package app.mypantry.fridge.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Shown under the receipt screen's intro (and read by TalkBack as "Tip: …"). */
const val RECEIPT_ONE_SOURCE_HINT = "Use the final receipt or the checkout screen, not both, or items will be counted twice."

/**
 * Opens the system photo picker and copies the chosen picture into app-private storage
 * (no storage permission). Null where there's no picker yet (iOS).
 */
@Composable
expect fun rememberImagePicker(onPicked: (String) -> Unit, onError: (String) -> Unit): (() -> Unit)?

/**
 * Receipt or self-checkout screen: collect one or more photos (camera or gallery), then read
 * them. A long receipt can be photographed in parts, top to bottom.
 */
@Composable
fun ReceiptCapture(
    photos: List<String>, reading: Boolean, message: String?, motion: Boolean,
    onAddPhoto: (String) -> Unit, onRemovePhoto: (String) -> Unit, onRead: () -> Unit, onCancel: () -> Unit,
) {
    var shooting by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = rememberImagePicker(onPicked = { error = null; onAddPhoto(it) }, onError = { error = it })
    if (shooting) {
        CameraScreen(
            CameraMode.Document, motion, lookingUp = false, onBarcode = {},
            onPhoto = { onAddPhoto(it); shooting = false }, onCancel = { shooting = false },
        )
        return
    }
    val cs = MaterialTheme.colorScheme
    if (reading) {
        Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Reading your list…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 40.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text("Spotting names, quantities and brands", color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { ReadingSweep(motion) }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Receipt or checkout screen", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
        Text(
            "Photograph the item lines of a paper receipt or the self-checkout screen. Long receipt? Take it in parts from " +
                "top to bottom, overlapping a little. The words are read on your phone and the photos are deleted after reading.",
            color = cs.onSurfaceVariant,
        )
        // Both list the same things, so photographing both would count every item twice. Wraps at any font size.
        Text(
            "ⓘ $RECEIPT_ONE_SOURCE_HINT",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tip: $RECEIPT_ONE_SOURCE_HINT" },
        )
        (message ?: error)?.let {
            Surface(
                color = cs.errorContainer, contentColor = cs.onErrorContainer, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive },
            ) { Text("⚠️ $it", fontWeight = FontWeight.Bold, modifier = Modifier.padding(14.dp)) }
            if (message != null) LocalReceiptExtras.current?.Tool() // debug builds only: what was read
        }
        if (photos.isNotEmpty()) {
            Text("${photos.size} ${if (photos.size == 1) "photo" else "photos"}, read in this order", fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                photos.forEachIndexed { i, p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ReceiptThumb(p)
                        TextButton(onClick = { onRemovePhoto(p) }, modifier = Modifier.semantics { contentDescription = "Remove photo ${i + 1}" }) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
        val add = if (photos.isEmpty()) "Take a photo" else "Add another photo"
        if (photos.isEmpty()) {
            Button(onClick = { shooting = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text(add, fontWeight = FontWeight.ExtraBold) }
        } else {
            OutlinedButton(onClick = { shooting = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(add) }
        }
        if (pick != null) {
            OutlinedButton(onClick = pick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Choose from gallery") }
        }
        if (photos.isNotEmpty()) {
            Button(onClick = onRead, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                Text(if (photos.size == 1) "Read this photo" else "Read ${photos.size} photos", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/**
 * A receipt photo's thumbnail. Coil's memory and disk caches are off for it, so no copy of the
 * picture stays anywhere once the file is deleted; a failed load shows 🧾.
 */
@Composable
private fun ReceiptThumb(path: String) {
    val context = coil3.compose.LocalPlatformContext.current
    val request = androidx.compose.runtime.remember(path) {
        coil3.request.ImageRequest.Builder(context).data(path)
            .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
            .diskCachePolicy(coil3.request.CachePolicy.DISABLED)
            .build()
    }
    Box(
        Modifier.size(88.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text("🧾", style = MaterialTheme.typography.headlineSmall)
        coil3.compose.AsyncImage(
            model = request, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)),
        )
    }
}

/** The demo's "sweep": a paper with grey lines and a glowing bar moving down (still without motion). */
@Composable
private fun ReadingSweep(motion: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(2.dp, Color(0xFFF0E4D6)),
        modifier = Modifier.size(200.dp, 250.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(0.7f, 0.9f, 0.6f, 0.85f, 0.75f, 0.9f, 0.55f, 0.8f).forEach { w ->
                    Box(Modifier.fillMaxWidth(w).height(8.dp).background(Color(0xFFE4E0D3), RoundedCornerShape(4.dp)))
                }
            }
            val y = if (motion) {
                rememberInfiniteTransition(label = "sweep")
                    .animateFloat(0f, 1f, infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y").value
            } else 0.5f
            Box(
                Modifier.padding(top = (maxHeight - 15.dp) * y + 5.dp).fillMaxWidth().height(5.dp)
                    .background(accent.copy(alpha = 0.85f)),
            )
        }
    }
}
