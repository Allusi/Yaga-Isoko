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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import java.text.NumberFormat
import java.util.Locale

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
    var priceStr by remember { mutableStateOf(product.price.toLong().toString()) }
    var category by remember { mutableStateOf(product.category) }
    var location by remember { mutableStateOf(product.location) }
    var condition by remember { mutableStateOf(product.condition.ifBlank { "Brand New" }) }
    var stockCount by remember { mutableIntStateOf(product.stockCount) }
    var isAvailable by remember { mutableStateOf(product.isAvailable) }
    var attemptSubmitted by remember { mutableStateOf(false) }

    val selectedImages = remember { mutableStateListOf<String>().apply { addAll(product.imageUrls) } }

    val priceVal = priceStr.toDoubleOrNull()

    val formattedPrice = remember(priceStr) {
        val num = priceStr.toLongOrNull()
        if (num != null && num > 0) {
            val formatter = NumberFormat.getNumberInstance(Locale.US)
            "${formatter.format(num)} BIF"
        } else {
            "0 BIF"
        }
    }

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

    val stockError = remember(stockCount, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (stockCount < 0) "Stock cannot be negative"
        else null
    }

    val descriptionError = remember(description, attemptSubmitted) {
        if (!attemptSubmitted) null
        else if (description.trim().isBlank()) "Description is required"
        else null
    }

    val hasErrors = titleError != null || priceError != null || stockError != null || descriptionError != null

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        for (uri in uris) {
            val uriStr = uri.toString()
            if (!selectedImages.contains(uriStr)) {
                selectedImages.add(uriStr)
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
        "Brand New" to "Factory sealed in box",
        "Like New" to "Mint, flawless condition",
        "Good" to "Fully functional, slight wear",
        "Fair" to "Working, visible cosmetic wear"
    )

    val popularLocations = listOf(
        "Rohero", "Buyenzi", "Kiriri", "Kinindo", "Ngagara", "Gitega", "Mutanga", "Kigobe"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        "Please fix the highlighted fields to save changes.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Active / Sold Out Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isAvailable) EmeraldPrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            border = BorderStroke(
                1.dp,
                if (isAvailable) EmeraldPrimary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isAvailable) EmeraldPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isAvailable) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = if (isAvailable) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isAvailable) "Active Listing" else "Sold Out / Hidden",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isAvailable) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isAvailable) "Visible to buyers on Isoko feed" else "Hidden from public marketplace search",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = isAvailable,
                    onCheckedChange = { isAvailable = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = EmeraldPrimary,
                        checkedTrackColor = EmeraldContainer
                    )
                )
            }
        }

        // Photo Gallery Section
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Product Photos (${selectedImages.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Tap photo to make it cover; first is main cover", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(
                        onClick = { imagePickerLauncher.launch("image/*") },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Photos", fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    selectedImages.forEachIndexed { index, uriStr ->
                        val isCover = index == 0
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isCover) 2.dp else 1.dp,
                                    color = if (isCover) GoldAccent else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    if (!isCover) {
                                        // Swap to cover
                                        val item = selectedImages.removeAt(index)
                                        selectedImages.add(0, item)
                                    }
                                }
                        ) {
                            AsyncImage(
                                model = uriStr,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )

                            if (isCover) {
                                Surface(
                                    color = GoldAccent,
                                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = "★ COVER",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (selectedImages.size > 1) {
                                IconButton(
                                    onClick = { selectedImages.removeAt(index) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(24.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(bottomStart = 8.dp))
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Title Input
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Product Title *") },
            placeholder = { Text("e.g. iPhone 13 Pro 128GB Sierra Blue") },
            isError = titleError != null,
            supportingText = titleError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        // Category
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Category *", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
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
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }
        }

        // Price Section with Quick Increments & Live Preview
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Listing Price *", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoldAccent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = formattedPrice,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldAccent,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }
                        priceStr = digits
                    },
                    label = { Text("Price in BIF") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = priceError != null,
                    supportingText = priceError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = {
                        if (priceStr.isNotBlank()) {
                            IconButton(onClick = { priceStr = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val increments = listOf(5_000L, 10_000L, 25_000L, 50_000L)
                    increments.forEach { inc ->
                        OutlinedButton(
                            onClick = {
                                val current = priceStr.toLongOrNull() ?: 0L
                                priceStr = (current + inc).toString()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("+${inc / 1000}k", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Stock Quantity with Stepper
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Inventory & Stock Count *", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = when {
                                stockCount == 0 -> "Marked as Out of Stock"
                                stockCount in 1..4 -> "Low stock warning ($stockCount units)"
                                else -> "$stockCount units ready to dispatch"
                            },
                            fontSize = 11.sp,
                            color = when {
                                stockCount == 0 -> MaterialTheme.colorScheme.error
                                stockCount in 1..4 -> GoldAccent
                                else -> EmeraldPrimary
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { if (stockCount > 0) stockCount-- },
                            enabled = stockCount > 0,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp))
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.width(52.dp).height(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stockCount.toString(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        FilledTonalIconButton(
                            onClick = { stockCount++ },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Condition with Descriptive Subtitles
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Item Condition *", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                conditions.forEach { (cond, subtitle) ->
                    val isSelected = condition.equals(cond, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { condition = cond }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(cond, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface)
                                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // Location & Neighborhood
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Pickup / Delivery Location *", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Neighborhood or District") },
                placeholder = { Text("e.g. Rohero, Bujumbura") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                popularLocations.forEach { loc ->
                    SuggestionChip(
                        onClick = { location = "$loc, Bujumbura" },
                        label = { Text(loc, fontSize = 11.sp) },
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }
        }

        // Description
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description & Specifications *") },
            placeholder = { Text("Include condition, warranty, color, specs, and pickup details...") },
            isError = descriptionError != null,
            supportingText = descriptionError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            maxLines = 5,
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Save & Cancel Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    attemptSubmitted = true
                    if (!hasErrors && priceVal != null && stockCount >= 0) {
                        val finalImages = if (selectedImages.isEmpty()) product.imageUrls else selectedImages.toList()
                        onUpdateProduct(
                            product.productId,
                            title.trim(),
                            description.trim(),
                            priceVal,
                            category,
                            location.trim(),
                            finalImages,
                            condition,
                            stockCount,
                            isAvailable
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("update_listing_confirm_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Changes", fontWeight = FontWeight.Bold)
            }
        }
    }
}
