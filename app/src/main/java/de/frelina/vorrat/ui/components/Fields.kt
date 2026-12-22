package de.frelina.vorrat.ui.components

import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import de.frelina.vorrat.R
import de.frelina.vorrat.domain.Validation
import de.frelina.vorrat.domain.ValidationError
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Auswahlfeld (kein Freitext) auf Basis von ExposedDropdownMenuBox. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SelectField(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    /** Angezeigter Text, wenn nichts ausgewählt ist (z. B. "Ohne Ort"). */
    emptyText: String? = null,
    /** Symbol vor jeder Option und vor der Auswahl im Feld. */
    optionIcon: (@Composable (T) -> Unit)? = null,
    extraItem: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected?.let(optionLabel) ?: emptyText ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            isError = isError,
            supportingText = supportingText,
            leadingIcon = if (selected != null && optionIcon != null) {
                { optionIcon(selected) }
            } else {
                null
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    leadingIcon = optionIcon?.let { icon -> { icon(option) } },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
            extraItem?.invoke { expanded = false }
        }
    }
}

/** Freitext mit Vorschlägen (z. B. Kategorien). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutocompleteField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    supportingText: (@Composable () -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val filtered = remember(value, suggestions) {
        suggestions.filter { it.contains(value.trim(), ignoreCase = true) && !it.equals(value.trim(), true) }.take(8)
    }
    ExposedDropdownMenuBox(
        expanded = expanded && filtered.isNotEmpty(),
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            label = { Text(label) },
            singleLine = true,
            supportingText = supportingText,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded && filtered.isNotEmpty(),
            onDismissRequest = { expanded = false },
        ) {
            filtered.forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = {
                    onValueChange(s)
                    expanded = false
                })
            }
        }
    }
}

/** Ganzzahl- bzw. Dezimal-Eingabe. */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: ValidationError?,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        textStyle = textStyle,
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { ErrorSupportingText(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

/**
 * Datumseingabe: Ziffern tippen (Punkte werden automatisch gesetzt, TT.MM.JJJJ oder TT.MM.JJ),
 * Auswahl per DatePicker oder – mit [scanEnabled] – Ablaufdatum per Kamera lesen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: ValidationError?,
    modifier: Modifier = Modifier,
    scanEnabled: Boolean = false,
) {
    var showPicker by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    // Eigene TextFieldValue, damit der Cursor nach dem automatisch gesetzten Punkt am Ende steht.
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    OutlinedTextField(
        value = field,
        onValueChange = { input ->
            val formatted = Validation.formatDateInput(input.text)
            field = TextFieldValue(formatted, TextRange(formatted.length))
            if (formatted != value) onValueChange(formatted)
        },
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { ErrorSupportingText(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            Row {
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.field_clear_date))
                    }
                }
                if (scanEnabled) {
                    IconButton(onClick = { showScanner = true }) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = stringResource(R.string.expiry_scan_title))
                    }
                }
                IconButton(onClick = { showPicker = true }) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.field_pick_date))
                }
            }
        },
        modifier = modifier,
    )
    if (showScanner) {
        ExpiryScanDialog(
            onDismiss = { showScanner = false },
            onDate = { date ->
                showScanner = false
                onValueChange(Validation.formatDate(date))
            },
        )
    }
    if (showPicker) {
        val current = (Validation.optionalDate(value) as? de.frelina.vorrat.domain.Validated.Ok)?.value
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (current ?: LocalDate.now())
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onValueChange(Validation.formatDate(date))
                    }
                    showPicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state = state) }
    }
}
