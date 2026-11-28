package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** iOS camera comes later (M8); until then the screen explains it isn't available. */
@Composable
actual fun rememberCameraAccess(): CameraAccess = CameraAccess(CameraPermission.Unavailable, request = {}, openSettings = {})

@Composable
actual fun CameraPreview(
    mode: CameraMode, shutter: Int,
    onBarcode: (String) -> Unit, onPhoto: (String) -> Unit, onError: (String) -> Unit,
    modifier: Modifier,
) {
    Box(modifier)
}
