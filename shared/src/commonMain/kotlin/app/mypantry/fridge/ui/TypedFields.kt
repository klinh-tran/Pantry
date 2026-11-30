package app.mypantry.fridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mypantry.fridge.domain.DateEntry
import app.mypantry.fridge.domain.MAX_QTY
import app.mypantry.fridge.domain.QtyEntry
import app.mypantry.fridge.domain.formatQty

/** A hint or error under a typed field. */
data class FieldMessage(val text: String, val isError: Boolean)

/**
 * A label and its control side by side; from [LARGE_FONT_SCALE] the label goes above, so a big
 * font never pushes the control off a narrow screen (Z Flip cover width).
 */
@Composable
fun AdaptiveRow(label: String, content: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label)
            content()
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            content()
        }
    }
}

/** The message under a typed field: wraps at any font size, read out by TalkBack when it changes. */
@Composable
fun FieldMessageText(message: FieldMessage?) {
    message ?: return
    Text(
        message.text, style = MaterialTheme.typography.bodySmall,
        color = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * −, a typed whole number, +. A valid number counts as soon as it is typed; an empty or refused one
 * goes back to [qty] when the field is left (or Done). [original] = the value when the form opened
 * (a bigger one from an old backup may stay). [newLine]: Add and Review lines need at least 1.
 * [onMessage] gets the hint or error to show under the row (null = none).
 */
@Composable
fun QtyField(
    qty: Double, label: String, original: Double, newLine: Boolean,
    onChange: (Double) -> Unit, onMessage: (FieldMessage?) -> Unit,
) {
    val min = if (newLine) 1.0 else 0.0
    val current by rememberUpdatedState(qty)
    var text by rememberSaveable { mutableStateOf(formatQty(qty)) }
    var focused by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Steppers, Undo and other changes from outside show at once unless the user is typing.
    LaunchedEffect(qty) { if (!focused) text = formatQty(qty) }
    val focus = LocalFocusManager.current
    fun step(to: Double) {
        text = formatQty(to); error = null
        onMessage(if (to == 0.0 && !newLine) FieldMessage(QtyEntry.ZERO_HINT, false) else null)
        onChange(to)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = { step(QtyEntry.minus(current, min)) }, enabled = qty > min,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Decrease $label" },
        ) { Text("−", fontSize = iconTextSize(20.dp), modifier = Modifier.clearAndSetSemantics {}) }
        OutlinedTextField(
            value = text,
            onValueChange = { typed ->
                text = QtyEntry.accept(text, typed)
                when (val r = QtyEntry.check(text, original, newLine)) {
                    is QtyEntry.Result.Ok -> {
                        error = null
                        onMessage(if (r.zeroHint) FieldMessage(QtyEntry.ZERO_HINT, false) else null)
                        if (r.qty != current) onChange(r.qty)
                    }
                    QtyEntry.Result.Empty -> { error = null; onMessage(null) }
                    QtyEntry.Result.ZeroOnNewLine -> { error = null; onMessage(FieldMessage(QtyEntry.ZERO_NEW_LINE_HINT, false)) }
                    QtyEntry.Result.TooBig -> { error = QtyEntry.TOO_BIG; onMessage(FieldMessage(QtyEntry.TOO_BIG, true)) }
                }
            },
            singleLine = true, isError = error != null,
            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.padding(horizontal = 4.dp).width(88.dp)
                .onFocusChanged { s ->
                    if (focused && !s.isFocused) { // left the field: an empty or refused number goes back
                        text = formatQty(current); error = null
                        onMessage(if (current == 0.0 && !newLine) FieldMessage(QtyEntry.ZERO_HINT, false) else null)
                    }
                    focused = s.isFocused
                }
                .semantics {
                    contentDescription = label.replaceFirstChar { it.uppercase() }
                    error?.let { error(it) }
                },
        )
        FilledTonalIconButton(
            onClick = { step(QtyEntry.plus(current)) }, enabled = qty < MAX_QTY,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Increase $label" },
        ) { Text("+", fontSize = iconTextSize(20.dp), modifier = Modifier.clearAndSetSemantics {}) }
    }
}

/** Draws "02122026" as "02/12/2026"; the field holds only the digits, so the cursor never jumps over a slash. */
object DateSlashes : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val n = text.text.length
        return TransformedText(AnnotatedString(DateEntry.format(text.text)), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = DateEntry.toShown(offset, n)
            override fun transformedToOriginal(offset: Int) = DateEntry.toDigits(offset, n)
        })
    }
}

/** Days | Date, each at least 48 dp tall. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UseWithinSwitch(asDate: Boolean, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.semantics { contentDescription = "Use within" }) {
        listOf(false to "Days", true to "Date").forEachIndexed { i, (date, text) ->
            SegmentedButton(
                selected = asDate == date, onClick = { onChange(date) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = 2),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(text) }
        }
    }
}

/** The typed use-by date (DD/MM/YYYY, numeric keyboard). [message]: why it can't be saved yet, or the past-date warning. */
@Composable
fun UseByDateField(digits: String, message: FieldMessage?, onTyped: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = digits, onValueChange = { typed -> DateEntry.accept(digits, typed).let { if (it != digits) onTyped(it) } },
        label = { Text("Use-by date (DD/MM/YYYY)") }, placeholder = { Text("DD/MM/YYYY") },
        singleLine = true, isError = message?.isError == true,
        visualTransformation = DateSlashes,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        supportingText = message?.let { m -> { Text(m.text) } },
        // The label names the field, so TalkBack still reads the date itself (no content description over it).
        modifier = Modifier.fillMaxWidth().semantics { if (message?.isError == true) error(message.text) },
    )
}
