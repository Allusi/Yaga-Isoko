package com.example.ui.screens.marketplace

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.TextSecondaryLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    var stockStr by remember { mutableStateOf("10") }
    var attemptSubmitted by remember { mutableStateOf(false) }

    var isPublishing by remember { mutableStateOf(false) }
    var isSuccess by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val priceVal = priceStr.toDoubleOrNull()
    val stockVal = stockStr.toIntOrNull()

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

    val stockError = remember(stockStr, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (stockStr.trim().isBlank()) "Stock is required"
        else if (stockVal == null || stockVal < 1) "Must be at least 1"
        else null
    }

    val descriptionError = remember(description, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (description.trim().isBlank()) "Description is required"
        else if (description.trim().length < 5) "Description must be at least 5 characters"
        else null
    }

    val locationError = remember(location, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (location.trim().isBlank()) "Location is required"
        else null
    }

    val hasErrors = titleError != null || priceError != null || stockError != null || descriptionError != null || locationError != null
    
    val selectedImageUris = remember { mutableStateListOf<String>() }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        for (uri in uris) {
            selectedImageUris.add(uri.toString())
        }
    }

    val categories = listOf("Electronics", "Fashion & Crafts", "Food & Grocery", "Home & Living", "Services", "Vehicles")
    val conditions = listOf("Brand New", "Like New", "Good", "Fair")

    // Default sample image placeholder if none picked
    val defaultSampleImages = listOf(
        "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=500",
        "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=500",
        "https://images.unsplash.com/photo-1542291026-7eec264c27ff?w=500"
    )

    AlertDialog(
        onDismissRequest = { if (!isPublishing && !isSuccess) onDismiss() },
        confirmButton = {
            if (!isPublishing && !isSuccess) {
                Button(
                    onClick = {
                        attemptSubmitted = true
                        if (!hasErrors && priceVal != null && stockVal != null) {
                            isPublishing = true
                            coroutineScope.launch {
                                val finalImages = if (selectedImageUris.isEmpty()) listOf(defaultSampleImages.random()) else selectedImageUris.toList()
                                onCreateProduct(
                                    title.trim(),
                                    description.trim(),
                                    priceVal,
                                    category,
                                    location.trim(),
                                    finalImages,
                                    condition,
                                    stockVal
                                )
                                kotlinx.coroutines.delay(900)
                                isPublishing = false
                                isSuccess = true
                                kotlinx.coroutines.delay(1000)
                                onDismiss()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                    modifier = Modifier.testTag("publish_listing_confirm_button")
                ) {
                    Text("Publish Listing", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (!isPublishing && !isSuccess) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
        title = { Text("List New Product / Service", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            if (isPublishing || isSuccess) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (isPublishing) {
                            CircularProgressIndicator(color = GoldAccent)
                            Text("Publishing listing to Isoko...", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        } else if (isSuccess) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(56.dp))
                            Text("Listing published successfully! ✨", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldPrimary)
                            Text("Now live in Isoko marketplace.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                if (attemptSubmitted && hasErrors) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Please fix the highlighted errors before publishing.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Text("Product Images (Multiple allowed)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Add Image Button card
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .size(72.dp)
                            .clickable { imagePickerLauncher.launch("image/*") }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Add", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                    }

                    // Display picked images
                    val displayList = if (selectedImageUris.isEmpty()) listOf(defaultSampleImages.first()) else selectedImageUris
                    displayList.forEachIndexed { index, imgUri ->
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color.Gray.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        ) {
                            AsyncImage(
                                model = imgUri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            if (selectedImageUris.isNotEmpty()) {
                                IconButton(
                                    onClick = { selectedImageUris.removeAt(index) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(20.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(bottomStart = 8.dp))
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Product Title*") },
                    leadingIcon = { Icon(Icons.Default.Title, contentDescription = null) },
                    isError = titleError != null,
                    supportingText = titleError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_product_title_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text("Price (BIF)*") },
                        leadingIcon = { Icon(Icons.Default.AttachMoney, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = priceError != null,
                        supportingText = priceError?.let { err ->
                            { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_product_price_input")
                    )

                    OutlinedTextField(
                        value = stockStr,
                        onValueChange = { stockStr = it },
                        label = { Text("Stock*") },
                        leadingIcon = { Icon(Icons.Default.Inventory, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = stockError != null,
                        supportingText = stockError?.let { err ->
                            { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Category Selector
                Text("Category:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondaryLight)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = EmeraldPrimary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Condition Selector
                Text("Item Condition:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondaryLight)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    conditions.forEach { cond ->
                        FilterChip(
                            selected = condition == cond,
                            onClick = { condition = cond },
                            label = { Text(cond, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldAccent.copy(alpha = 0.2f),
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Product Description*") },
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                    isError = descriptionError != null,
                    supportingText = descriptionError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .testTag("new_product_desc_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Pickup Location / District*") },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                    isError = locationError != null,
                    supportingText = locationError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
)
}

