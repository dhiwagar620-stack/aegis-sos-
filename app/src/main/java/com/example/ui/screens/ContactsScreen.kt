package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.CachedContactEntity
import com.example.data.local.SyncStatus
import com.example.data.remote.InAppSosAlert
import com.example.data.remote.LinkedPhone
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

@Composable
fun ContactsScreen(
    currentUserId: String,
    personalPairingCode: String,
    linkedPhones: List<LinkedPhone>,
    incomingInAppAlerts: List<InAppSosAlert>,
    contacts: List<CachedContactEntity>,
    onLinkPhoneByCode: (String) -> Unit,
    onUnlinkPhone: (String) -> Unit,
    onAcknowledgeInAppAlert: (String) -> Unit,
    onResolveSentInAppAlert: (String) -> Unit,
    onOpenAppShare: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSaveContact: (
        contactId: String?,
        name: String,
        phoneNumber: String,
        relationship: String,
        autoSmsEnabled: Boolean,
        priorityOrder: Int
    ) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    var editingContact by remember { mutableStateOf<CachedContactEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "NETWORK & CONTACTS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Multi-phone in-app SOS alerts & pre-registered offline-cached SMS contacts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                MultiPhonePairingCard(
                    personalPairingCode = personalPairingCode,
                    linkedPhones = linkedPhones,
                    onLinkPhoneByCode = onLinkPhoneByCode,
                    onUnlinkPhone = onUnlinkPhone,
                    onOpenAppShare = onOpenAppShare,
                    onShowMessage = onShowMessage
                )
            }

            if (incomingInAppAlerts.isNotEmpty()) {
                item {
                    Text(
                        text = "LIVE IN-APP EMERGENCY ALERTS (${incomingInAppAlerts.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(incomingInAppAlerts.take(10), key = { "alert_${it.id}" }) { alert ->
                    InAppAlertFeedCard(
                        alert = alert,
                        currentUserId = currentUserId,
                        onAcknowledge = { onAcknowledgeInAppAlert(alert.id) },
                        onResolve = { onResolveSentInAppAlert(alert.id) }
                    )
                }
            }

            item {
                Text(
                    text = "PRE-REGISTERED SMS CONTACTS (${contacts.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (contacts.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianOutline, RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = ObsidianSurfaceHigh,
                                shape = CircleShape,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonAdd,
                                        contentDescription = null,
                                        tint = CrimsonPrimary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Add Your Trusted Circle",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "When you long-press SOS, Aegis automatically dispatches your live GPS coordinates and emergency photo alert to everyone listed here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    editingContact = null
                                    showDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonPrimary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("empty_add_contact_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Register First Contact")
                            }
                        }
                    }
                }
            } else {
                items(contacts, key = { it.id }) { contact ->
                    EmergencyContactCard(
                        contact = contact,
                        onToggleAutoSms = { enabled ->
                            onSaveContact(
                                contact.id,
                                contact.name,
                                contact.phoneNumber,
                                contact.relationship,
                                enabled,
                                contact.priorityOrder
                            )
                        },
                        onEdit = {
                            editingContact = contact
                            showDialog = true
                        },
                        onDelete = { onDeleteContact(contact.id) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingContact = null
                showDialog = true
            },
            containerColor = CrimsonPrimary,
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_contact_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Add emergency contact"
            )
        }
    }

    if (showDialog) {
        ContactEditorDialog(
            initial = editingContact,
            nextPriority = (contacts.size + 1).coerceIn(1, 20),
            onDismiss = { showDialog = false },
            onSave = { name, phone, relationship, autoSms, priority ->
                onSaveContact(
                    editingContact?.id,
                    name,
                    phone,
                    relationship,
                    autoSms,
                    priority
                )
                showDialog = false
            }
        )
    }
}

@Composable
private fun EmergencyContactCard(
    contact: CachedContactEntity,
    onToggleAutoSms: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isSynced = contact.syncStatus == SyncStatus.SYNCED
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
            .testTag("contact_card_${contact.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = CrimsonPrimary.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = contact.name.take(2).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = CrimsonPrimary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = contact.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = ObsidianSurfaceHigh,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = contact.relationship,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Phone,
                            contentDescription = null,
                            tint = EmeraldSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = contact.phoneNumber,
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_contact_${contact.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit ${contact.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_contact_${contact.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete ${contact.name}",
                        tint = CrimsonPrimary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (isSynced) EmeraldContainer else AmberContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSynced) Icons.Filled.CloudDone else Icons.Filled.CloudQueue,
                            contentDescription = null,
                            tint = if (isSynced) EmeraldSecondary else AmberTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isSynced) "SYNCED + OFFLINE READY" else "QUEUED FOR SYNC",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSynced) EmeraldSecondary else AmberTertiary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Sms,
                        contentDescription = null,
                        tint = if (contact.autoSmsEnabled) EmeraldSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Auto-SMS",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = contact.autoSmsEnabled,
                        onCheckedChange = onToggleAutoSms,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = EmeraldSecondary
                        ),
                        modifier = Modifier.testTag("toggle_sms_${contact.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactEditorDialog(
    initial: CachedContactEntity?,
    nextPriority: Int,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean, Int) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phoneNumber ?: "") }
    var relationship by remember { mutableStateOf(initial?.relationship ?: "Family") }
    var autoSms by remember { mutableStateOf(initial?.autoSmsEnabled ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Text(
                text = if (initial == null) "Register Emergency Contact" else "Edit Contact",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; validationError = null },
                    label = { Text("Phone Number (e.g. +15551234567)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_phone_input")
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    label = { Text("Relationship (Family, Partner, Doctor)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_relationship_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Automatic Emergency SMS", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = autoSms,
                        onCheckedChange = { autoSms = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldSecondary)
                    )
                }
                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        validationError = "Please enter a contact name."
                    } else if (phone.trim().length < 5) {
                        validationError = "Please enter a valid phone number (min 5 digits)."
                    } else {
                        onSave(
                            name.trim(),
                            phone.trim(),
                            relationship.trim().ifBlank { "Trusted Contact" },
                            autoSms,
                            initial?.priorityOrder ?: nextPriority
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CrimsonPrimary,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("save_contact_button")
            ) {
                Text("Save Contact")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
