package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.AiFeatures

/**
 * «الميزات» — the 100 AI features, each with a persisted toggle switch.
 * Opened from the «الميزات» button in Settings. Enabling a feature adds its
 * instruction to the system prompt sent to the existing AI engines.
 */
@Composable
fun AiFeaturesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var states by remember {
        mutableStateOf(AiFeatures.all.associate { it.id to AiFeatures.isEnabled(context, it.id) })
    }
    var query by remember { mutableStateOf("") }
    val visible = if (query.isBlank()) AiFeatures.all
    else AiFeatures.all.filter { it.title.contains(query.trim()) }
    val enabledCount = states.values.count { it }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "✨ الميزات",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) { Text("إغلاق") }
                }
                Text(
                    text = "100 ميزة ذكاء اصطناعي — فعّل ما تريد منها وسيُطبَّق في المحادثة. المفعّلة الآن: $enabledCount",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("ابحث عن ميزة…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = {
                        AiFeatures.all.forEach { AiFeatures.setEnabled(context, it.id, true) }
                        states = AiFeatures.all.associate { it.id to true }
                    }) { Text("تفعيل الكل") }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = {
                        AiFeatures.all.forEach { AiFeatures.setEnabled(context, it.id, false) }
                        states = AiFeatures.all.associate { it.id to false }
                    }) { Text("إيقاف الكل") }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(visible, key = { it.id }) { feature ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = feature.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = feature.instruction,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = states[feature.id] == true,
                                onCheckedChange = { checked ->
                                    AiFeatures.setEnabled(context, feature.id, checked)
                                    states = states + (feature.id to checked)
                                }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
