package com.krono.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krono.browser.core.designsystem.KronoColors
import com.krono.browser.core.designsystem.KronoRadii
import com.krono.browser.core.engine.WebDialogRequest
import com.krono.browser.core.engine.WebPermissionRequest

/**
 * Native Material 3 dialogs for GeckoView website permissions (mic, camera, location, storage)
 * and JavaScript/HTML prompts (alert, confirm, text prompt, and <select> dropdown pickers).
 */
@Composable
fun KronoWebPermissionDialog(request: WebPermissionRequest) {
    AlertDialog(
        onDismissRequest = request.onDeny,
        containerColor = KronoColors.Surface,
        shape = RoundedCornerShape(KronoRadii.Card),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = KronoColors.ChronoAmber,
                modifier = Modifier.size(26.dp),
            )
        },
        title = {
            Text(
                text = "Autorisation du site",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = KronoColors.InkPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = request.host,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KronoColors.ChronoAmber,
                )
                Text(
                    text = "Ce site souhaite accéder à : ${request.permissionLabel}.",
                    fontSize = 14.sp,
                    color = KronoColors.InkSecondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = request.onGrant,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KronoColors.ChronoAmber,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(KronoRadii.Control),
            ) {
                Text("Autoriser", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = request.onDeny) {
                Text("Refuser", color = KronoColors.InkSecondary)
            }
        },
    )
}

@Composable
fun KronoWebDialogHost(request: WebDialogRequest) {
    when (request) {
        is WebDialogRequest.Alert -> {
            AlertDialog(
                onDismissRequest = request.onDismiss,
                containerColor = KronoColors.Surface,
                shape = RoundedCornerShape(KronoRadii.Card),
                title = {
                    Text(
                        text = request.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KronoColors.InkPrimary,
                    )
                },
                text = {
                    Text(
                        text = request.message,
                        fontSize = 14.sp,
                        color = KronoColors.InkSecondary,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = request.onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KronoColors.ChronoAmber,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(KronoRadii.Control),
                    ) {
                        Text("OK", fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        is WebDialogRequest.Confirm -> {
            AlertDialog(
                onDismissRequest = request.onCancel,
                containerColor = KronoColors.Surface,
                shape = RoundedCornerShape(KronoRadii.Card),
                title = {
                    Text(
                        text = request.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KronoColors.InkPrimary,
                    )
                },
                text = {
                    Text(
                        text = request.message,
                        fontSize = 14.sp,
                        color = KronoColors.InkSecondary,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = request.onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KronoColors.ChronoAmber,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(KronoRadii.Control),
                    ) {
                        Text("Confirmer", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = request.onCancel) {
                        Text("Annuler", color = KronoColors.InkSecondary)
                    }
                },
            )
        }

        is WebDialogRequest.TextInput -> {
            var draft by remember(request) { mutableStateOf(request.defaultValue) }
            AlertDialog(
                onDismissRequest = request.onCancel,
                containerColor = KronoColors.Surface,
                shape = RoundedCornerShape(KronoRadii.Card),
                title = {
                    Text(
                        text = request.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KronoColors.InkPrimary,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (request.message.isNotBlank()) {
                            Text(
                                text = request.message,
                                fontSize = 13.5.sp,
                                color = KronoColors.InkSecondary,
                            )
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = KronoColors.ChronoAmber,
                                unfocusedBorderColor = KronoColors.HairlineStrong,
                                focusedTextColor = KronoColors.InkPrimary,
                                unfocusedTextColor = KronoColors.InkPrimary,
                                cursorColor = KronoColors.ChronoAmber,
                            ),
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { request.onConfirm(draft) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KronoColors.ChronoAmber,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(KronoRadii.Control),
                    ) {
                        Text("Valider", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = request.onCancel) {
                        Text("Annuler", color = KronoColors.InkSecondary)
                    }
                },
            )
        }

        is WebDialogRequest.ChoicePicker -> {
            AlertDialog(
                onDismissRequest = request.onCancel,
                containerColor = KronoColors.Surface,
                shape = RoundedCornerShape(KronoRadii.Card),
                title = {
                    Text(
                        text = request.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KronoColors.InkPrimary,
                    )
                },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(request.options, key = { it.id }) { opt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (opt.selected) KronoColors.ChronoAmber.copy(alpha = 0.14f)
                                        else KronoColors.SurfaceElevated,
                                    )
                                    .border(
                                        1.dp,
                                        if (opt.selected) KronoColors.ChronoAmber else KronoColors.Hairline,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { request.onSelect(opt.id) }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = opt.label,
                                    fontSize = 14.sp,
                                    fontWeight = if (opt.selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = KronoColors.InkPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (opt.selected) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = KronoColors.ChronoAmber,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = request.onCancel) {
                        Text("Fermer", color = KronoColors.InkSecondary)
                    }
                },
            )
        }
    }
}
