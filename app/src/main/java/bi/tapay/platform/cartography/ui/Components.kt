package bi.tapay.platform.cartography.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun TField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    enabled: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    hint: String? = null
) = OutlinedTextField(
    value = value,
    onValueChange = onValue,
    modifier = Modifier.fillMaxWidth(),
    enabled = enabled,
    singleLine = true,
    label = { Text(label) },
    shape = MaterialTheme.shapes.medium,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    supportingText = if (hint != null) {
        { Text(hint) }
    } else null
)

@Composable
fun Dlg(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmLabel: String = "Enregistrer",
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } },
    confirmButton = {
        TextButton(onClick = onConfirm, enabled = confirmEnabled) {
            Text(confirmLabel)
        }
    },
    dismissButton = {
        TextButton(onClick = onDismiss) {
            Text("Annuler")
        }
    }
)

@Composable
fun StatusChip(active: Boolean) = AssistChip(
    onClick = {},
    label = { Text(if (active) "Actif" else "Inactif") },
    colors = AssistChipDefaults.assistChipColors(
        labelColor = if (active) BrandGreen else MaterialTheme.colorScheme.error
    )
)

@Composable
fun SyncStateChip(syncState: String) {
    val (label, color) = when (syncState.uppercase()) {
        "SYNCED" -> "Synchronisé" to BrandGreen
        "CONFLICT" -> "Conflit" to MaterialTheme.colorScheme.error
        else -> "En attente" to MaterialTheme.colorScheme.secondary
    }
    AssistChip(
        onClick = {},
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = AssistChipDefaults.assistChipColors(labelColor = color)
    )
}

@Composable
fun Hint(text: String) = Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.primary.copy(alpha = .08f)
) {
    Text(text, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
}