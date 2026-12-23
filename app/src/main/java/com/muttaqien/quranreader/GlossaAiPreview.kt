package com.muttaqien.quranreader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GlossaAiPreview(reference: VerseReference, active: Boolean, modifier: Modifier) {
    // This draft belongs only to the open ayah sheet. There is no send or storage path.
    var draft by remember(reference) { mutableStateOf(TextFieldValue()) }
    val focus = LocalFocusManager.current
    LaunchedEffect(active) {
        if (!active) focus.clearFocus()
    }
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val verse = "${reference.surah}:${reference.ayah}"
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LunaMark()
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Luna", style = typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Preview",
                            Modifier.background(colors.onSurface.copy(alpha = 0.08f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            style = typography.labelSmall, color = colors.onSurfaceVariant
                        )
                    }
                    Text("Questions won’t be sent.", style = typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            if (draft.text.isBlank()) {
                Column(Modifier.padding(top = 12.dp)) {
                    listOf("What is the main message of this ayah?", "Explain the Arabic wording.").forEach { prompt ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) {
                                    draft = TextFieldValue(prompt, selection = TextRange(prompt.length))
                                }.heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(prompt, Modifier.weight(1f).padding(end = 12.dp), style = typography.bodyMedium)
                            Text("↗", color = colors.onSurfaceVariant, fontSize = 17.sp)
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                .semantics { contentDescription = "Ask Luna about ayah $verse" },
            placeholder = { Text("Ask Luna about $verse…", style = typography.bodyMedium) },
            textStyle = typography.bodyMedium,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = colors.onSurface.copy(alpha = 0.22f),
                focusedBorderColor = colors.primary.copy(alpha = 0.75f)
            ),
            minLines = 1,
            maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            trailingIcon = {
                IconButton(
                    enabled = false,
                    onClick = {},
                    modifier = Modifier.semantics { contentDescription = "Send unavailable in preview" }
                ) {
                    Text("↑", fontSize = 21.sp, modifier = Modifier
                        .background(colors.onSurface.copy(alpha = 0.08f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
        )
    }
}

@Composable
private fun LunaMark() {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(38.dp).background(accent.copy(alpha = 0.11f), CircleShape)) {
        val d = size.minDimension
        val moon = Path().apply {
            moveTo(d * 0.56f, d * 0.22f)
            cubicTo(d * 0.14f, d * 0.20f, d * 0.12f, d * 0.77f, d * 0.50f, d * 0.78f)
            cubicTo(d * 0.64f, d * 0.79f, d * 0.76f, d * 0.69f, d * 0.78f, d * 0.57f)
            cubicTo(d * 0.55f, d * 0.68f, d * 0.37f, d * 0.39f, d * 0.56f, d * 0.22f)
            close()
        }
        drawPath(moon, accent)
    }
}
