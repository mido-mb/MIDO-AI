package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.cloud.VaultCrypto
import com.example.ui.VaultPrompt

/**
 * The one screen that makes cloud backup honest. Keys are encrypted on the
 * phone with a passphrase only the owner knows, so neither the app's maker
 * nor anyone with the database can read them. The wording says plainly that
 * forgetting it means entering the keys again, because nobody can reset it.
 */
@Composable
fun VaultPassphraseDialog(
    prompt: VaultPrompt,
    onSubmit: (String) -> Unit,
    onSkip: () -> Unit,
    onForgot: () -> Unit
) {
    var passphrase by remember(prompt) { mutableStateOf("") }
    var confirmation by remember(prompt) { mutableStateOf("") }
    var error by remember(prompt) { mutableStateOf<String?>(null) }
    val creating = prompt is VaultPrompt.Create

    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(if (creating) "كلمة سرّ مفاتيحك" else "افتح مفاتيحك") },
        text = {
            Column {
                Text(
                    if (creating) {
                        "اختار كلمة سرّ تحمي مفاتيحك قبل ما تطلع لحسابك. التشفير يصرا في " +
                            "تلفونك، وكلمة السرّ ما تخرجش منو، فحتى صانع التطبيق ما يقدرش " +
                            "يقرا مفاتيحك.\n\nاحتفظ بيها مليح: إذا نسيتها، ما كاش اللي يرجّعها، " +
                            "وراح تعاود تدخل المفاتيح من جديد."
                    } else {
                        "مفاتيحك محفوظة في حسابك ومشفرة بكلمة السرّ اللي اخترتها. " +
                            "دخلها باش يرجعو لهذا التلفون."
                    }
                )
                if (prompt is VaultPrompt.Unlock && prompt.wrongPassphrase) {
                    Spacer(Modifier.height(8.dp))
                    Text("كلمة السرّ هذي ما فتحتش المفاتيح. عاود جرّب.")
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text("كلمة السرّ") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (creating) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = { confirmation = it; error = null },
                        label = { Text("عاودها باش نتأكدو") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it)
                }
                if (!creating) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onForgot) {
                        Text("نسيتها — نعاود ندخل المفاتيح من جديد")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    passphrase.length < VaultCrypto.MIN_PASSPHRASE_LENGTH ->
                        error = "لازم ${VaultCrypto.MIN_PASSPHRASE_LENGTH} حروف على الأقل."
                    creating && passphrase != confirmation ->
                        error = "الكلمتين ما تطابقوش."
                    else -> onSubmit(passphrase)
                }
            }) { Text(if (creating) "احفظ وشفّر" else "افتح المفاتيح") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) {
                Text(if (creating) "مشي ذرك، خليهم في التلفون برك" else "من بعد")
            }
        }
    )
}
