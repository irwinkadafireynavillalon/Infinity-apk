package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChatSessionEntity
import com.example.data.local.InfinitySettings
import com.example.domain.model.CoreModuleId
import com.example.ui.theme.InfinityBorderSubtle
import com.example.ui.theme.InfinityGold
import com.example.ui.theme.InfinityOnGold
import com.example.ui.theme.InfinityOnlineGreen
import com.example.ui.theme.InfinitySurfaceCard
import com.example.ui.theme.InfinitySurfaceDark
import com.example.ui.theme.InfinitySurfaceElevated
import com.example.ui.theme.InfinityTextPrimary
import com.example.ui.theme.InfinityTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InfinityDrawerContent(
    sessions: List<ChatSessionEntity>,
    activeSessionId: String?,
    currentRoute: String,
    settings: InfinitySettings,
    matchingMessageSessionIds: Set<String> = emptySet(),
    onSearchFullText: (String) -> Unit = {},
    onTogglePinSession: (String) -> Unit = {},
    onNewChat: () -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onNavigateModule: (CoreModuleId) -> Unit,
    onShareApp: () -> Unit = {},
    onOpenPermissionAudit: () -> Unit = {},
    onOpenSettings: () -> Unit,
    activeOpenModules: List<CoreModuleId> = listOf(CoreModuleId.CHATBOT)
) {
    var modulesExpanded by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("Todas") }

    LaunchedEffect(searchQuery) {
        onSearchFullText(searchQuery)
    }

    val folders = remember(sessions) {
        listOf("Todas") + sessions.map { it.folderName.ifBlank { "General" } }.distinct().sorted()
    }

    val filteredSessions = remember(sessions, searchQuery, selectedFolder, matchingMessageSessionIds) {
        sessions.filter { session ->
            val folderMatch = selectedFolder == "Todas" || session.folderName.equals(selectedFolder, ignoreCase = true)
            val textMatch = searchQuery.isBlank() ||
                session.title.contains(searchQuery, ignoreCase = true) ||
                session.folioTag.contains(searchQuery, ignoreCase = true) ||
                session.tagsCsv.contains(searchQuery, ignoreCase = true) ||
                session.id in matchingMessageSessionIds
            folderMatch && textMatch
        }
    }
    val dateFormatter = remember {
        SimpleDateFormat("dd MMM yyyy hh:mm a", Locale("es", "MX"))
    }

    ModalDrawerSheet(
        drawerContainerColor = InfinitySurfaceDark,
        drawerContentColor = InfinityTextPrimary,
        modifier = Modifier.width(316.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.infinity_logo),
                    contentDescription = stringResource(R.string.cd_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_brand_upper),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = InfinityGold
                )
            }

            Button(
                onClick = onNewChat,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = InfinityGold, contentColor = InfinityOnGold),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth().testTag("drawer_new_chat_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Nueva charla", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar texto, tag o folio...", style = MaterialTheme.typography.labelMedium) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(18.dp))
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("drawer_search_input")
            )

            if (folders.size > 2) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                    items(folders) { folder ->
                        FilterChip(
                            selected = selectedFolder == folder,
                            onClick = { selectedFolder = folder },
                            label = { Text(folder, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.history_header),
                style = MaterialTheme.typography.labelMedium,
                color = InfinityTextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (filteredSessions.isEmpty()) {
                    item {
                        Text(
                            text = if (sessions.isEmpty()) "Sin conversaciones guardadas todavía." else "Sin coincidencias para \"$searchQuery\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InfinityTextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    items(filteredSessions, key = { it.id }) { session ->
                        val isSelected = session.id == activeSessionId && currentRoute == CoreModuleId.CHATBOT.route
                        val folioTag = session.folioTag.ifBlank { "INF-${session.id.take(4).uppercase()}" }
                        Surface(
                            color = if (isSelected) InfinitySurfaceCard else InfinitySurfaceDark,
                            shape = RoundedCornerShape(12.dp),
                            border = if (isSelected) BorderStroke(1.dp, InfinityGold.copy(alpha = 0.45f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectSession(session.id) }
                                .testTag("history_item_${session.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 7.dp, bottom = 7.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = InfinityTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$folioTag · ${session.folderName} · ${dateFormatter.format(Date(session.updatedAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InfinityTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onTogglePinSession(session.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Anclar conversación",
                                        tint = if (session.isPinned) InfinityGold else InfinityTextSecondary.copy(alpha = 0.5f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSession(session.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Eliminar conversación",
                                        tint = InfinityTextSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                color = InfinitySurfaceElevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, InfinityBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { modulesExpanded = !modulesExpanded }
                            .padding(vertical = 4.dp)
                            .testTag("drawer_modules_toggle")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(InfinityGold)
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, tint = InfinityOnGold, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.modules_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = InfinityTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(color = InfinityGold.copy(alpha = 0.16f), shape = CircleShape) {
                            Text(
                                text = "${CoreModuleId.entries.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = InfinityGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(if (modulesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = InfinityGold)
                    }

                    AnimatedVisibility(visible = modulesExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 8.dp)) {
                            CoreModuleId.entries.forEach { module ->
                                val isOnline = when (module) {
                                    CoreModuleId.CHATBOT -> !settings.isOfflineMode
                                    CoreModuleId.STUDIO -> settings.moduleStudioOnline
                                    CoreModuleId.TOOLS -> settings.moduleToolsOnline
                                    CoreModuleId.SYSTEM -> settings.moduleSystemOnline
                                    CoreModuleId.FILES -> settings.moduleFilesOnline
                                    CoreModuleId.BROWSER -> settings.moduleBrowserOnline
                                    CoreModuleId.TERMINAL -> settings.moduleTerminalOnline
                                    CoreModuleId.SERVER -> settings.moduleServerOnline
                                    CoreModuleId.SECURITY -> settings.moduleSecurityOnline
                                    CoreModuleId.MEDIA -> settings.moduleMediaOnline
                                    CoreModuleId.PORTAL -> settings.modulePortalOnline
                                    CoreModuleId.AUTOMATION -> settings.moduleAutomationOnline
                                    CoreModuleId.ALPHA -> true
                                }
                                DrawerModuleRow(
                                    module = module,
                                    icon = moduleIcon(module),
                                    isOnline = isOnline,
                                    isSelected = currentRoute == module.route,
                                    isInActiveWindow = module in activeOpenModules,
                                    onClick = { onNavigateModule(module) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = InfinityBorderSubtle)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenPermissionAudit)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("drawer_permission_audit_button")
            ) {
                Icon(Icons.Rounded.Security, contentDescription = "Auditoría de Permisos", tint = InfinityGold, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Centro de Permisos (Play Audit)", style = MaterialTheme.typography.titleSmall, color = InfinityTextPrimary)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onShareApp)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("drawer_share_app_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Compartir aplicación", tint = InfinityGold, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Compartir aplicación (APK / Link)", style = MaterialTheme.typography.titleSmall, color = InfinityTextPrimary)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .testTag("drawer_settings_button")
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleMedium, color = InfinityTextPrimary)
            }
        }
    }
}

@Composable
private fun DrawerModuleRow(
    module: CoreModuleId,
    icon: ImageVector,
    isOnline: Boolean,
    isSelected: Boolean,
    isInActiveWindow: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) InfinitySurfaceCard else InfinitySurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp)
            .testTag("drawer_module_${module.route}")
    ) {
        Icon(icon, contentDescription = null, tint = InfinityGold, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = module.title,
            style = MaterialTheme.typography.bodyMedium,
            color = InfinityTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isInActiveWindow) {
            Text(
                text = "•",
                style = MaterialTheme.typography.labelLarge,
                color = InfinityGold,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = if (isOnline) stringResource(R.string.status_online) else stringResource(R.string.status_offline),
            style = MaterialTheme.typography.labelMedium,
            color = if (isOnline) InfinityOnlineGreen else InfinityTextSecondary
        )
    }
}

private fun moduleIcon(module: CoreModuleId): ImageVector = when (module) {
    CoreModuleId.CHATBOT -> Icons.Rounded.ChatBubbleOutline
    CoreModuleId.STUDIO -> Icons.Rounded.Code
    CoreModuleId.TOOLS -> Icons.Rounded.Build
    CoreModuleId.SYSTEM -> Icons.Rounded.PhoneAndroid
    CoreModuleId.FILES -> Icons.Rounded.FolderOpen
    CoreModuleId.BROWSER -> Icons.Rounded.Public
    CoreModuleId.TERMINAL -> Icons.Rounded.Terminal
    CoreModuleId.SERVER -> Icons.Rounded.Dns
    CoreModuleId.SECURITY -> Icons.Rounded.Shield
    CoreModuleId.MEDIA -> Icons.Rounded.PlayCircle
    CoreModuleId.PORTAL -> Icons.Rounded.Hub
    CoreModuleId.AUTOMATION -> Icons.Rounded.AutoMode
    CoreModuleId.ALPHA -> Icons.Rounded.Security
}
