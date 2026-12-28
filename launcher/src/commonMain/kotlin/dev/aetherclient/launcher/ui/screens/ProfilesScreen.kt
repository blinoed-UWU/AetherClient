package dev.aetherclient.launcher.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aetherclient.launcher.core.i18n.LauncherStrings
import dev.aetherclient.launcher.core.model.ClientProfileItem
import dev.aetherclient.launcher.core.model.ProfileTemplate
import dev.aetherclient.launcher.core.profiles.ProfileRepository
import dev.aetherclient.launcher.ui.components.AetherBanner
import dev.aetherclient.launcher.ui.components.AetherMotion
import dev.aetherclient.launcher.ui.components.AetherSegmentChip
import dev.aetherclient.launcher.ui.components.AetherTooltip
import dev.aetherclient.launcher.ui.components.BannerTone
import dev.aetherclient.launcher.ui.components.CompactTextInput
import dev.aetherclient.launcher.ui.components.ElasticActionChip
import dev.aetherclient.launcher.ui.components.ElasticIconButton
import dev.aetherclient.launcher.ui.components.EmptyStateBlock
import dev.aetherclient.launcher.ui.components.LiquidGlassCard
import dev.aetherclient.launcher.ui.components.PillBadge
import dev.aetherclient.launcher.ui.state.LauncherController
import dev.aetherclient.launcher.ui.theme.LocalAetherColors
import dev.aetherclient.launcher.ui.theme.tabularMono
import kotlin.math.abs

private val FriendAvatarPalette = listOf(
    Color(0xFF7C5CFF),
    Color(0xFF0EA5E9),
    Color(0xFF10B981),
    Color(0xFFF43F5E),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
    Color(0xFF14B8A6),
    Color(0xFF6366F1)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(controller: LauncherController) {
    val isEn = controller.isEnglish
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    var newProfileName by remember { mutableStateOf("") }
    var profileSearch by remember { mutableStateOf("") }
    var expandedProfileName by remember { mutableStateOf<String?>(null) }
    var pendingDeleteProfile by remember { mutableStateOf<String?>(null) }
    var pendingRenameProfile by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    var newFriendName by remember { mutableStateOf("") }
    var friendSearch by remember { mutableStateOf("") }

    val filteredProfiles = remember(controller.profiles, profileSearch) {
        val q = profileSearch.trim()
        if (q.isEmpty()) controller.profiles
        else controller.profiles.filter { it.name.contains(q, ignoreCase = true) }
    }

    val filteredFriends = remember(controller.friends, friendSearch) {
        val q = friendSearch.trim()
        if (q.isEmpty()) controller.friends
        else controller.friends.filter { it.contains(q, ignoreCase = true) }
    }

    val friendInputInvalid = newFriendName.trim().isNotEmpty() &&
        newFriendName.trim().split(Regex("""[\s,;]+""")).any { it.isNotEmpty() && !ProfileRepository.isValidMinecraftUsername(it) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Column: Client Config Profiles + Templates + Inspector
        LiquidGlassCard(
            modifier = Modifier
                .weight(1.30f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Конфиги клиента", "Client Configs"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ElasticIconButton(
                            icon = Icons.Rounded.FileUpload,
                            contentDescription = tr("Импорт .json файла", "Import .json file"),
                            onClick = { controller.importProfileFromFile() },
                            size = 28.dp
                        )
                        ElasticActionChip(
                            text = tr("Папка", "Folder"),
                            icon = Icons.Rounded.FolderOpen,
                            onClick = { controller.openConfigsFolder() }
                        )
                    }
                }

                // Create / Clipboard Import Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactTextInput(
                        value = newProfileName,
                        onValueChange = { if (it.length <= 28) newProfileName = it },
                        placeholder = tr("Имя нового профиля...", "New profile name..."),
                        onSubmit = {
                            if (newProfileName.isNotBlank()) {
                                controller.createProfileFromCurrent(newProfileName)
                                newProfileName = ""
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AetherTooltip(tr("Сохранить текущий конфиг", "Save current config as profile")) {
                        Button(
                            onClick = {
                                controller.createProfileFromCurrent(newProfileName)
                                newProfileName = ""
                            },
                            enabled = newProfileName.isNotBlank(),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(34.dp).pointerHoverIcon(PointerIcon.Hand)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    ElasticIconButton(
                        icon = Icons.Rounded.ContentPaste,
                        contentDescription = tr("Импорт aether:// из буфера", "Import aether:// from clipboard"),
                        onClick = {
                            controller.importProfileFromClipboard(newProfileName)
                            newProfileName = ""
                        },
                        size = 34.dp
                    )
                }

                // Search + Starter Templates Strip (two clean rows so 760dp never clips chips)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CompactTextInput(
                        value = profileSearch,
                        onValueChange = { profileSearch = it },
                        placeholder = tr("Поиск профилей...", "Search profiles..."),
                        leadingIcon = Icons.Rounded.Search,
                        showClear = true,
                        height = 29.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AetherSegmentChip(
                            label = "PvP 1.21",
                            icon = Icons.Rounded.AutoAwesome,
                            selected = false,
                            onClick = { controller.createProfileFromTemplate(ProfileTemplate.PVP_121) }
                        )
                        AetherSegmentChip(
                            label = "Clean SMP",
                            selected = false,
                            onClick = { controller.createProfileFromTemplate(ProfileTemplate.CLEAN_SMP) }
                        )
                        AetherSegmentChip(
                            label = "Cinematic",
                            selected = false,
                            onClick = { controller.createProfileFromTemplate(ProfileTemplate.CINEMATIC) }
                        )
                    }
                }

                AetherBanner(
                    message = controller.profileBanner,
                    tone = BannerTone.INFO,
                    onDismiss = { controller.dismissProfileBanner() }
                )

                // Profiles LazyColumn with smooth animateItem() + expandable Inspector
                if (filteredProfiles.isEmpty()) {
                    EmptyStateBlock(
                        icon = Icons.Rounded.FolderCopy,
                        title = tr("Профили не найдены", "No matching profiles"),
                        subtitle = tr("Измените фильтр поиска или создайте новый профиль.", "Try clearing the search query or create a new profile."),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredProfiles, key = { it.name }) { prof ->
                            ProfileRowCard(
                                prof = prof,
                                expanded = expandedProfileName == prof.name,
                                isEn = isEn,
                                onToggleExpand = {
                                    expandedProfileName = if (expandedProfileName == prof.name) null else prof.name
                                },
                                onActivate = { controller.activateProfile(prof.name) },
                                onSaveCurrent = { controller.saveCurrentIntoProfile(prof.name) },
                                onDuplicate = { controller.duplicateProfile(prof.name) },
                                onRename = {
                                    pendingRenameProfile = prof.name
                                    renameDraft = prof.name
                                },
                                onExportClipboard = { controller.exportProfileToClipboard(prof.name) },
                                onExportFile = { controller.exportProfileToFile(prof.name) },
                                onRequestDelete = { pendingDeleteProfile = prof.name },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

        // Right Column: Friends Manager with search, validation & monogram avatars
        LiquidGlassCard(
            modifier = Modifier
                .weight(0.70f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Друзья", "Friends"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    PillBadge(
                        text = "${controller.friends.size}",
                        containerColor = ext.successContainer,
                        contentColor = ext.success
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactTextInput(
                        value = newFriendName,
                        onValueChange = { if (it.length <= 64) newFriendName = it },
                        placeholder = tr("Ник игрока...", "Username..."),
                        isError = friendInputInvalid,
                        onSubmit = {
                            if (newFriendName.isNotBlank() && !friendInputInvalid) {
                                controller.addFriend(newFriendName)
                                newFriendName = ""
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AetherTooltip(tr("Добавить друга (Enter)", "Add friend (Enter)")) {
                        Button(
                            onClick = {
                                if (newFriendName.isNotBlank() && !friendInputInvalid) {
                                    controller.addFriend(newFriendName)
                                    newFriendName = ""
                                }
                            },
                            enabled = newFriendName.isNotBlank() && !friendInputInvalid,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(34.dp).pointerHoverIcon(PointerIcon.Hand)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (friendInputInvalid) {
                    Text(
                        text = tr("3–16 символов: латиница, цифры или _", "3–16 chars: letters, digits, or _"),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.danger
                    )
                }

                AetherBanner(
                    message = controller.friendBanner,
                    tone = BannerTone.WARNING,
                    onDismiss = { controller.dismissFriendBanner() }
                )

                if (controller.friends.size >= 3) {
                    CompactTextInput(
                        value = friendSearch,
                        onValueChange = { friendSearch = it },
                        placeholder = tr("Фильтр друзей...", "Filter friends..."),
                        leadingIcon = Icons.Rounded.Search,
                        showClear = true,
                        height = 29.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (controller.friends.isEmpty()) {
                    EmptyStateBlock(
                        icon = Icons.Rounded.PersonAdd,
                        title = tr("Список друзей пуст", "No friends added yet"),
                        subtitle = tr("Добавьте ник (A-Z, 0-9, _) здесь или СКМ в игре.", "Add a Minecraft username here or middle-click in-game."),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else if (filteredFriends.isEmpty()) {
                    EmptyStateBlock(
                        icon = Icons.Rounded.Search,
                        title = tr("Никого не найдено", "No matches"),
                        subtitle = tr("Попробуйте другой запрос поиска.", "Try another search query."),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(filteredFriends, key = { it.lowercase() }) { friend ->
                            val avatarColor = remember(friend) {
                                FriendAvatarPalette[abs(friend.lowercase().hashCode()) % FriendAvatarPalette.size]
                            }
                            val initials = remember(friend) {
                                friend.take(2).uppercase()
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.65f else 0.92f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().animateItem()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(avatarColor.copy(alpha = if (ext.isDark) 0.24f else 0.18f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (ext.isDark) avatarColor else avatarColor.copy(alpha = 0.95f)
                                            )
                                        }
                                        Text(
                                            text = friend,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    ElasticIconButton(
                                        icon = Icons.Rounded.DeleteOutline,
                                        contentDescription = tr("Удалить друга", "Remove friend"),
                                        onClick = { controller.removeFriend(friend) },
                                        size = 26.dp,
                                        dangerHover = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog (prevents accidental profile loss!)
    pendingDeleteProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteProfile = null },
            title = { Text(tr("Удалить профиль «$target»?", "Delete profile \"$target\"?")) },
            text = {
                Text(
                    tr(
                        "Файл $target.json будет удалён. Если этот профиль был активен, клиент переключится на базовый client.json.",
                        "File $target.json will be deleted. If this profile was active, the client will safely fall back to client.json."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.deleteProfile(target)
                        pendingDeleteProfile = null
                    }
                ) {
                    Text(tr("Удалить", "Delete"), color = ext.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProfile = null }) {
                    Text(tr("Отмена", "Cancel"))
                }
            }
        )
    }

    // Rename Dialog
    pendingRenameProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRenameProfile = null },
            title = { Text(tr("Переименовать профиль", "Rename Profile")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("Новое имя для «$target»:", "New name for \"$target\":"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CompactTextInput(
                        value = renameDraft,
                        onValueChange = { if (it.length <= 28) renameDraft = it },
                        placeholder = tr("Имя профиля...", "Profile name..."),
                        onSubmit = {
                            if (renameDraft.isNotBlank()) {
                                controller.renameProfile(target, renameDraft)
                                pendingRenameProfile = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = renameDraft.isNotBlank(),
                    onClick = {
                        controller.renameProfile(target, renameDraft)
                        pendingRenameProfile = null
                    }
                ) {
                    Text(tr("Сохранить", "Save"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRenameProfile = null }) {
                    Text(tr("Отмена", "Cancel"))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileRowCard(
    prof: ClientProfileItem,
    expanded: Boolean,
    isEn: Boolean,
    onToggleExpand: () -> Unit,
    onActivate: () -> Unit,
    onSaveCurrent: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onExportClipboard: () -> Unit,
    onExportFile: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalAetherColors.current
    fun tr(ru: String, en: String): String = LauncherStrings.tr(isEn, ru, en)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (prof.isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = if (ext.isDark) 0.14f else 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (ext.isDark) 0.65f else 0.92f)
        },
        border = BorderStroke(
            1.dp,
            if (prof.isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable { onToggleExpand() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Line 1: Full profile name + Active pill on left, timestamp on right (zero squeeze from action buttons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Text(
                        text = prof.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (prof.isActive) {
                        PillBadge(
                            text = tr("Активен", "Active"),
                            containerColor = ext.successContainer,
                            contentColor = ext.success
                        )
                    }
                }
                Text(
                    text = prof.modifiedLabel,
                    style = MaterialTheme.typography.labelSmall.tabularMono(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            // Line 2: Module count + compact overflow menu (replaces noisy 6-icon strip)
            var menuExpanded by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = LauncherStrings.formatModulesCount(prof.enabledCount, isEn),
                    style = MaterialTheme.typography.labelSmall.tabularMono(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!prof.isActive) {
                        ElasticIconButton(
                            icon = Icons.Rounded.Check,
                            contentDescription = tr("Активировать", "Activate"),
                            onClick = onActivate,
                            size = 24.dp
                        )
                    }
                    ElasticIconButton(
                        icon = Icons.Rounded.Save,
                        contentDescription = tr("Сохранить текущий конфиг сюда", "Save current into profile"),
                        onClick = onSaveCurrent,
                        size = 24.dp
                    )
                    ElasticIconButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = tr("Экспорт aether://", "Export aether://"),
                        onClick = onExportClipboard,
                        size = 24.dp
                    )
                    Box {
                        ElasticIconButton(
                            icon = Icons.Rounded.MoreHoriz,
                            contentDescription = tr("Ещё действия", "More actions"),
                            onClick = { menuExpanded = true },
                            size = 24.dp
                        )
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            DropdownMenuItem(
                                text = { Text(tr("Дублировать", "Duplicate")) },
                                leadingIcon = { Icon(Icons.Rounded.FileCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicate()
                                }
                            )
                            if (prof.name != "client") {
                                DropdownMenuItem(
                                    text = { Text(tr("Переименовать", "Rename")) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    onClick = {
                                        menuExpanded = false
                                        onRename()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(tr("Экспорт .json", "Export .json")) },
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    menuExpanded = false
                                    onExportFile()
                                }
                            )
                            if (prof.name != "client") {
                                DropdownMenuItem(
                                    text = { Text(tr("Удалить", "Delete"), color = ext.danger) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = ext.danger,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onRequestDelete()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Profile Inspector (Category breakdown, Favorites, HUD count)
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(150)) + expandVertically(tween(170, easing = AetherMotion.EaseOutStrong)),
                exit = fadeOut(tween(100)) + shrinkVertically(tween(130))
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                ) {
                    if (prof.categoryCounts.isEmpty()) {
                        PillBadge(
                            text = tr("Нет включённых модулей", "No enabled modules"),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        prof.categoryCounts.entries.sortedByDescending { it.value }.forEach { (cat, count) ->
                            PillBadge(
                                text = "${LauncherStrings.categoryLabel(cat, isEn)} · $count",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    if (prof.favoritesCount > 0) {
                        PillBadge(
                            text = "${prof.favoritesCount}",
                            icon = Icons.Rounded.Star,
                            containerColor = ext.warningContainer,
                            contentColor = ext.warning
                        )
                    }
                    if (prof.hudCount > 0) {
                        PillBadge(
                            text = "HUD ${prof.hudCount}",
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
