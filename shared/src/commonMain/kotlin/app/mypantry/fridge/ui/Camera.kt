package app.mypantry.fridge.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Document = a receipt or checkout screen: higher resolution, deleted after reading. */
enum class CameraMode { Barcode, Photo, Document }

enum class CameraPermission { Granted, NotAsked, Denied, DeniedForever, Unavailable }

/** The platform's camera permission, asked only through [request] (when the user taps Allow). */
class CameraAccess(val permission: CameraPermission, val request: () -> Unit, val openSettings: () -> Unit)

@Composable
expect fun rememberCameraAccess(): CameraAccess

/**
 * Live camera. [CameraMode.Barcode] calls [onBarcode] once with a checked grocery barcode.
 * [CameraMode.Photo] saves a photo to app-private storage each time [shutter] goes up and calls
 * [onPhoto] with its path. Problems go to [onError] as user-facing text. The camera is released
 * when this leaves the screen.
 */
@Composable
expect fun CameraPreview(
    mode: CameraMode, shutter: Int,
    onBarcode: (String) -> Unit, onPhoto: (String) -> Unit, onError: (String) -> Unit,
    modifier: Modifier,
)

/**
 * Full-screen camera with the permission explanation first. [lookingUp] shows the scan
 * animation over the preview while Open Food Facts is asked.
 */
@Composable
fun CameraScreen(
    mode: CameraMode, motion: Boolean, lookingUp: Boolean,
    onBarcode: (String) -> Unit, onPhoto: (String) -> Unit, onCancel: () -> Unit,
) {
    val access = rememberCameraAccess()
    val cs = MaterialTheme.colorScheme
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // Plain remember: a restored counter would fire a capture by itself after folding or rotating.
    var shutter by remember { mutableIntStateOf(0) }
    var taking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (mode) { CameraMode.Barcode -> "Scan a barcode"; CameraMode.Photo -> "Photo of your item"; CameraMode.Document -> "Photo of your receipt" },
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
        when (access.permission) {
            CameraPermission.Granted -> {
                Text(
                    if (lookingUp) "Looking it up on Open Food Facts…"
                    else if (mode == CameraMode.Barcode) "Hold the barcode inside the frame. It reads by itself."
                    else if (mode == CameraMode.Document) "Fill the frame with the item lines, flat and in good light."
                    else "Your photo shows on the item when there's no product image. It stays on your phone.",
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Box(
                    Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(3f / 4f).clip(RoundedCornerShape(24.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    CameraPreview(
                        mode, shutter,
                        onBarcode = { error = null; onBarcode(it) },
                        onPhoto = { taking = false; onPhoto(it) },
                        onError = { taking = false; error = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (mode == CameraMode.Barcode) ScanFrame(motion, lookingUp)
                }
                error?.let {
                    Text("⚠️ $it", color = cs.error, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                }
                if (mode != CameraMode.Barcode) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            onClick = { if (!taking) { taking = true; error = null; shutter++ } },
                            shape = CircleShape, color = cs.primary, enabled = !taking,
                            modifier = Modifier.size(72.dp).semantics { contentDescription = "Take photo" },
                        ) {
                            Box(Modifier.fillMaxSize().padding(6.dp).border(3.dp, cs.onPrimary, CircleShape))
                        }
                    }
                }
            }
            CameraPermission.Unavailable -> Explain(
                "This device has no camera Pantry can use. You can still type items in.", null, null,
            )
            CameraPermission.DeniedForever -> Explain(
                "Camera access is turned off for Pantry. To ${when (mode) { CameraMode.Barcode -> "scan barcodes"; CameraMode.Photo -> "take item photos"; CameraMode.Document -> "read receipts" }}, " +
                    "allow Camera in the app's settings, then come back.",
                "Open settings", access.openSettings,
            )
            CameraPermission.NotAsked, CameraPermission.Denied -> Explain(
                if (mode == CameraMode.Barcode)
                    "Pantry needs the camera to read barcodes. It's only on while this screen is open and nothing is recorded. " +
                        "Only the barcode number is looked up on Open Food Facts, and you check everything before it's saved."
                else if (mode == CameraMode.Document)
                    "Pantry needs the camera to photograph your receipt or checkout screen. The words are read on this phone " +
                        "and the photo is deleted after reading. Nothing is uploaded."
                else
                    "Pantry needs the camera to take a photo of this item. The photo is kept privately in the app on this phone " +
                        "(and in backups you make). Nothing is uploaded.",
                "Allow camera", access.request,
            )
        }
    }
}

@Composable
private fun Explain(text: String, button: String?, onClick: (() -> Unit)?) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("📷", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (button != null && onClick != null) {
                Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text(button, fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

/** Frame corners plus the demo's "sweep" line while looking up (still when motion is off). */
@Composable
private fun ScanFrame(motion: Boolean, lookingUp: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth(0.8f).aspectRatio(1.6f).border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(18.dp))) {
        if (lookingUp) {
            val y = if (motion) {
                val t = rememberInfiniteTransition(label = "sweep")
                t.animateFloat(0f, 1f, infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y").value
            } else 0.5f
            BoxWithSweep(y, accent)
        }
    }
}

@Composable
private fun BoxWithSweep(y: Float, accent: Color) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val travel = maxHeight - 5.dp
        Box(
            Modifier.padding(top = travel * y).fillMaxWidth().height(5.dp)
                .background(accent.copy(alpha = 0.85f), RoundedCornerShape(3.dp)),
        )
    }
}
