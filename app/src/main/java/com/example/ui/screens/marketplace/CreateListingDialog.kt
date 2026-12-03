package com.example.ui.screens.marketplace

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateListingDialog(
    onCreateProduct: (
        title: String,
        description: String,
        price: Double,
        category: String,
        location: String,
        imageUrls: List<String>,
        condition: String,
        stockCount: Int
    ) -> Unit,
    onDismiss: () -> Unit,
    defaultRegion: String = "Bujumbura"
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceStr by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Electronics") }
    var location by remember(defaultRegion) {
        mutableStateOf(
            if (defaultRegion.equals("Bujumbura", ignoreCase = true) || defaultRegion.isBlank()) {
                "Bujumbura Mairie"
            } else {
                defaultRegion
            }
        )
    }
    var condition by remember { mutableStateOf("Brand New") }
    var stockCount by remember { mutableIntStateOf(5) }
    var allowNegotiation by remember { mutableStateOf(true) }
    val selectedDeliveryMethods = remember {
        mutableStateListOf("In-Person Pickup", "Express Delivery (Bujumbura)")
    }

    var attemptSubmitted by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val priceVal = priceStr.toDoubleOrNull()

    val titleError = remember(title, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (title.trim().isBlank()) "Product title is required"
        else if (title.trim().length < 3) "Title must be at least 3 characters"
        else null
    }

    val priceError = remember(priceStr, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (priceStr.trim().isBlank()) "Price is required"
        else if (priceVal == null || priceVal <= 0.0) "Enter a valid price (> 0)"
        else null
    }

    val descriptionError = remember(description, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (description.trim().isBlank()) "Description is required"
        else if (description.trim().length < 10) "Provide at least 10 characters so buyers understand the item"
        else null
    }

    val locationError = remember(location, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (location.trim().isBlank()) "Location / district is required"
        else null
    }

    val hasErrors = titleError != null || priceError != null || descriptionError != null || locationError != null

    val selectedImageUris = remember { mutableStateListOf<String>() }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        for (uri in uris) {
            val s = uri.toString()
            if (!selectedImageUris.contains(s)) {
                selectedImageUris.add(s)
            }
        }
    }

    val categories = listOf(
        "Electronics",
        "Fashion & Crafts",
        "Food & Grocery",
        "Home & Living",
        "Services",
        "Vehicles"
    )

    val conditions = listOf(
        "Brand New" to "Sealed, original packaging",
        "Like New" to "Flawless, barely used",
        "Good" to "Minor wear, 100% working",
        "Fair" to "Visible signs of use, functional"
    )

    val quickDistricts = listOf("Bujumbura Mairie", "Rohero", "Buyenzi", "Gitega", "Ngozi", "Rumonge")
    val deliveryOptions = listOf("In-Person Pickup", "Express Delivery (Bujumbura)", "Province Shipping")

    // Default sample image placeholder presets
    val defaultSampleImages = mapOf(
        "Electronics" to "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=600",
        "Fashion & Crafts" to "https://images.unsplash.com/photo-1525507119028-ed4c629a60a3?w=600",
        "Food & Grocery" to "https://images.unsplash.com/photo-1514432324607-a09d9b4aefdd?w=600",
        "Home & Living" to "https://images.unsplash.com/photo-1583847268964-b28dc8f51f92?w=600",
        "Services" to "https://images.unsplash.com/photo-1581578731548-c64695cc6952?w=600",
        "Vehicles" to "https://images.unsplash.com/photo-1503376780353-7e6692767b70?w=600"
    )

    fun autoDraftDescription() {
        val t = title.trim().ifBlank { "Quality item" }
        val c = category
        val cond = condition
        val loc = location.trim().ifBlank { "Bujumbura" }
        val neg = if (allowNegotiation) "Price is negotiable for serious buyers." else "Fixed price."
        val del = if (selectedDeliveryMethods.isNotEmpty()) "Available for: ${selectedDeliveryMethods.joinToString(", ")}." else "Available for pickup or delivery."

        description = "Authentic $t in $cond condition. Categorized under $c and located in $loc. " +
            "Thoroughly checked, genuine stock, and ready for immediate handover. " +
            "$del $neg Feel free to chat directly through Isoko or call for fast arrangement!"
    }

    Dialog(
        onDismissRequest = { if (!isPublishing && !isSuccess) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("create_listing_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(BrandForestDeep, EmeraldDark, GoldAccent.copy(alpha = 0.85f))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = GoldAccent,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AddBusiness,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "List New Product",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Publish to Isoko marketplace with photos & delivery",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isPublishing && !isSuccess,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.25f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (isPublishing || isSuccess) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(color = EmeraldPrimary, strokeWidth = 3.dp, modifier = Modifier.size(48.dp))
                                Text(
                                    text = "Publishing listing to Isoko...",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Uploading photos & syncing with Burundi buyers nationwide.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(60.dp))
                                Text(
                                    text = "Listing Published Successfully! ✨",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = EmeraldDark
                                )
                                Text(
                                    text = "'$title' is now live for buyers in Isoko Marketplace.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                        if (attemptSubmitted && hasErrors) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Text(
                                        text = "Please fix the highlighted fields to publish your listing.",
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Product Photos Section
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                    Text("Product Photos (${selectedImageUris.size})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                }
                                if (selectedImageUris.isNotEmpty()) {
                                    TextButton(onClick = { selectedImageUris.clear() }) {
                                        Text("Clear All", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Add button
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = EmeraldContainer.copy(alpha = 0.5f),
                                    border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { imagePickerLauncher.launch("image/*") }
                                        .testTag("add_listing_photo_button")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text("+ Add", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                    }
                                }

                                val displayImages = if (selectedImageUris.isEmpty()) {
                                    listOf(defaultSampleImages[category] ?: defaultSampleImages.values.first())
                                } else {
                                    selectedImageUris
                                }

                                displayImages.forEachIndexed { index, imgUrl ->
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                    ) {
                                        AsyncImage(
                                            model = imgUrl,
                                            contentDescription = "Listing photo $index",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )

                                        if (index == 0) {
                                            Surface(
                                                color = EmeraldDark.copy(alpha = 0.85f),
                                                shape = RoundedCornerShape(bottomEnd = 8.dp),
                                                modifier = Modifier.align(Alignment.TopStart)
                                            ) {
                                                Text(
                                                    text = "COVER",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        if (selectedImageUris.isNotEmpty()) {
                                            IconButton(
                                                onClick = { selectedImageUris.removeAt(index) },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(22.dp)
                                                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(bottomStart = 8.dp))
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(12.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Product Title
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Product / Listing Title *") },
                            placeholder = { Text("e.g., iPhone 13 Pro 128GB Sierra Blue") },
                            leadingIcon = { Icon(Icons.Default.Title, contentDescription = null, tint = EmeraldPrimary) },
                            isError = titleError != null,
                            supportingText = titleError?.let { err ->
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
                                .testTag("new_product_title_input")
                        )

                        // Category Chips
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Category *", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categories.forEach { cat ->
                                    val isSelected = category == cat
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { category = cat },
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

                        // Price (BIF) & Quick Increments
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = priceStr,
                                onValueChange = { priceStr = it },
                                label = { Text("Price in Burundi Francs (BIF) *") },
                                placeholder = { Text("e.g., 45000") },
                                leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null, tint = EmeraldPrimary) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = priceError != null,
                                supportingText = {
                                    if (priceError != null) {
                                        Text(priceError, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                                    } else if (priceVal != null && priceVal > 0) {
                                        Text(
                                            text = "Preview: ${CurrencyFormatter.formatPrice(priceVal, "BIF", "BIF")}",
                                            color = EmeraldDark,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_product_price_input")
                            )

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(5000, 10000, 25000, 50000, 100000).forEach { inc ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = GoldAccent.copy(alpha = 0.18f),
                                        modifier = Modifier.clickable {
                                            val current = priceStr.toDoubleOrNull() ?: 0.0
                                            priceStr = (current + inc).toInt().toString()
                                        }
                                    ) {
                                        Text(
                                            text = "+${inc / 1000}k BIF",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF92400E),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Stock Stepper
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Available Stock Qty", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text("Units currently ready for sale", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (stockCount > 1) stockCount-- },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease stock")
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = "$stockCount",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { stockCount++ },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase stock")
                                }
                            }
                        }

                        // Condition Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Item Condition *", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                conditions.forEach { (condName, condDesc) ->
                                    val isSelected = condition == condName
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) EmeraldContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { condition = condName }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = { condition = condName },
                                                colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                                            )
                                            Column {
                                                Text(condName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text(condDesc, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Description + Auto Draft
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Detailed Description *", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldContainer,
                                    modifier = Modifier.clickable { autoDraftDescription() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(13.dp))
                                        Text("Auto-Draft", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                placeholder = { Text("Include specifications, accessories, warranty, and condition notes...") },
                                minLines = 4,
                                maxLines = 6,
                                isError = descriptionError != null,
                                supportingText = descriptionError?.let { err ->
                                    { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_product_desc_input")
                            )
                        }

                        // Location
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = location,
                                onValueChange = { location = it },
                                label = { Text("Pickup Location / District *") },
                                placeholder = { Text("e.g., Rohero, Bujumbura") },
                                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldPrimary) },
                                isError = locationError != null,
                                supportingText = locationError?.let { err ->
                                    { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickDistricts.forEach { dist ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.clickable { location = dist }
                                    ) {
                                        Text(
                                            text = dist,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Delivery & Negotiation Options
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Fulfillment & Negotiation", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                deliveryOptions.forEach { del ->
                                    val isSelected = selectedDeliveryMethods.contains(del)
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            if (isSelected) {
                                                if (selectedDeliveryMethods.size > 1) selectedDeliveryMethods.remove(del)
                                            } else {
                                                selectedDeliveryMethods.add(del)
                                            }
                                        },
                                        label = { Text(del, fontSize = 11.5.sp) },
                                        leadingIcon = if (isSelected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp)) }
                                        } else null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldContainer,
                                            selectedLabelColor = EmeraldDark
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Allow Price Offers / Negotiation", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("Buyers can propose counter-offers via chat", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = allowNegotiation,
                                    onCheckedChange = { allowNegotiation = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = EmeraldPrimary,
                                        checkedTrackColor = EmeraldContainer
                                    )
                                )
                            }
                        }
                    }

                    // Bottom Publish Bar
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
                                Text("Cancel", fontSize = 14.sp)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = {
                                    attemptSubmitted = true
                                    if (!hasErrors && priceVal != null && priceVal > 0) {
                                        isPublishing = true
                                        coroutineScope.launch {
                                            val finalImages = if (selectedImageUris.isEmpty()) {
                                                listOf(defaultSampleImages[category] ?: defaultSampleImages.values.first())
                                            } else {
                                                selectedImageUris.toList()
                                            }
                                            onCreateProduct(
                                                title.trim(),
                                                description.trim(),
                                                priceVal,
                                                category,
                                                location.trim(),
                                                finalImages,
                                                condition,
                                                stockCount
                                            )
                                            delay(800)
                                            isPublishing = false
                                            isSuccess = true
                                            delay(900)
                                            onDismiss()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldAccent,
                                    contentColor = Color.Black
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("publish_listing_confirm_button")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Publish to Isoko",
                                    fontWeight = FontWeight.ExtraBold,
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
