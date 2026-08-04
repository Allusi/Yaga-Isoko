package com.example.ui.screens.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.*

import com.example.data.local.entity.UserEntity

@Composable
fun ProfileSetupScreen(
    user: UserEntity? = null,
    accountType: String,
    profileSetupError: String? = null,
    onResetError: () -> Unit = {},
    onProfileCompleted: (
        name: String,
        phone: String,
        location: String,
        bio: String,
        avatarUrl: String,
        imageBytes: ByteArray?,
        businessName: String,
        businessCategory: String,
        businessAddress: String,
        businessHours: String
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(user) { mutableStateOf(user?.name.takeIf { !it.isNullOrBlank() } ?: "") }
    var phone by remember(user) { mutableStateOf(user?.phone ?: "") }
    var location by remember(user) { mutableStateOf(user?.location ?: "") }
    var bio by remember(user) { mutableStateOf(user?.bio.takeIf { !it.isNullOrBlank() } ?: "Hey there! I am using Yaga Isoko Burundi.") }
    var avatarUrl by remember(user) { mutableStateOf(user?.avatarUrl ?: "") }

    val presetAvatars = listOf(
        "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=150",
        "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=150",
        "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=150",
        "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=150"
    )

    // Business fields
    var businessName by remember(user) { mutableStateOf(user?.businessName ?: "") }
    var businessCategory by remember(user) { mutableStateOf(user?.businessCategory ?: "") }
    var businessAddress by remember(user) { mutableStateOf(user?.businessAddress ?: "") }
    var businessHours by remember(user) { mutableStateOf(user?.businessHours ?: "") }

    val context = LocalContext.current
    var selectedImageUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var selectedImageBytes by remember { mutableStateOf<ByteArray?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            selectedImageUri = uri
            avatarUrl = uri.toString()
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                selectedImageBytes = inputStream?.readBytes()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GeometricBg)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                TextButton(onClick = onBack, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("← Back", color = LightGreenPrimary, fontWeight = FontWeight.Bold)
                }

                Text(
                    text = if (accountType == "BUSINESS") "Business Profile Setup" else "Personal Profile Setup",
                    color = TextPrimaryLight,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Fill in your contact and location details for Yaga chat & Isoko marketplace.",
                    color = TextSecondaryLight,
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Profile Picture (Device Storage / Gallery Picker)
                Text(
                    text = "Profile Picture (Select from Device Storage)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondaryLight
                )
                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .clickable { imagePickerLauncher.launch("image/*") }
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
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = LightGreenContainer,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = LightGreenPrimary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                            }
                        }

                        // Badge icon
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(LightGreenPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = "Choose Image",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = LightGreenPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("choose_photo_storage_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedImageUri != null) "Photo Selected from Storage (Change)" else "Choose Photo from Storage",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Or choose a preset avatar:",
                    fontSize = 12.sp,
                    color = TextSecondaryLight,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    presetAvatars.forEachIndexed { idx, url ->
                        val isSelected = (selectedImageUri == null && avatarUrl == url)
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) LightGreenPrimary else Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) LightGreenPrimary else Color.LightGray
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    selectedImageUri = null
                                    avatarUrl = url
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Avatar ${idx + 1}",
                                    tint = if (isSelected) LightGreenPrimary else TextSecondaryLight,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Full Name
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; onResetError() },
                    label = { Text("Your Full Name") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = LightGreenPrimary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = LightGreenPrimary,
                        unfocusedBorderColor = Color(0xFF94A3B8),
                        focusedLabelColor = LightGreenPrimary,
                        unfocusedLabelColor = Color(0xFF1E293B),
                        focusedPlaceholderColor = Color(0xFF64748B),
                        unfocusedPlaceholderColor = Color(0xFF64748B),
                        focusedLeadingIconColor = LightGreenPrimary,
                        unfocusedLeadingIconColor = Color(0xFF475569)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_name_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Phone Number Field (In Personal Profile Setup)
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; onResetError() },
                    label = { Text("Phone Number") },
                    placeholder = { Text("+257 79 123 456") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = LightGreenPrimary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = LightGreenPrimary,
                        unfocusedBorderColor = Color(0xFF94A3B8),
                        focusedLabelColor = LightGreenPrimary,
                        unfocusedLabelColor = Color(0xFF1E293B),
                        focusedPlaceholderColor = Color(0xFF64748B),
                        unfocusedPlaceholderColor = Color(0xFF64748B),
                        focusedLeadingIconColor = LightGreenPrimary,
                        unfocusedLeadingIconColor = Color(0xFF475569)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_phone_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Personal Location Field (In Personal Profile Setup)
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location / City") },
                    placeholder = { Text("Bujumbura, Burundi") },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = LightGreenPrimary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = LightGreenPrimary,
                        unfocusedBorderColor = Color(0xFF94A3B8),
                        focusedLabelColor = LightGreenPrimary,
                        unfocusedLabelColor = Color(0xFF1E293B),
                        focusedPlaceholderColor = Color(0xFF64748B),
                        unfocusedPlaceholderColor = Color(0xFF64748B),
                        focusedLeadingIconColor = LightGreenPrimary,
                        unfocusedLeadingIconColor = Color(0xFF475569)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_location_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Bio Input
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("About / Bio") },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = LightGreenPrimary) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = LightGreenPrimary,
                        unfocusedBorderColor = Color(0xFF94A3B8),
                        focusedLabelColor = LightGreenPrimary,
                        unfocusedLabelColor = Color(0xFF1E293B),
                        focusedPlaceholderColor = Color(0xFF64748B),
                        unfocusedPlaceholderColor = Color(0xFF64748B),
                        focusedLeadingIconColor = LightGreenPrimary,
                        unfocusedLeadingIconColor = Color(0xFF475569)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_bio_input")
                )

                if (accountType == "BUSINESS") {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "Business Profile Info",
                        color = LightGreenDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = businessName,
                        onValueChange = { businessName = it },
                        label = { Text("Business / Store Name") },
                        leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = LightGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = LightGreenPrimary,
                            unfocusedBorderColor = Color(0xFF94A3B8),
                            focusedLabelColor = LightGreenPrimary,
                            unfocusedLabelColor = Color(0xFF1E293B),
                            focusedPlaceholderColor = Color(0xFF64748B),
                            unfocusedPlaceholderColor = Color(0xFF64748B),
                            focusedLeadingIconColor = LightGreenPrimary,
                            unfocusedLeadingIconColor = Color(0xFF475569)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_business_name_input")
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = businessAddress,
                        onValueChange = { businessAddress = it },
                        label = { Text("Store Location / Address") },
                        leadingIcon = { Icon(Icons.Default.Place, contentDescription = null, tint = LightGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = LightGreenPrimary,
                            unfocusedBorderColor = Color(0xFF94A3B8),
                            focusedLabelColor = LightGreenPrimary,
                            unfocusedLabelColor = Color(0xFF1E293B),
                            focusedPlaceholderColor = Color(0xFF64748B),
                            unfocusedPlaceholderColor = Color(0xFF64748B),
                            focusedLeadingIconColor = LightGreenPrimary,
                            unfocusedLeadingIconColor = Color(0xFF475569)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_business_address_input")
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = businessHours,
                        onValueChange = { businessHours = it },
                        label = { Text("Business Working Hours") },
                        leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null, tint = LightGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = LightGreenPrimary,
                            unfocusedBorderColor = Color(0xFF94A3B8),
                            focusedLabelColor = LightGreenPrimary,
                            unfocusedLabelColor = Color(0xFF1E293B),
                            focusedPlaceholderColor = Color(0xFF64748B),
                            unfocusedPlaceholderColor = Color(0xFF64748B),
                            focusedLeadingIconColor = LightGreenPrimary,
                            unfocusedLeadingIconColor = Color(0xFF475569)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_business_hours_input")
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }

            if (profileSetupError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (profileSetupError == "CHECKING") LightGreenContainer else Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, if (profileSetupError == "CHECKING") LightGreenPrimary.copy(0.5f) else Color(0xFFF87171)),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (profileSetupError == "CHECKING") {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = LightGreenPrimary,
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
                            text = when (profileSetupError) {
                                "CHECKING" -> "Verifying phone & email uniqueness..."
                                "ERROR_PHONE_EXISTS" -> "This phone number is already registered by another user."
                                "ERROR_EMAIL_EXISTS" -> "This email address is already registered by another user."
                                else -> "An error occurred. Please try again."
                            },
                            color = if (profileSetupError == "CHECKING") LightGreenPrimary else Color(0xFF991B1B),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Save & Next Button
            Button(
                onClick = {
                    if (phone.isBlank()) {
                        onProfileCompleted(name, phone, location, bio, avatarUrl, selectedImageBytes, businessName, businessCategory, businessAddress, businessHours)
                    } else {
                        onProfileCompleted(name, phone, location, bio, avatarUrl, selectedImageBytes, businessName, businessCategory, businessAddress, businessHours)
                    }
                },
                enabled = profileSetupError != "CHECKING",
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LightGreenPrimary,
                    contentColor = Color.White,
                    disabledContainerColor = Color(0xFFCBD5E1),
                    disabledContentColor = Color(0xFF64748B)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_profile_setup_button")
            ) {
                if (profileSetupError == "CHECKING") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Save & Continue", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}
