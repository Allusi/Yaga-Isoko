package com.example.ui.screens.marketplace

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.entity.SellerProfileEntity
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateSellerProfileDialog(
    existingSellerProfile: SellerProfileEntity? = null,
    onSaveSellerProfile: (
        businessName: String,
        businessCategory: String,
        businessAddress: String,
        businessHours: String,
        businessPhone: String,
        businessBio: String,
        storeLogoBytes: ByteArray?,
        onResult: (syncedToCloud: Boolean, errorMessage: String?) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isEditing = existingSellerProfile != null && existingSellerProfile.storeName.isNotBlank()

    var storeName by remember(existingSellerProfile) { mutableStateOf(existingSellerProfile?.storeName ?: "") }
    var selectedCategory by remember(existingSellerProfile) {
        mutableStateOf(existingSellerProfile?.storeCategory?.ifBlank { "Electronics" } ?: "Electronics")
    }
    var storeAddress by remember(existingSellerProfile) { mutableStateOf(existingSellerProfile?.storeAddress ?: "") }
    var storePhone by remember(existingSellerProfile) { mutableStateOf(existingSellerProfile?.storePhone ?: "") }
    var storeBio by remember(existingSellerProfile) { mutableStateOf(existingSellerProfile?.storeBio ?: "") }
    var storeHours by remember(existingSellerProfile) {
        mutableStateOf(existingSellerProfile?.storeHours?.ifBlank { "Mon - Sat: 8:00 AM - 6:00 PM" } ?: "Mon - Sat: 8:00 AM - 6:00 PM")
    }

    var selectedLogoUri by remember(existingSellerProfile) { mutableStateOf<String>(existingSellerProfile?.storeLogoUrl ?: "") }
    var selectedLogoBytes by remember { mutableStateOf<ByteArray?>(null) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedLogoUri = uri.toString()
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    selectedLogoBytes = stream.readBytes()
                }
            } catch (_: Exception) {
            }
        }
    }

    val acceptedPayments = remember {
        mutableStateListOf(
            "Cash on Delivery (COD)",
            "Lumicash",
            "Ecocash"
        )
    }

    var attemptSubmitted by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    var syncWarningMessage by remember { mutableStateOf<String?>(null) }

    val nameError = remember(storeName, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (storeName.trim().isBlank()) "Store name is required"
        else if (storeName.trim().length < 3) "Must be at least 3 characters"
        else null
    }

    val addressError = remember(storeAddress, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (storeAddress.trim().isBlank()) "Pickup location / address is required"
        else null
    }

    val phoneError = remember(storePhone, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (storePhone.trim().isBlank()) "Store contact phone number is required"
        else null
    }

    val hasErrors = nameError != null || addressError != null || phoneError != null

    val categories = listOf(
        "Electronics",
        "Fashion & Crafts",
        "Food & Grocery",
        "Home & Living",
        "Services",
        "Vehicles"
    )

    val paymentOptions = listOf(
        "Cash on Delivery (COD)",
        "Lumicash",
        "Ecocash",
        "BCB Bank"
    )

    Dialog(
        onDismissRequest = { if (!isSaving && !isSuccess) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.90f)
                .testTag("create_seller_profile_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Gradient Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(BrandForestDeep, EmeraldDark, GoldAccent.copy(alpha = 0.85f))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = GoldAccent,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Storefront,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (isEditing) "STORE IDENTITY SETTINGS" else "SEPARATE STORE PROFILE",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GoldAccent,
                                        letterSpacing = 0.6.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isEditing) "Edit Seller Hub Profile" else "Create Seller Hub Profile",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isSaving && !isSuccess,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.25f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isSaving || isSuccess || syncWarningMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            when {
                                isSaving -> {
                                    CircularProgressIndicator(
                                        color = EmeraldPrimary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = if (isEditing) "Updating your Seller Hub profile..." else "Saving your Seller Hub profile...",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Saving independently and syncing your shop to Supabase.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                syncWarningMessage != null -> {
                                    Icon(
                                        imageVector = Icons.Default.CloudOff,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(56.dp)
                                    )
                                    Text(
                                        text = "Saved Locally — Cloud Sync Pending",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = syncWarningMessage ?: "Could not reach Supabase right now.",
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = onDismiss,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Text("Continue", fontWeight = FontWeight.SemiBold)
                                        }
                                        Button(
                                            onClick = {
                                                syncWarningMessage = null
                                                isSaving = true
                                                onSaveSellerProfile(
                                                    storeName.trim(),
                                                    selectedCategory.trim(),
                                                    storeAddress.trim(),
                                                    storeHours.trim(),
                                                    storePhone.trim(),
                                                    storeBio.trim(),
                                                    selectedLogoBytes
                                                ) { synced, err ->
                                                    isSaving = false
                                                    if (synced) {
                                                        isSuccess = true
                                                        coroutineScope.launch {
                                                            delay(900)
                                                            onDismiss()
                                                        }
                                                    } else {
                                                        syncWarningMessage = err ?: "Cloud sync still failing. Your shop will auto-sync once connected."
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Retry Sync", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(60.dp)
                                    )
                                    Text(
                                        text = if (isEditing) "Seller Profile Saved to Cloud!" else "Seller Hub Profile Created!",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 17.sp,
                                        color = EmeraldDark
                                    )
                                    Text(
                                        text = "Your shop is backed up to Supabase and stays on your account across logins.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Standalone Identity Notice
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = EmeraldContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "Independent Store Profile",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = EmeraldDark
                                    )
                                }
                                Text(
                                    text = "Your Seller Hub profile is stored separately from your personal Yaga chat profile so buyers see your business brand, phone, and shop details.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Store Logo Picker
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .clickable {
                                    logoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .padding(12.dp)
                                .testTag("seller_store_logo_picker")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldContainer)
                                    .border(2.dp, EmeraldPrimary.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selectedLogoUri.isNotBlank()) {
                                    AsyncImage(
                                        model = selectedLogoUri,
                                        contentDescription = "Store Logo",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.AddAPhoto,
                                        contentDescription = "Add Store Logo",
                                        tint = EmeraldDark,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedLogoUri.isNotBlank()) "Store Logo Selected" else "Add Store Logo (Optional)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Tap to upload a separate shop avatar/logo for Isoko",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = EmeraldPrimary)
                        }

                        // Store Name
                        OutlinedTextField(
                            value = storeName,
                            onValueChange = { storeName = it },
                            label = { Text("Store / Business Name *") },
                            placeholder = { Text("e.g., Bujumbura Gadgets & Craft") },
                            leadingIcon = { Icon(Icons.Default.Store, contentDescription = null, tint = EmeraldPrimary) },
                            isError = nameError != null,
                            supportingText = nameError?.let { err ->
                                { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_store_name_input")
                        )

                        // Category Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Primary Business Category",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categories.forEach { cat ->
                                    val isSelected = selectedCategory == cat
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(cat, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldPrimary,
                                            selectedLabelColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }
                        }

                        // Customer Service Phone
                        OutlinedTextField(
                            value = storePhone,
                            onValueChange = { storePhone = it },
                            label = { Text("Business / Store Phone *") },
                            placeholder = { Text("+257 69 00 00 00") },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = EmeraldPrimary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            isError = phoneError != null,
                            supportingText = phoneError?.let { err ->
                                { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_store_phone_input")
                        )

                        // Pickup Address / Location
                        OutlinedTextField(
                            value = storeAddress,
                            onValueChange = { storeAddress = it },
                            label = { Text("Shop / Pickup Address *") },
                            placeholder = { Text("e.g., Rohero I, Avenue de la Victoire, Bujumbura") },
                            leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldPrimary) },
                            isError = addressError != null,
                            supportingText = addressError?.let { err ->
                                { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_store_address_input")
                        )

                        // Store Bio / Welcome Message
                        OutlinedTextField(
                            value = storeBio,
                            onValueChange = { storeBio = it },
                            label = { Text("Store Bio / Description") },
                            placeholder = { Text("Describe what your store sells, dispatch hours, and warranty.") },
                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = EmeraldPrimary) },
                            minLines = 3,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_store_bio_input")
                        )

                        // Business Operating Hours
                        OutlinedTextField(
                            value = storeHours,
                            onValueChange = { storeHours = it },
                            label = { Text("Operating Hours") },
                            placeholder = { Text("Mon - Sat: 8:00 AM - 6:00 PM") },
                            leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null, tint = EmeraldPrimary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Payment Methods Accepted
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Accepted Payment Methods",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                paymentOptions.forEach { opt ->
                                    val isSelected = acceptedPayments.contains(opt)
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            if (isSelected) {
                                                if (acceptedPayments.size > 1) acceptedPayments.remove(opt)
                                            } else {
                                                acceptedPayments.add(opt)
                                            }
                                        },
                                        label = { Text(opt, fontSize = 11.5.sp) },
                                        leadingIcon = if (isSelected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                        } else null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GoldAccent.copy(alpha = 0.22f),
                                            selectedLabelColor = Color(0xFF92400E)
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Action Bar
                    Surface(
                        tonalElevation = 4.dp,
                        shadowElevation = 8.dp,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Not Now", fontSize = 14.sp)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = {
                                    attemptSubmitted = true
                                    if (!hasErrors) {
                                        syncWarningMessage = null
                                        isSaving = true
                                        onSaveSellerProfile(
                                            storeName.trim(),
                                            selectedCategory.trim(),
                                            storeAddress.trim(),
                                            storeHours.trim(),
                                            storePhone.trim(),
                                            storeBio.trim(),
                                            selectedLogoBytes
                                        ) { synced, err ->
                                            isSaving = false
                                            if (synced) {
                                                isSuccess = true
                                                coroutineScope.launch {
                                                    delay(900)
                                                    onDismiss()
                                                }
                                            } else {
                                                syncWarningMessage = err ?: "Could not reach Supabase right now. Your shop will auto-sync when online."
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("submit_seller_profile_button")
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isEditing) "Save Store Profile" else "Activate Seller Profile",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
