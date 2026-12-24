package com.example.features.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.sports.FootballApiPasscodeGuard
import com.example.ui.theme.harmoniSearchFieldColors
import kotlinx.coroutines.delay

@Composable
fun FootballApiPasscodeDialog(
    storedHashHex: String,
    storedSaltHex: String,
    onSetupPasscode: (hashHex: String, saltHex: String) -> Unit,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isSetupMode = remember(storedHashHex, storedSaltHex) {
        FootballApiPasscodeGuard.needsInitialSetup(storedHashHex, storedSaltHex)
    }

    var passcodeInput by remember { mutableStateOf("") }
    var confirmInput by remember { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockedUntilMs by remember { mutableLongStateOf(0L) }
    var remainingSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(lockedUntilMs) {
        if (lockedUntilMs <= 0L) {
            remainingSeconds = 0
            return@LaunchedEffect
        }
        while (true) {
            val left = ((lockedUntilMs - System.currentTimeMillis() + 999L) / 1000L).toInt()
            if (left <= 0) {
                remainingSeconds = 0
                lockedUntilMs = 0L
                failedAttempts = 0
                errorMessage = null
                break
            }
            remainingSeconds = left
            delay(500L)
        }
    }

    fun submit() {
        if (remainingSeconds > 0) return
        if (isSetupMode) {
            val trimmed = passcodeInput.trim()
            when {
                trimmed.length < 4 -> {
                    errorMessage = "Sandi minimal 4 karakter."
                }
                trimmed != confirmInput.trim() -> {
                    errorMessage = "Konfirmasi sandi tidak cocok."
                }
                else -> {
                    val (hashHex, saltHex) = FootballApiPasscodeGuard.hashNewPasscode(trimmed)
                    onSetupPasscode(hashHex, saltHex)
                    onVerified()
                }
            }
        } else {
            val ok = FootballApiPasscodeGuard.verify(
                input = passcodeInput,
                storedHashHex = storedHashHex,
                storedSaltHex = storedSaltHex
            )
            if (ok) {
                failedAttempts = 0
                errorMessage = null
                onVerified()
            } else {
                failedAttempts++
                passcodeInput = ""
                if (failedAttempts >= FootballApiPasscodeGuard.MAX_FAILED_ATTEMPTS) {
                    lockedUntilMs = System.currentTimeMillis() + FootballApiPasscodeGuard.LOCKOUT_DURATION_MS
                    errorMessage = "Terlalu banyak percobaan. Tunggu 30 detik."
                } else {
                    val left = FootballApiPasscodeGuard.MAX_FAILED_ATTEMPTS - failedAttempts
                    errorMessage = "Sandi salah ($left percobaan tersisa)."
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = cs.primary
            )
        },
        title = {
            Text(
                text = if (isSetupMode) "Atur Sandi API Sepak Bola" else "Masukkan Sandi API Sepak Bola",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isSetupMode) {
                        "Buat sandi baru untuk melindungi tombol aktivasi API Jadwal Bola (atau atur FOOTBALL_API_PASSCODE di panel Secrets AI Studio)."
                    } else {
                        "Masukkan sandi untuk mengaktifkan API Jadwal Bola."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                OutlinedTextField(
                    value = passcodeInput,
                    onValueChange = {
                        passcodeInput = it
                        if (remainingSeconds == 0) errorMessage = null
                    },
                    label = { Text(if (isSetupMode) "Sandi Baru" else "Sandi") },
                    singleLine = true,
                    enabled = remainingSeconds == 0,
                    visualTransformation = if (showPasscode) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPasscode = !showPasscode }) {
                            Icon(
                                imageVector = if (showPasscode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPasscode) "Sembunyikan sandi" else "Tampilkan sandi"
                            )
                        }
                    },
                    isError = errorMessage != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isSetupMode) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!isSetupMode) submit() }
                    ),
                    colors = harmoniSearchFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("football_passcode_input")
                )

                if (isSetupMode) {
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = {
                            confirmInput = it
                            errorMessage = null
                        },
                        label = { Text("Ulangi Sandi") },
                        singleLine = true,
                        visualTransformation = if (showPasscode) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = errorMessage != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        colors = harmoniSearchFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("football_passcode_confirm_input")
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = if (remainingSeconds > 0) {
                            "Terlalu banyak percobaan. Coba lagi dalam ${remainingSeconds} dtk."
                        } else errorMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { submit() },
                enabled = remainingSeconds == 0 && passcodeInput.isNotBlank() &&
                    (!isSetupMode || confirmInput.isNotBlank()),
                modifier = Modifier.testTag("football_passcode_confirm_btn")
            ) {
                Text(if (isSetupMode) "Simpan & Aktifkan" else "Aktifkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
