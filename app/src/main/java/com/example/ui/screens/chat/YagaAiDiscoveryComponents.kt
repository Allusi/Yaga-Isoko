package com.example.ui.screens.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import com.example.ui.viewmodel.YagaAiCatalogStats
import com.example.ui.viewmodel.YagaAiMessage
import com.example.ui.viewmodel.YagaAiSearchScope
import com.example.ui.viewmodel.YagaAiShopResult
import com.example.util.CurrencyFormatter
import java.util.Locale

fun formatAiRichText(raw: String): AnnotatedString {
    val lines = raw.lines().map { line ->
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("- ") -> "• ${trimmed.drop(2)}"
            trimmed.startsWith("* ") -> "• ${trimmed.drop(2)}"
            trimmed.startsWith("### ") -> trimmed.drop(4)
            trimmed.startsWith("## ") -> trimmed.drop(3)
            else -> line
        }
    }
    val normalized = lines.joinToString("\n")
    return buildAnnotatedString {
        var idx = 0
        while (idx < normalized.length) {
            val start = normalized.indexOf("**", idx)
            if (start < 0) {
                append(normalized.substring(idx))
                break
            }
            val end = normalized.indexOf("**", start + 2)
            if (end < 0) {
                append(normalized.substring(idx))
                break
            }
            if (start > idx) {
                append(normalized.substring(idx, start))
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(normalized.substring(start + 2, end))
            }
            idx = end + 2
        }
    }
}

@Composable
fun YagaAiScopeFilterStrip(
    selectedScope: YagaAiSearchScope,
    catalogStats: YagaAiCatalogStats,
    onSelectScope: (YagaAiSearchScope) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(YagaAiSearchScope.entries) { scope ->
            val selected = scope == selectedScope
            val count = when (scope) {
                YagaAiSearchScope.ALL -> catalogStats.productCount + catalogStats.shopCount + catalogStats.serviceCount
                YagaAiSearchScope.PRODUCTS -> catalogStats.productCount
                YagaAiSearchScope.SHOPS -> catalogStats.shopCount
                YagaAiSearchScope.SERVICES -> catalogStats.serviceCount
            }
            val icon = when (scope) {
                YagaAiSearchScope.ALL -> Icons.Default.AutoAwesome
                YagaAiSearchScope.PRODUCTS -> Icons.Default.ShoppingBag
                YagaAiSearchScope.SHOPS -> Icons.Default.Storefront
                YagaAiSearchScope.SERVICES -> Icons.Default.HomeRepairService
            }
            Surface(
                onClick = { onSelectScope(scope) },
                shape = RoundedCornerShape(20.dp),
                color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                ),
                shadowElevation = if (selected) 2.dp else 0.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("yaga_ai_scope_${scope.name.lowercase(Locale.US)}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else EmeraldDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = scope.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    if (count > 0) {
                        Surface(
                            shape = CircleShape,
                            color = if (selected) Color.White.copy(alpha = 0.22f) else EmeraldContainer
                        ) {
                            Text(
                                text = count.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else EmeraldDark,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YagaAiCatalogSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedScope: YagaAiSearchScope,
    isRefreshingCatalog: Boolean,
    isGenerating: Boolean,
    onInstantSearch: () -> Unit,
    onAskAiSearch: () -> Unit,
    onQuickChipClick: (String, YagaAiSearchScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val quickChips = remember(selectedScope) {
        when (selectedScope) {
            YagaAiSearchScope.PRODUCTS -> listOf(
                "Phones & Electronics" to YagaAiSearchScope.PRODUCTS,
                "Under 100k BIF" to YagaAiSearchScope.PRODUCTS,
                "Fashion & Shoes" to YagaAiSearchScope.PRODUCTS
            )
            YagaAiSearchScope.SHOPS -> listOf(
                "Verified shops" to YagaAiSearchScope.SHOPS,
                "Bujumbura stores" to YagaAiSearchScope.SHOPS,
                "Electronics shops" to YagaAiSearchScope.SHOPS
            )
            YagaAiSearchScope.SERVICES -> listOf(
                "Delivery & Transport" to YagaAiSearchScope.SERVICES,
                "Repair & Install" to YagaAiSearchScope.SERVICES,
                "All local services" to YagaAiSearchScope.SERVICES
            )
            YagaAiSearchScope.ALL -> listOf(
                "Verified shops" to YagaAiSearchScope.SHOPS,
                "Top products" to YagaAiSearchScope.PRODUCTS,
                "Local services" to YagaAiSearchScope.SERVICES,
                "Under 100k BIF" to YagaAiSearchScope.PRODUCTS
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.18f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = when (selectedScope) {
                                YagaAiSearchScope.PRODUCTS -> "Search products or budget (e.g. under 100k)..."
                                YagaAiSearchScope.SHOPS -> "Search verified shops, city, category..."
                                YagaAiSearchScope.SERVICES -> "Search repair, delivery, salon, services..."
                                YagaAiSearchScope.ALL -> "Search products, shops, services..."
                            },
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Catalog search",
                            tint = EmeraldPrimary
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onInstantSearch() }),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("yaga_ai_catalog_search_input")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onInstantSearch,
                    enabled = !isRefreshingCatalog,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldDark
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("yaga_ai_instant_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Instant Results",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onAskAiSearch,
                    enabled = !isGenerating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("yaga_ai_ask_ai_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ask AI",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(quickChips) { (chipLabel, chipScope) ->
                    AssistChip(
                        onClick = { onQuickChipClick(chipLabel, chipScope) },
                        label = {
                            Text(
                                text = chipLabel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
                        modifier = Modifier.heightIn(min = 36.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun YagaAiFeaturedCatalogPreview(
    featuredProducts: List<ProductEntity>,
    featuredShops: List<YagaAiShopResult>,
    featuredServices: List<ProductEntity>,
    preferredCurrency: String,
    onBrowseAll: (YagaAiSearchScope) -> Unit,
    onOpenProduct: (ProductEntity) -> Unit,
    onAddToCart: (ProductEntity) -> Unit,
    onBrowseShop: (YagaAiShopResult) -> Unit,
    onChatWithShop: (YagaAiShopResult) -> Unit,
    onChatWithSeller: (ProductEntity) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (featuredShops.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Verified Isoko Shops",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = { onBrowseAll(YagaAiSearchScope.SHOPS) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("See all", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(featuredShops.take(4), key = { it.sellerId }) { shop ->
                    YagaAiShopCard(
                        shop = shop,
                        onBrowseShop = { onBrowseShop(shop) },
                        onChatWithShop = { onChatWithShop(shop) }
                    )
                }
            }
        }

        if (featuredProducts.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trending Products",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = { onBrowseAll(YagaAiSearchScope.PRODUCTS) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Browse all", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(featuredProducts.take(4), key = { it.productId }) { product ->
                    YagaAiProductCard(
                        product = product,
                        preferredCurrency = preferredCurrency,
                        onOpenProduct = { onOpenProduct(product) },
                        onAddToCart = { onAddToCart(product) },
                        onChatWithSeller = { onChatWithSeller(product) }
                    )
                }
            }
        }

        if (featuredServices.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Local Services",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = { onBrowseAll(YagaAiSearchScope.SERVICES) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("See all", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(featuredServices.take(3), key = { it.productId }) { service ->
                    YagaAiServiceCard(
                        service = service,
                        preferredCurrency = preferredCurrency,
                        onOpenService = { onOpenProduct(service) },
                        onContactProvider = { onChatWithSeller(service) }
                    )
                }
            }
        }
    }
}

@Composable
fun YagaAiMatchedResultsSection(
    message: YagaAiMessage,
    preferredCurrency: String,
    onOpenProduct: (ProductEntity) -> Unit,
    onAddToCart: (ProductEntity) -> Unit,
    onChatWithSeller: (ProductEntity) -> Unit,
    onBrowseShop: (YagaAiShopResult) -> Unit,
    onChatWithShop: (YagaAiShopResult) -> Unit,
    onFollowUpPrompt: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (message.matchedProducts.isNotEmpty()) {
            YagaAiSectionHeader(
                icon = Icons.Default.ShoppingBag,
                title = "Products (${message.matchedProducts.size})",
                accentColor = EmeraldPrimary
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(message.matchedProducts, key = { "prod_${it.productId}" }) { product ->
                    YagaAiProductCard(
                        product = product,
                        preferredCurrency = preferredCurrency,
                        onOpenProduct = { onOpenProduct(product) },
                        onAddToCart = { onAddToCart(product) },
                        onChatWithSeller = { onChatWithSeller(product) }
                    )
                }
            }
        }

        if (message.matchedShops.isNotEmpty()) {
            YagaAiSectionHeader(
                icon = Icons.Default.Storefront,
                title = "Shops (${message.matchedShops.size})",
                accentColor = BrandEmeraldRich
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(message.matchedShops, key = { "shop_${it.sellerId}" }) { shop ->
                    YagaAiShopCard(
                        shop = shop,
                        onBrowseShop = { onBrowseShop(shop) },
                        onChatWithShop = { onChatWithShop(shop) }
                    )
                }
            }
        }

        if (message.matchedServices.isNotEmpty()) {
            YagaAiSectionHeader(
                icon = Icons.Default.HomeRepairService,
                title = "Services (${message.matchedServices.size})",
                accentColor = GoldAccent
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(message.matchedServices, key = { "svc_${it.productId}" }) { service ->
                    YagaAiServiceCard(
                        service = service,
                        preferredCurrency = preferredCurrency,
                        onOpenService = { onOpenProduct(service) },
                        onContactProvider = { onChatWithSeller(service) }
                    )
                }
            }
        }

        if (message.followUpPrompts.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(message.followUpPrompts) { prompt ->
                    AssistChip(
                        onClick = { onFollowUpPrompt(prompt) },
                        label = {
                            Text(
                                text = prompt,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.heightIn(min = 38.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun YagaAiSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun YagaAiProductCard(
    product: ProductEntity,
    preferredCurrency: String,
    onOpenProduct: () -> Unit,
    onAddToCart: () -> Unit,
    onChatWithSeller: () -> Unit
) {
    val inStock = product.isAvailable && product.stockCount > 0
    val formattedPrice = remember(product.price, product.currency, preferredCurrency) {
        CurrencyFormatter.formatPrice(
            amount = product.price,
            targetCurrency = preferredCurrency,
            sourceCurrency = product.currency
        )
    }

    Surface(
        onClick = onOpenProduct,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
        modifier = Modifier
            .width(232.dp)
            .testTag("yaga_ai_product_card_${product.productId}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldContainer.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                val heroUrl = product.imageUrls.firstOrNull().orEmpty()
                if (heroUrl.isNotBlank()) {
                    AsyncImage(
                        model = heroUrl,
                        contentDescription = product.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.ShoppingBag,
                        contentDescription = product.title,
                        tint = EmeraldDark,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (inStock) EmeraldPrimary else MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = if (inStock) "In stock (${product.stockCount})" else "Sold out",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (product.isVerifiedSeller) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Seller",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = product.title,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = formattedPrice,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = EmeraldPrimary
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "${product.sellerName.ifBlank { "Isoko Seller" }} • ${product.location.ifBlank { "Burundi" }}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenProduct,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("View", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                IconButton(
                    onClick = onAddToCart,
                    enabled = inStock,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (inStock) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.AddShoppingCart,
                        contentDescription = "Add ${product.title} to cart",
                        tint = if (inStock) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onChatWithSeller,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldPrimary)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "Message seller for ${product.title}",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun YagaAiShopCard(
    shop: YagaAiShopResult,
    onBrowseShop: () -> Unit,
    onChatWithShop: () -> Unit
) {
    Surface(
        onClick = onBrowseShop,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.24f)),
        modifier = Modifier
            .width(248.dp)
            .testTag("yaga_ai_shop_card_${shop.sellerId}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(EmeraldPrimary, BrandForestDeep)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (shop.logoUrl.isNotBlank()) {
                        AsyncImage(
                            model = shop.logoUrl,
                            contentDescription = shop.storeName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = shop.storeName.take(1).uppercase(Locale.US).ifBlank { "S" },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = shop.storeName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (shop.verified) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Shop",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = shop.category,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = shop.address,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f", shop.rating),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "•",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${shop.listingCount} item${if (shop.listingCount == 1) "" else "s"}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldDark
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBrowseShop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Browse Shop", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                Button(
                    onClick = onChatWithShop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Chat", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun YagaAiServiceCard(
    service: ProductEntity,
    preferredCurrency: String,
    onOpenService: () -> Unit,
    onContactProvider: () -> Unit
) {
    val formattedRate = remember(service.price, service.currency, preferredCurrency) {
        CurrencyFormatter.formatPrice(
            amount = service.price,
            targetCurrency = preferredCurrency,
            sourceCurrency = service.currency
        )
    }

    Surface(
        onClick = onOpenService,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
        modifier = Modifier
            .width(244.dp)
            .testTag("yaga_ai_service_card_${service.productId}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = GoldAccent.copy(alpha = 0.16f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.HomeRepairService,
                            contentDescription = "Service",
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = GoldAccent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = service.category.ifBlank { "Service" },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = service.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = service.description.ifBlank { "Trusted local service on Yaga Isoko." },
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedRate,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    color = EmeraldPrimary
                )
                Text(
                    text = service.location.ifBlank { "Bujumbura" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenService,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Details", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = onContactProvider,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Book / Chat", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YagaAiShopStorefrontSheet(
    shop: YagaAiShopResult,
    preferredCurrency: String,
    onDismiss: () -> Unit,
    onChatWithShop: (YagaAiShopResult) -> Unit,
    onOpenProduct: (ProductEntity) -> Unit,
    onAddToCart: (ProductEntity) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(colors = listOf(EmeraldPrimary, BrandForestDeep))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (shop.logoUrl.isNotBlank()) {
                        AsyncImage(
                            model = shop.logoUrl,
                            contentDescription = shop.storeName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = shop.storeName.take(1).uppercase(Locale.US).ifBlank { "S" },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = shop.storeName,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (shop.verified) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Shop",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "${shop.category} • ${String.format(Locale.US, "%.1f", shop.rating)}★ (${shop.totalReviews} reviews)",
                        fontSize = 12.5.sp,
                        color = EmeraldDark,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (shop.bio.isNotBlank()) {
                Text(
                    text = shop.bio,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                        Text(text = shop.address, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                        Text(text = shop.hours, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (shop.phone.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                            Text(text = shop.phone, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { onChatWithShop(shop) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Chat with ${shop.storeName}", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Shop Catalog (${shop.products.size})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (shop.products.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                ) {
                    Text(
                        text = "This shop hasn't published public items yet. Message the seller directly for custom requests.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(shop.products, key = { it.productId }) { item ->
                        val itemPrice = CurrencyFormatter.formatPrice(item.price, preferredCurrency, item.currency)
                        val available = item.isAvailable && item.stockCount > 0
                        Surface(
                            onClick = { onOpenProduct(item) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.16f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(EmeraldContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumb = item.imageUrls.firstOrNull().orEmpty()
                                    if (thumb.isNotBlank()) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.ShoppingBag, contentDescription = null, tint = EmeraldDark)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = itemPrice,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = EmeraldPrimary
                                    )
                                    Text(
                                        text = "${item.category} • ${if (available) "${item.stockCount} in stock" else "Out of stock"}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onAddToCart(item) },
                                    enabled = available,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (available) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddShoppingCart,
                                        contentDescription = "Add to cart",
                                        tint = if (available) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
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
}

@Composable
fun YagaAiInboxSpotlightCard(
    onOpenYagaAi: () -> Unit,
    onSelectScope: (YagaAiSearchScope) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onOpenYagaAi,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("yaga_ai_inbox_spotlight_card")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            EmeraldContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(EmeraldPrimary, EmeraldDark, GoldAccent)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Yaga AI",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Yaga AI Inbox",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = EmeraldPrimary
                        ) {
                            Text(
                                text = "Smart Search",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = "Search live products, verified shops & local services",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Default.ArrowForwardIos,
                    contentDescription = "Open Yaga AI",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(YagaAiSearchScope.PRODUCTS, "Products", Icons.Default.ShoppingBag),
                    Triple(YagaAiSearchScope.SHOPS, "Shops", Icons.Default.Storefront),
                    Triple(YagaAiSearchScope.SERVICES, "Services", Icons.Default.HomeRepairService)
                ).forEach { (scope, label, icon) ->
                    Surface(
                        onClick = { onSelectScope(scope) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("yaga_ai_inbox_chip_${scope.name.lowercase(Locale.US)}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

