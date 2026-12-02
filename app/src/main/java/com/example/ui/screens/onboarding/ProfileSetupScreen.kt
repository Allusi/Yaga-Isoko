package com.example.ui.screens.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*

@Composable
fun ProfileSetupScreen(
    user: UserEntity? = null,
    profileSetupError: String? = null,
    onResetError: () -> Unit = {},
    onProfileCompleted: (
        name: String,
        phone: String,
        location: String,
        bio: String,
        avatarUrl: String,
        imageBytes: ByteArray?
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(user?.userId) { mutableStateOf(user?.name.takeIf { !it.isNullOrBlank() } ?: "") }
    var phone by remember(user?.userId) { mutableStateOf(user?.phone ?: "") }
    var location by remember(user?.userId) { mutableStateOf(user?.location ?: "") }
    var bio by remember(user?.userId) { mutableStateOf(user?.bio ?: "") }
    var avatarUrl by remember(user?.userId) { mutableStateOf(user?.avatarUrl ?: "") }

    val presetAvatars = remember {
        listOf(
            "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=150",
            "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=150",
            "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=150",
            "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=150"
        )
    }
    val burundiCities = remember {
        listOf(
            "Bujumbura, Burundi",
            "Gitega, Burundi",
            "Ngozi, Burundi",
            "Rumonge, Burundi",
            "Muyinga, Burundi"
        )
    }

    val context = LocalContext.current
    var selectedImageUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var selectedImageBytes by remember { mutableStateOf<ByteArray?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            selectedImageUri = uri
            avatarUrl = uri.toString()
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    selectedImageBytes = stream.readBytes()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OnboardingTopHeroHeader(
                    stepIndex = 2,
                    totalSteps = 3,
                    stepLabel = "Your Identity",
                    title = "Set Up Your Profile",
                    subtitle = "Add your photo, phone number, and city so friends and local buyers can trust and reach you.",
                    onBack = onBack
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .padding(horizontal = 20.dp)
                        .offset(y = (-16).dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Avatar Picker Card
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(EmeraldPrimary, GoldAccent)
                                        )
                                    )
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selectedImageUri != null || avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(selectedImageUri ?: avatarUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Profile Picture",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = EmeraldContainer,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            val initials = name.trim().take(1).uppercase()
                                            if (initials.isNotEmpty()) {
                                                Text(
                                                    text = initials,
                                                    fontSize = 36.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = EmeraldDark
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = EmeraldPrimary,
                                                    modifier = Modifier.size(46.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldPrimary,
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.PhotoCamera,
                                            contentDescription = "Choose Image",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("choose_photo_storage_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (selectedImageUri != null) "Photo Selected (Change)" else "Choose Photo from Gallery",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = "Or pick a quick starter portrait",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                presetAvatars.forEachIndexed { idx, url ->
                                    val isSelected = (selectedImageUri == null && avatarUrl == url)
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                selectedImageUri = null
                                                selectedImageBytes = null
                                                avatarUrl = url
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldContainer.copy(alpha = 0.6f),
                                            border = BorderStroke(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier.size(50.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = EmeraldPrimary.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(url)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = "Avatar ${idx + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape)
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Surface(
                                                shape = CircleShape,
                                                color = EmeraldPrimary,
                                                border = BorderStroke(1.5.dp, Color.White),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(18.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Details Form Card
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it; onResetError() },
                                label = { Text("Your Full Name *") },
                                placeholder = { Text("e.g. Jean Bosco Ndayishimiye") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = onboardingTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setup_name_input")
                            )

                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it; onResetError() },
                                label = { Text("Phone Number *") },
                                placeholder = { Text("+257 79 123 456") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = EmeraldPrimary) },
                                trailingIcon = {
                                    if (phone.isBlank()) {
                                        TextButton(
                                            onClick = {
                                                phone = "+257 "
                                                onResetError()
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("+257", fontWeight = FontWeight.Bold, color = EmeraldPrimary, fontSize = 12.sp)
                                        }
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(14.dp),
                                colors = onboardingTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setup_phone_input")
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = location,
                                    onValueChange = { location = it },
                                    label = { Text("Location / City") },
                                    placeholder = { Text("Bujumbura, Burundi") },
                                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldPrimary) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = onboardingTextFieldColors(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("setup_location_input")
                                )

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(burundiCities) { city ->
                                        val selected = location.equals(city, ignoreCase = true)
                                        FilterChip(
                                            selected = selected,
                                            onClick = { location = city },
                                            label = { Text(city.substringBefore(","), fontSize = 12.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = EmeraldContainer,
                                                selectedLabelColor = EmeraldDark
                                            )
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = bio,
                                onValueChange = { bio = it },
                                label = { Text("About / Bio (Optional)") },
                                placeholder = { Text("Tell friends and buyers what you offer...") },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = EmeraldPrimary) },
                                minLines = 2,
                                maxLines = 3,
                                shape = RoundedCornerShape(14.dp),
                                colors = onboardingTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setup_bio_input")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Sticky Error & Action Footer
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = profileSetupError != null) {
                        profileSetupError?.let { code ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (code == "CHECKING") EmeraldContainer else Color(0xFFFEF2F2),
                                border = BorderStroke(
                                    1.dp,
                                    if (code == "CHECKING") EmeraldPrimary.copy(alpha = 0.5f) else Color(0xFFF87171)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (code == "CHECKING") {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = EmeraldPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Error,
                                            contentDescription = null,
                                            tint = Color(0xFFB91C1C),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when (code) {
                                            "CHECKING" -> "Verifying phone & email uniqueness..."
                                            "ERROR_INVALID_NAME" -> "Please enter your full name (at least 2 characters)."
                                            "ERROR_INVALID_PHONE" -> "Please enter a valid phone number (at least 8 digits)."
                                            "ERROR_NO_SESSION" -> "Your sign-up session expired. Please go back and sign in."
                                            "ERROR_PHONE_EXISTS" -> "This phone number is already registered by another user."
                                            "ERROR_EMAIL_EXISTS" -> "This email address is already registered by another user."
                                            else -> "An error occurred. Please try again."
                                        },
                                        color = if (code == "CHECKING") EmeraldDark else Color(0xFF991B1B),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onProfileCompleted(name, phone, location, bio, avatarUrl, selectedImageBytes)
                        },
                        enabled = profileSetupError != "CHECKING",
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("save_profile_setup_button")
                    ) {
                        if (profileSetupError == "CHECKING") {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Save & Continue", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
