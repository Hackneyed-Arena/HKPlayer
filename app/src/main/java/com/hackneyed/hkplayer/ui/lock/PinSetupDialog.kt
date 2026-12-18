package com.hackneyed.hkplayer.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared 4-digit PIN dialog. When [requireCurrentPin] is set the user has to
 * prove the old PIN first; [onForgotPin] offers the device-credential recovery
 * path instead.
 */
@Composable
fun PinSetupDialog(
    title: String,
    requireCurrentPin: Boolean,
    verifyCurrentPin: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onForgotPin: (() -> Unit)? = null
) {
    var currentPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (requireCurrentPin) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter(Char::isDigit).take(4) },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(4) },
                    label = { Text("New 4-digit PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter(Char::isDigit).take(4) },
                    label = { Text("Confirm new PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { message ->
                    Text(
                        text = message,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (requireCurrentPin && onForgotPin != null) {
                    TextButton(onClick = onForgotPin) {
                        Text("Forgot current PIN?", fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    requireCurrentPin && !verifyCurrentPin(currentPin) ->
                        error = "Current PIN is wrong"

                    pin.length != 4 -> error = "PIN must be 4 digits"
                    pin != confirm -> error = "PINs do not match"
                    else -> onSave(pin)
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Shown once after a PIN is set: the only way back in when the device has no
 * screen lock to confirm.
 */
@Composable
fun RecoveryCodeDialog(
    code: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = "Save your recovery code",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = code,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "If you forget the PIN and the device has no screen lock " +
                        "to confirm, this code is the only way to reset the app lock. " +
                        "It is not stored in readable form and cannot be shown again.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("I saved it") }
        }
    )
}

/** Enter the recovery code when the device has no screen lock to confirm. */
@Composable
fun PinRecoveryCodeDialog(
    hasRecoveryCode: Boolean,
    verify: (String) -> Boolean,
    onDismiss: () -> Unit,
    onRecovered: () -> Unit,
    onUseDeviceCredential: (() -> Unit)? = null
) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("PIN recovery", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when {
                        hasRecoveryCode ->
                            "Enter the recovery code shown when you set the PIN" +
                                if (onUseDeviceCredential != null) {
                                    ", or confirm your device screen lock."
                                } else {
                                    "."
                                }
                        onUseDeviceCredential != null ->
                            "Confirm your device screen lock to reset the app PIN."
                        else ->
                            "No device screen lock and no recovery code are available. " +
                                "Clear HK Player's app data to remove the app lock."
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasRecoveryCode) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().take(8) },
                        label = { Text("Recovery code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
                if (onUseDeviceCredential != null) {
                    TextButton(onClick = onUseDeviceCredential) {
                        Text("Use device screen lock", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (hasRecoveryCode) {
                TextButton(onClick = {
                    if (verify(code)) onRecovered() else error = "That code is not correct"
                }) { Text("Reset PIN") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
