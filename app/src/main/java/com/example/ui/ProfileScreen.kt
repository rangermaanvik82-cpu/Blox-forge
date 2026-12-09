package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.signOutUser
import com.example.engine3d.VoxelEngineMode
import com.example.engine3d.VoxelSceneController
import com.example.engine3d.VoxelWorldGLView
import com.example.model.AvatarAccessory
import com.example.model.SkyTheme
import com.example.model.UserProfile
import com.example.model.VoxelWorldMap

@Composable
fun ProfileScreen(
    profile: UserProfile,
    onSaveAvatar: (displayName: String, headColor: Long, torsoColor: Long, legColor: Long, accessory: AvatarAccessory) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var headColor by remember(profile.headColor) { mutableLongStateOf(profile.headColor) }
    var torsoColor by remember(profile.torsoColor) { mutableLongStateOf(profile.torsoColor) }
    var legColor by remember(profile.legColor) { mutableLongStateOf(profile.legColor) }
    var accessory by remember(profile.accessory) { mutableStateOf(AvatarAccessory.fromId(profile.accessory)) }

    val previewController = remember {
        VoxelSceneController(
            mode = VoxelEngineMode.AVATAR_PREVIEW,
            initialWorld = VoxelWorldMap(),
            skyTheme = SkyTheme.CYBER
        )
    }

    LaunchedEffect(displayName, headColor, torsoColor, legColor, accessory) {
        previewController.localProfile = profile.copy(
            displayName = displayName,
            headColor = headColor,
            torsoColor = torsoColor,
            legColor = legColor,
            accessory = accessory.id
        )
    }

    val colorPalette = listOf(
        0xFFFFD166L,
        0xFF3B82F6L,
        0xFF22D3EEL,
        0xFF10B981L,
        0xFFEC4899L,
        0xFFA855F7L,
        0xFFF97316L,
        0xFFF8FAFCL,
        0xFF1E293BL
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("3D Avatar & Profile", style = MaterialTheme.typography.headlineMedium)
        }

        // Live Rotating 3D Avatar Preview
        item {
            Card(
                modifier = Modifier.fillMaxWidth().height(230.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    VoxelWorldGLView(
                        controller = previewController,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = accessory.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Player Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatChip("Worlds", "${profile.worldsCreated}", Modifier.weight(1f))
                StatChip("Matches", "${profile.matchesPlayed}", Modifier.weight(1f))
                StatChip("Gems", "${profile.gems}", Modifier.weight(1f))
            }
        }

        // Customizer Controls
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 30) displayName = it },
                        label = { Text("Player Handle") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
                    )

                    ColorPickerRow("Head & Arms", colorPalette, headColor) { headColor = it }
                    ColorPickerRow("Torso Armor", colorPalette, torsoColor) { torsoColor = it }
                    ColorPickerRow("Legs", colorPalette, legColor) { legColor = it }

                    Text("3D Accessory", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AvatarAccessory.entries) { acc ->
                            FilterChip(
                                selected = acc == accessory,
                                onClick = { accessory = acc },
                                label = { Text(acc.label) },
                                modifier = Modifier.testTag("accessory_${acc.id}")
                            )
                        }
                    }

                    Button(
                        onClick = { onSaveAvatar(displayName, headColor, torsoColor, legColor, accessory) },
                        enabled = displayName.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_avatar_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save 3D Avatar")
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { signOutUser(credentialManager, scope) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ColorPickerRow(
    label: String,
    palette: List<Long>,
    selectedColor: Long,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(palette) { colorVal ->
                val isSelected = colorVal == selectedColor
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(colorVal.toInt()))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(colorVal) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = if (colorVal == 0xFFFFD166L || colorVal == 0xFFF8FAFCL) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
