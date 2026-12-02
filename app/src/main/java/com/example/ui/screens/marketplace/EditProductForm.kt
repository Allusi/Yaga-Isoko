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
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@Composable
fun EditProductForm(
    product: ProductEntity,
    onUpdateProduct: (
        productId: String,
        title: String,
        description: String,
        price: Double,
        category: String,
        location: String,
        imageUrls: List<String>,
        condition: String,
        stockCount: Int,
        isAvailable: Boolean
    ) -> Unit,
    onCancel: () -> Unit
) {
    var title by remember { mutableStateOf(product.title) }
    var description by remember { mutableStateOf(product.description) }
    var priceStr by remember { mutableStateOf(product.price.toInt().toString()) }
    var category by remember { mutableStateOf(product.category) }
    var location by remember { mutableStateOf(product.location) }
    var condition by remember { mutableStateOf(product.condition) }
    var stockStr by remember { mutableStateOf(product.stockCount.toString()) }
    var isAvailable by remember { mutableStateOf(product.isAvailable) }
    var attemptSubmitted by remember { mutableStateOf(false) }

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
        else if (stockVal == null || stockVal < 0) "Must be 0 or more"
        else null
    }

    val descriptionError = remember(description, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (description.trim().isBlank()) "Description is required"
        else null
    }

    val hasErrors = titleError != null || priceError != null || stockError != null || descriptionError != null

    val selectedImageUris = remember { mutableStateListOf<String>().apply { addAll(product.imageUrls) } }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        for (uri in uris) {
            selectedImageUris.add(uri.toString())
        }
    }

    val categories = listOf("Electronics", "Fashion & Crafts", "Food & Grocery", "Home & Living", "Services", "Vehicles")
    val conditions = listOf("Brand New", "Like New", "Good", "Fair")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (attemptSubmitted && hasErrors) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text("Please fix the highlighted errors before saving.", color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 13.sp)
                }
            }
        }

        // Active / Sold Out toggle
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Listing Status", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(if (isAvailable) "Active (Visible in marketplace)" else "Sold Out / Inactive", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = isAvailable,
                    onCheckedChange = { isAvailable = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = EmeraldPrimary)
                )
            }
        }

        // Title Input
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Product Title *") },
            isError = titleError != null,
            supportingText = titleError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        // Category Selector
        Text("Category", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Price & Stock
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = priceStr,
                onValueChange = { priceStr = it },
                label = { Text("Price (BIF) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = priceError != null,
                supportingText = priceError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = stockStr,
                onValueChange = { stockStr = it },
                label = { Text("Stock Qty *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = stockError != null,
                supportingText = stockError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        // Condition Selector
        Text("Item Condition", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            conditions.forEach { cond ->
                FilterChip(
                    selected = condition == cond,
                    onClick = { condition = cond },
                    label = { Text(cond) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = GoldAccent,
                        selectedLabelColor = Color.Black
                    )
                )
            }
        }

        // Location
        OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text("Location / Neighborhood *") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        // Description
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description *") },
            isError = descriptionError != null,
            supportingText = descriptionError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
            maxLines = 4
        )

        // Images section
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Product Photos (${selectedImageUris.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            TextButton(onClick = { imagePickerLauncher.launch("image/*") }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Photos")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            selectedImageUris.forEachIndexed { index, uriStr ->
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                ) {
                    AsyncImage(
                        model = uriStr,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    IconButton(
                        onClick = { selectedImageUris.removeAt(index) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(bottomStart = 8.dp))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    attemptSubmitted = true
                    if (!hasErrors && priceVal != null && stockVal != null) {
                        val finalImages = if (selectedImageUris.isEmpty()) product.imageUrls else selectedImageUris.toList()
                        onUpdateProduct(
                            product.productId,
                            title.trim(),
                            description.trim(),
                            priceVal,
                            category,
                            location.trim(),
                            finalImages,
                            condition,
                            stockVal,
                            isAvailable
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                modifier = Modifier
                    .weight(1f)
                    .testTag("update_listing_confirm_button")
            ) {
                Text("Save Changes", fontWeight = FontWeight.Bold)
            }
        }
    }
}
