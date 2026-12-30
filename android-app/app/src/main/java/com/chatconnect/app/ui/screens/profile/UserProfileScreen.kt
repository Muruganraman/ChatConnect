package com.chatconnect.app.ui.screens.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chatconnect.app.ChatConnectApp
import com.chatconnect.app.data.model.UserDto
import com.chatconnect.app.ui.components.ErrorBanner
import com.chatconnect.app.ui.components.LoadingView
import com.chatconnect.app.ui.components.UserAvatar
import com.chatconnect.app.util.ResultState
import com.chatconnect.app.util.TimeFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    app: ChatConnectApp,
    targetUserId: Long?, // null => current logged-in user profile
    onNavigateBack: () -> Unit,
    onOpenChat: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var user by remember { mutableStateOf<UserDto?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showBioDialog by remember { mutableStateOf(false) }
    val isMyProfile = targetUserId == null

    val dpPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null || !isMyProfile) return@rememberLauncherForActivityResult
        scope.launch {
            snackbarHostState.showSnackbar("Uploading profile photo...")
            when (val upload = app.chatRepository.uploadMedia(context, uri)) {
                is ResultState.Success -> {
                    when (val saved = app.authRepository.updateProfile(upload.data.url, user?.bio)) {
                        is ResultState.Success -> {
                            user = saved.data
                            snackbarHostState.showSnackbar("Profile photo updated!")
                        }
                        is ResultState.Error -> snackbarHostState.showSnackbar(saved.message)
                        else -> Unit
                    }
                }
                is ResultState.Error -> snackbarHostState.showSnackbar(upload.message)
                else -> Unit
            }
        }
    }

    fun loadProfile() {
        scope.launch {
            isLoading = true
            errorMessage = null
            val result = if (isMyProfile) {
                app.authRepository.refreshMe()
            } else {
                app.chatRepository.getUserById(targetUserId!!)
            }
            when (result) {
                is ResultState.Success -> user = result.data
                is ResultState.Error -> errorMessage = result.message
                else -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(targetUserId) {
        loadProfile()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (isMyProfile) "My Profile" else "User Profile") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> LoadingView("Loading profile...")
            errorMessage != null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp)
            ) {
                ErrorBanner(message = errorMessage!!)
            }
            user != null -> {
                val u = user!!
                val blockedByMe = u.blockedByMe == true
                val blockedByOther = u.blockedByOther == true
                val isBlocked = blockedByMe || blockedByOther

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    UserAvatar(
                        username = u.username,
                        online = u.online,
                        showOnlineIndicator = !isBlocked,
                        size = 96.dp,
                        avatarUrl = u.avatarUrl,
                        modifier = if (isMyProfile) Modifier.clickable {
                            dpPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } else Modifier
                    )
                    if (isMyProfile) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = {
                            dpPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Rounded.CameraAlt, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Change Photo")
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = u.username,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            isMyProfile -> "Active account"
                            isBlocked -> "Blocked"
                            else -> TimeFormatter.formatLastSeen(u.online, u.lastSeen)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (u.online && !isBlocked) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            ProfileInfoRow(Icons.Rounded.Person, "Username", u.username)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (isMyProfile) Modifier.clickable { showBioDialog = true } else Modifier),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    ProfileInfoRow(
                                        Icons.Rounded.Info,
                                        "About / Bio",
                                        u.bio?.takeIf { it.isNotBlank() } ?: "Hey there! I am using Chellam."
                                    )
                                }
                                if (isMyProfile) {
                                    Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                            ProfileInfoRow(Icons.Rounded.Phone, "Mobile Number", u.mobileNumber)
                            if (!u.email.isNullOrBlank()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                                ProfileInfoRow(Icons.Rounded.Email, "Email", u.email)
                            }
                            if (!u.createdAt.isNullOrBlank()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                                ProfileInfoRow(
                                    Icons.Rounded.Schedule,
                                    "Member Since",
                                    TimeFormatter.formatConversationTime(u.createdAt)
                                )
                            }
                        }
                    }

                    if (!isMyProfile) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    when (val res = app.chatRepository.createOrGetConversation(u.id)) {
                                        is ResultState.Success -> onOpenChat(res.data.id)
                                        is ResultState.Error -> snackbarHostState.showSnackbar(res.message)
                                        else -> Unit
                                    }
                                }
                            },
                            enabled = !isBlocked,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Chat, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Private Message")
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = if (blockedByMe) {
                                        app.chatRepository.unblockUser(u.id)
                                    } else {
                                        app.chatRepository.blockUser(u.id)
                                    }
                                    when (res) {
                                        is ResultState.Success -> {
                                            snackbarHostState.showSnackbar(
                                                if (blockedByMe) "User unblocked." else "User blocked."
                                            )
                                            loadProfile()
                                        }
                                        is ResultState.Error -> snackbarHostState.showSnackbar(res.message)
                                        else -> Unit
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (blockedByMe) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (blockedByMe) "Unblock User" else "Block User")
                        }
                    }
                }
            }
        }
    }

    if (showBioDialog) {
        var bioInput by remember(user?.bio) { mutableStateOf(user?.bio.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showBioDialog = false },
            title = { Text("Edit About / Bio") },
            text = {
                OutlinedTextField(
                    value = bioInput,
                    onValueChange = { if (it.length <= 200) bioInput = it },
                    placeholder = { Text("Write a short bio...") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBioDialog = false
                    scope.launch {
                        when (val res = app.authRepository.updateProfile(user?.avatarUrl, bioInput)) {
                            is ResultState.Success -> {
                                user = res.data
                                snackbarHostState.showSnackbar("Bio updated!")
                            }
                            is ResultState.Error -> snackbarHostState.showSnackbar(res.message)
                            else -> Unit
                        }
                    }
                }) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showBioDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
