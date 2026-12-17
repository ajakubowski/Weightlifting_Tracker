package com.codex.weightliftingtracker.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun ConfirmAction(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { Button(onClick = onConfirm) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun NumericField(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    signed: Boolean = false,
    onChange: (String) -> Unit,
) {
    // Keep partial input such as "12." intact. An external change (copy, unit switch) resets it.
    var draft by remember(label) { mutableStateOf<Pair<String, String>?>(null) }
    val shown = draft?.takeIf { it.first == value }?.second ?: value
    OutlinedTextField(
        value = shown,
        onValueChange = { raw ->
            val text = raw.replace(',', '.')
            val magnitude = if (signed) text.removePrefix("-") else text
            val valid = if (decimal) magnitude.matches(Regex("[0-9]{0,6}(\\.[0-9]{0,2})?"))
                else magnitude.length <= 5 && magnitude.all { it in '0'..'9' }
            if (valid) {
                val normalized = if (decimal) text.toDoubleOrNull()?.let(::formatNumber)
                    else text.toIntOrNull()?.toString()
                draft = (normalized ?: "") to raw
                onChange(text)
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = when {
            signed -> KeyboardType.Text
            decimal -> KeyboardType.Decimal
            else -> KeyboardType.Number
        }),
        label = { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
        modifier = modifier,
    )
}
