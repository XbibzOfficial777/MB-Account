package app.mb.account.browser

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.mb.account.data.UrlResolver

/** Native dialogs for JavaScript / auth / SSL / geolocation prompts. */
@Composable
internal fun WebRequestDialog(
    request: WebRequest,
    onDismiss: () -> Unit,
    onGeolocationAllow: (WebRequest.Geolocation) -> Unit,
) {
    when (request) {
        is WebRequest.Alert -> AlertDialog(
            onDismissRequest = {
                request.result.cancel()
                onDismiss()
            },
            text = { Text(request.message) },
            confirmButton = {
                Button(onClick = {
                    request.result.confirm()
                    onDismiss()
                }) { Text("OK") }
            },
        )

        is WebRequest.Confirm -> AlertDialog(
            onDismissRequest = {
                request.result.cancel()
                onDismiss()
            },
            text = { Text(request.message) },
            confirmButton = {
                Button(onClick = {
                    request.result.confirm()
                    onDismiss()
                }) { Text("Ya") }
            },
            dismissButton = {
                TextButton(onClick = {
                    request.result.cancel()
                    onDismiss()
                }) { Text("Batal") }
            },
        )

        is WebRequest.Prompt -> {
            var value by remember { mutableStateOf(request.default) }
            AlertDialog(
                onDismissRequest = {
                    request.result.cancel()
                    onDismiss()
                },
                title = { Text(request.message) },
                text = {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        request.result.confirm(value)
                        onDismiss()
                    }) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        request.result.cancel()
                        onDismiss()
                    }) { Text("Batal") }
                },
            )
        }

        is WebRequest.HttpAuth -> {
            var username by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = {
                    request.handler.cancel()
                    onDismiss()
                },
                title = { Text("Masuk") },
                text = {
                    Column {
                        Text(
                            request.host,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Nama pengguna") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Kata sandi") },
                            singleLine = true,
                            visualTransformation = PasswordMaskTransformation,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            request.handler.proceed(username, password)
                            onDismiss()
                        },
                        enabled = username.isNotEmpty(),
                    ) { Text("Masuk") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        request.handler.cancel()
                        onDismiss()
                    }) { Text("Batal") }
                },
            )
        }

        is WebRequest.Ssl -> AlertDialog(
            onDismissRequest = {
                request.handler.cancel()
                onDismiss()
            },
            title = { Text("Sertifikat tidak valid") },
            text = { Text("Koneksi situs ini tidak aman. Tetap lanjut?") },
            confirmButton = {
                Button(
                    onClick = {
                        request.handler.proceed()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Lanjut") }
            },
            dismissButton = {
                TextButton(onClick = {
                    request.handler.cancel()
                    onDismiss()
                }) { Text("Batal") }
            },
        )

        is WebRequest.Geolocation -> AlertDialog(
            onDismissRequest = {
                request.callback.invoke(request.origin, false, false)
                onDismiss()
            },
            title = { Text("Akses lokasi") },
            text = {
                Text("${UrlResolver.displayHost(request.origin)} meminta lokasimu.")
            },
            confirmButton = {
                Button(onClick = { onGeolocationAllow(request) }) {
                    Text("Izinkan")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    request.callback.invoke(request.origin, false, false)
                    onDismiss()
                }) { Text("Tolak") }
            },
        )

        // Handled by launchers in BrowserScreen, never shown as a dialog.
        is WebRequest.Permission, is WebRequest.FileChooser -> Unit
    }
}

/** Masks password input with bullets, keeping cursor mapping 1:1. */
private val PasswordMaskTransformation = VisualTransformation { text ->
    TransformedText(
        AnnotatedString("•".repeat(text.text.length)),
        OffsetMapping.Identity,
    )
}
