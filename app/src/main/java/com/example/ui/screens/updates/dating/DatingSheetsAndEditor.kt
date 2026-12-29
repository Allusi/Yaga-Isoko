package com.example.ui.screens.updates.dating

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.ui.theme.DateCoralAccent
import com.example.ui.theme.DateRoseContainer
import com.example.ui.theme.DateRosePrimary
import com.example.ui.theme.DateSuperBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DatingProfileEditorSheet(
    userId: String,
    defaultName: String,
    defaultCity: String,
    existingProfile: DatingProfile?,
    isSaving: Boolean,
    isUploadingPhoto: Boolean,
    onUploadPhoto: (Uri, (String) -> Unit) -> Unit,
    onSave: (DatingProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var displayName by remember { mutableStateOf(existingProfile?.displayName ?: defaultName.take(40)) }
    var ageText by remember { mutableStateOf((existingProfile?.age ?: 22).toString()) }
    var gender by remember { mutableStateOf(existingProfile?.gender ?: DatingGender.WOMAN) }
    var interestedIn by remember { mutableStateOf(existingProfile?.interestedIn?.toSet() ?: setOf(DatingGender.WOMAN, DatingGender.MAN)) }
    var lookingFor by remember { mutableStateOf(existingProfile?.lookingFor ?: DatingIntent.SERIOUS) }
    var city by remember { mutableStateOf(existingProfile?.city?.ifBlank { defaultCity } ?: defaultCity.ifBlank { "Bujumbura" }) }
    var neighborhood by remember { mutableStateOf(existingProfile?.neighborhood.orEmpty()) }
    var bio by remember { mutableStateOf(existingProfile?.bio.orEmpty()) }
    var selectedInterests by remember { mutableStateOf(existingProfile?.interests?.toSet() ?: emptySet()) }
    var photos by remember { mutableStateOf(existingProfile?.photoUrls ?: emptyList()) }
    var ageConfirmed by remember { mutableStateOf(existingProfile?.ageConfirmed18Plus ?: false) }
    var isActive by remember { mutableStateOf(existingProfile?.isActive ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && photos.size < 6) {
            onUploadPhoto(uri) { uploadedUrl ->
                photos = (photos + uploadedUrl).distinct().take(6)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (existingProfile == null) "Create Date Me Profile" else "Edit Date Me Profile",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Separate from your Isoko store • Phone hidden",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close editor")
                }
            }

            // Photos Section (Zero-permission Android Photo Picker)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Photos (${photos.size}/6)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (isUploadingPhoto) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DateRosePrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Uploading...", fontSize = 12.sp, color = DateRosePrimary)
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(photos) { url ->
                    Box(
                        modifier = Modifier
                            .size(92.dp, 120.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = "Dating photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        IconButton(
                            onClick = { photos = photos - url },
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f)) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove photo",
                                    tint = Color.White,
                                    modifier = Modifier.padding(4.dp).size(14.dp)
                                )
                            }
                        }
                    }
                }
                if (photos.size < 6) {
                    item {
                        Surface(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isUploadingPhoto,
                            shape = RoundedCornerShape(14.dp),
                            color = DateRoseContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.5.dp, DateRosePrimary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(92.dp, 120.dp)
                                .testTag("dating_add_photo_button")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = DateRosePrimary)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Add Photo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DateRosePrimary, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(40) },
                    label = { Text("First Name / Alias") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f).testTag("dating_name_input")
                )
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { ageText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Age (18+)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.8f).testTag("dating_age_input")
                )
            }

            Text("I am", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatingGender.entries.forEach { option ->
                    FilterChip(
                        selected = gender == option,
                        onClick = { gender = option },
                        label = { Text(option.label) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            Text("Interested in", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatingGender.entries.forEach { option ->
                    val selected = option in interestedIn
                    FilterChip(
                        selected = selected,
                        onClick = {
                            interestedIn = if (selected && interestedIn.size > 1) {
                                interestedIn - option
                            } else {
                                interestedIn + option
                            }
                        },
                        label = { Text(option.label) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            Text("Looking for", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatingIntent.entries.forEach { option ->
                    FilterChip(
                        selected = lookingFor == option,
                        onClick = { lookingFor = option },
                        label = { Text(option.shortLabel) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            Text("City", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DatingCatalog.cities) { c ->
                    FilterChip(
                        selected = city.equals(c, ignoreCase = true),
                        onClick = { city = c },
                        label = { Text(c) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            OutlinedTextField(
                value = neighborhood,
                onValueChange = { neighborhood = it.take(60) },
                label = { Text("Neighborhood (optional)") },
                placeholder = { Text("e.g., Rohero, Kiriri, Kinindo...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(400) },
                label = { Text("About me (${bio.length}/400)") },
                placeholder = { Text("Share what makes you smile or your ideal weekend...") },
                minLines = 3,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("dating_bio_input")
            )

            Text("Interests (${selectedInterests.size}/8)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatingCatalog.interests.forEach { tag ->
                    val selected = tag in selectedInterests
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedInterests = when {
                                selected -> selectedInterests - tag
                                selectedInterests.size < 8 -> selectedInterests + tag
                                else -> selectedInterests
                            }
                        },
                        label = { Text(tag, fontSize = 12.sp) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            // Privacy indicator
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmeraldContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Your phone number and email are hidden on Date Me until you choose to share them in chat.",
                        fontSize = 12.sp,
                        color = EmeraldDark
                    )
                }
            }

            // 18+ confirmation gate
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { ageConfirmed = !ageConfirmed }
                    .padding(vertical = 4.dp)
            ) {
                Checkbox(
                    checked = ageConfirmed,
                    onCheckedChange = { ageConfirmed = it },
                    modifier = Modifier.testTag("dating_18plus_checkbox")
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "I confirm that I am at least 18 years old and agree to respectful community guidelines.",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            validationError?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = {
                    val age = ageText.toIntOrNull() ?: 0
                    when {
                        displayName.trim().length < 2 -> validationError = "Please enter a name (at least 2 characters)."
                        age !in 18..99 -> validationError = "You must be between 18 and 99 years old to join Date Me."
                        !ageConfirmed -> validationError = "Please confirm that you are 18 or older."
                        else -> {
                            validationError = null
                            onSave(
                                DatingProfile(
                                    userId = userId,
                                    displayName = displayName.trim(),
                                    age = age,
                                    gender = gender,
                                    interestedIn = interestedIn.toList(),
                                    lookingFor = lookingFor,
                                    city = city,
                                    neighborhood = neighborhood.trim(),
                                    bio = bio.trim(),
                                    interests = selectedInterests.toList(),
                                    photoUrls = photos,
                                    isActive = isActive,
                                    isVerified = existingProfile?.isVerified ?: false,
                                    hidePhoneUntilShared = true,
                                    ageConfirmed18Plus = true,
                                    minAgePref = existingProfile?.minAgePref ?: 18,
                                    maxAgePref = existingProfile?.maxAgePref ?: 50
                                )
                            )
                        }
                    }
                },
                enabled = !isSaving && !isUploadingPhoto,
                colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("dating_save_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        text = if (existingProfile == null) "Join Date Me" else "Save Changes",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DatingProfileDetailSheet(
    profile: DatingProfile,
    onAction: ((SwipeAction) -> Unit)? = null,
    onReport: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 26.dp)
        ) {
            if (profile.photoUrls.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(profile.photoUrls) { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = profile.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(240.dp, 310.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${profile.displayName}, ${profile.age}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        if (profile.isVerified) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Verified, contentDescription = "Verified", tint = DateSuperBlue, modifier = Modifier.size(22.dp))
                        }
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = DateRoseContainer) {
                        Text(
                            text = profile.lookingFor.label,
                            color = DateRosePrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = DateCoralAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(profile.locationLabel, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (profile.bio.isNotBlank()) {
                    Text("About", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(profile.bio, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface)
                }

                if (profile.interests.isNotEmpty()) {
                    Text("Interests", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        profile.interests.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(tag, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (onAction != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        OutlinedButton(
                            onClick = { onAction(SwipeAction.PASS); onDismiss() },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = DateRosePrimary)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pass")
                        }
                        OutlinedButton(
                            onClick = { onAction(SwipeAction.SUPER_LIKE); onDismiss() },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = DateSuperBlue)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Super")
                        }
                        Button(
                            onClick = { onAction(SwipeAction.LIKE); onDismiss() },
                            colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Favorite, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Like")
                        }
                    }
                }

                TextButton(
                    onClick = { onDismiss(); onReport() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Report or Block ${profile.displayName}", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DatingFilterSheet(
    currentFilter: DatingFilter,
    onApply: (DatingFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var city by remember { mutableStateOf(currentFilter.city) }
    var ageRange by remember { mutableStateOf(currentFilter.minAge.toFloat()..currentFilter.maxAge.toFloat()) }
    var intent by remember { mutableStateOf(currentFilter.intent) }
    var interestedIn by remember { mutableStateOf(currentFilter.interestedIn) }
    var verifiedOnly by remember { mutableStateOf(currentFilter.verifiedOnly) }
    var activeOnly by remember { mutableStateOf(currentFilter.recentlyActiveOnly) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Discovery Filters", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                TextButton(onClick = { onReset(); onDismiss() }) { Text("Reset") }
            }

            Text("City", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = city == "All", onClick = { city = "All" }, label = { Text("All Burundi") })
                }
                items(DatingCatalog.cities) { c ->
                    FilterChip(selected = city == c, onClick = { city = c }, label = { Text(c) })
                }
            }

            Text(
                "Age Range: ${ageRange.start.roundToInt()} – ${ageRange.endInclusive.roundToInt()}",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            RangeSlider(
                value = ageRange,
                onValueChange = { ageRange = it },
                valueRange = 18f..60f
            )

            Text("Show Me", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DatingGender.entries.forEach { g ->
                    val sel = g in interestedIn
                    FilterChip(
                        selected = sel,
                        onClick = { interestedIn = if (sel) interestedIn - g else interestedIn + g },
                        label = { Text(g.label) }
                    )
                }
            }

            Text("Looking For", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = intent == null, onClick = { intent = null }, label = { Text("Any") })
                DatingIntent.entries.forEach { i ->
                    FilterChip(selected = intent == i, onClick = { intent = i }, label = { Text(i.shortLabel) })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Verified profiles only", fontSize = 14.sp)
                Switch(checked = verifiedOnly, onCheckedChange = { verifiedOnly = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Active in last 24h", fontSize = 14.sp)
                Switch(checked = activeOnly, onCheckedChange = { activeOnly = it })
            }

            Button(
                onClick = {
                    onApply(
                        DatingFilter(
                            city = city,
                            minAge = ageRange.start.roundToInt(),
                            maxAge = ageRange.endInclusive.roundToInt(),
                            intent = intent,
                            interestedIn = interestedIn,
                            verifiedOnly = verifiedOnly,
                            recentlyActiveOnly = activeOnly
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("dating_apply_filters_button")
            ) {
                Text("Apply Filters", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun MatchCelebrationDialog(
    match: DatingMatch,
    myPhotoUrl: String?,
    myName: String,
    onStartChat: (DatingMatch, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val other = match.profile
    val otherName = other?.displayName ?: "your match"
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF12181B),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF4C0519), Color(0xFF12181B))
                        )
                    )
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (match.isSuperMatch) "Super Match!" else "It's a Match!",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "You and $otherName liked each other",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))

                Row(horizontalArrangement = Arrangement.spacedBy((-18).dp), verticalAlignment = Alignment.CenterVertically) {
                    MatchAvatarCircle(myPhotoUrl, myName, EmeraldPrimary)
                    MatchAvatarCircle(other?.photoUrls?.firstOrNull(), otherName, DateRosePrimary)
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Break the ice:",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))

                DatingCatalog.icebreakers.take(2).forEach { prompt ->
                    Surface(
                        onClick = { onStartChat(match, prompt) },
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = prompt,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onStartChat(match, null) },
                    colors = ButtonDefaults.buttonColors(containerColor = DateRosePrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dating_match_say_hi_button")
                ) {
                    Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Say Hi in Yaga Chat", fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Keep Swiping", color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun MatchAvatarCircle(photoUrl: String?, name: String, borderColor: Color) {
    Box(
        modifier = Modifier
            .size(86.dp)
            .clip(CircleShape)
            .background(Color(0xFF1F2937))
            .padding(3.dp)
            .clip(CircleShape)
            .background(borderColor),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(name.take(1).uppercase(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ReportBlockUserDialog(
    targetName: String,
    onSubmit: (block: Boolean, reason: ReportReason, details: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by remember { mutableStateOf(ReportReason.HARASSMENT) }
    var alsoBlock by remember { mutableStateOf(true) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report or Block $targetName", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportReason.entries.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedReason = reason }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(selected = selectedReason == reason, onClick = { selectedReason = reason })
                        Text(reason.label, fontSize = 13.sp)
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(300) },
                    label = { Text("Optional details") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { alsoBlock = !alsoBlock }
                ) {
                    Checkbox(checked = alsoBlock, onCheckedChange = { alsoBlock = it })
                    Text("Also block and hide this person", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(alsoBlock, selectedReason, details); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(if (alsoBlock) "Report & Block" else "Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatingSafetyTipsSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Date Me Safety Tips", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
            }
            DatingCatalog.safetyTips.forEachIndexed { idx, tip ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Text(
                            text = "${idx + 1}.",
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary,
                            fontSize = 13.5.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tip, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Got It", fontWeight = FontWeight.Bold)
            }
        }
    }
}
