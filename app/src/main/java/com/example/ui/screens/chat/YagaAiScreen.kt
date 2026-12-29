package com.example.ui.screens.chat

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import com.example.ui.viewmodel.YagaAiCatalogStats
import com.example.ui.viewmodel.YagaAiMessage
import com.example.ui.viewmodel.YagaAiSearchScope
import com.example.ui.viewmodel.YagaAiShopResult
import com.example.ui.viewmodel.YagaAiUiState
import com.example.ui.viewmodel.YagaAiViewModel

private data class AiStarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val scope: YagaAiSearchScope = YagaAiSearchScope.ALL,
    val runInstant: Boolean = false
)

private val YAGA_AI_STARTER_PROMPTS = listOf(
    AiStarterPrompt(
        title = "Search Products",
        subtitle = "Phones, fashion, electronics & prices",
        prompt = "Show top available products on Isoko",
        icon = Icons.Default.ShoppingBag,
        scope = YagaAiSearchScope.PRODUCTS,
        runInstant = true
    ),
    AiStarterPrompt(
        title = "Explore Shops",
        subtitle = "Verified storefronts & seller catalogs",
        prompt = "Show verified shops and stores on Isoko",
        icon = Icons.Default.Storefront,
        scope = YagaAiSearchScope.SHOPS,
        runInstant = true
    ),
    AiStarterPrompt(
        title = "Find Services",
        subtitle = "Repairs, delivery, salon & pros",
        prompt = "Find available local services on Isoko",
        icon = Icons.Default.HomeRepairService,
        scope = YagaAiSearchScope.SERVICES,
        runInstant = true
    ),
    AiStarterPrompt(
        title = "Translate message",
        subtitle = "Kirundi • French • English",
        prompt = "Translate this message cleanly into Kirundi and French: \"Hello! Is this item still available today?\"",
        icon = Icons.Default.Translate
    ),
    AiStarterPrompt(
        title = "Write Isoko listing",
        subtitle = "Boost marketplace sales",
        prompt = "Help me write a clear, trustworthy Isoko marketplace listing with a title, short description, and suggested BIF pricing tips.",
        icon = Icons.Default.EditNote
    ),
    AiStarterPrompt(
        title = "Negotiate a price",
        subtitle = "Polite buyer offer",
        prompt = "Draft a polite message to negotiate a discount on a marketplace product in Bujumbura.",
        icon = Icons.Default.Handshake
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YagaAiScreen(
    onBack: () -> Unit,
    preferredCurrency: String = "BIF",
    initialScope: YagaAiSearchScope = YagaAiSearchScope.ALL,
    initialQuery: String? = null,
    onConsumeInitialQuery: () -> Unit = {},
    onOpenProduct: (ProductEntity) -> Unit = {},
    onAddToCart: (ProductEntity) -> Unit = {},
    onChatWithSeller: (ProductEntity) -> Unit = {},
    onChatWithShop: (YagaAiShopResult) -> Unit = {},
    onBrowseMarketplaceCategory: (String) -> Unit = {},
    aiViewModel: YagaAiViewModel = viewModel()
) {
    BackHandler { onBack() }

    val messages by aiViewModel.messages.collectAsStateWithLifecycle()
    val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val searchScope by aiViewModel.searchScope.collectAsStateWithLifecycle()
    val catalogProducts by aiViewModel.catalogProducts.collectAsStateWithLifecycle()
    val catalogShops by aiViewModel.catalogShops.collectAsStateWithLifecycle()
    val catalogServices by aiViewModel.catalogServices.collectAsStateWithLifecycle()
    val catalogStats by aiViewModel.catalogStats.collectAsStateWithLifecycle()
    val isRefreshingCatalog by aiViewModel.isRefreshingCatalog.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var catalogSearchText by remember { mutableStateOf("") }
    var showCatalogSearchBar by remember { mutableStateOf(true) }
    var attachedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedShopSheet by remember { mutableStateOf<YagaAiShopResult?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachedImageUri = uri
        }
    }

    LaunchedEffect(initialScope, initialQuery) {
        aiViewModel.setSearchScope(initialScope)
        if (!initialQuery.isNullOrBlank()) {
            catalogSearchText = initialQuery
            aiViewModel.runInstantCatalogSearch(initialQuery, initialScope)
            onConsumeInitialQuery()
        } else if (initialScope != YagaAiSearchScope.ALL && messages.isEmpty()) {
            aiViewModel.runInstantCatalogSearch("", initialScope)
        }
    }

    val isGenerating = uiState is YagaAiUiState.Loading || uiState is YagaAiUiState.Streaming

    LaunchedEffect(messages.size, uiState) {
        val targetIndex = when {
            uiState is YagaAiUiState.Streaming || uiState is YagaAiUiState.Loading -> messages.size
            messages.isNotEmpty() -> messages.lastIndex
            else -> -1
        }
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            EmeraldContainer.copy(alpha = 0.28f),
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background
        )
    )

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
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
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Yaga AI",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = "Isoko Inbox",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = when (uiState) {
                                    is YagaAiUiState.Loading -> "Searching catalog & thinking..."
                                    is YagaAiUiState.Streaming -> "Replying..."
                                    else -> "${catalogStats.productCount} items • ${catalogStats.shopCount} shops • ${catalogStats.serviceCount} services"
                                },
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("yaga_ai_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = EmeraldDark
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showCatalogSearchBar = !showCatalogSearchBar },
                        modifier = Modifier.testTag("yaga_ai_toggle_search_button")
                    ) {
                        Icon(
                            imageVector = if (showCatalogSearchBar) Icons.Default.SearchOff else Icons.Default.Search,
                            contentDescription = "Toggle catalog search bar",
                            tint = EmeraldPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            aiViewModel.refreshCatalog(syncRemote = true)
                            Toast.makeText(context, "Syncing live Isoko catalog...", Toast.LENGTH_SHORT).show()
                        },
                        enabled = !isRefreshingCatalog,
                        modifier = Modifier.testTag("yaga_ai_sync_catalog_button")
                    ) {
                        if (isRefreshingCatalog) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sync catalog",
                                tint = EmeraldPrimary
                            )
                        }
                    }
                    if (messages.isNotEmpty() || uiState is YagaAiUiState.Error) {
                        IconButton(
                            onClick = {
                                aiViewModel.clearConversation()
                                attachedImageUri = null
                                inputText = ""
                                catalogSearchText = ""
                            },
                            modifier = Modifier.testTag("yaga_ai_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "New AI conversation",
                                tint = EmeraldPrimary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    AnimatedVisibility(visible = attachedImageUri != null) {
                        attachedImageUri?.let { uri ->
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EmeraldContainer.copy(alpha = 0.5f))
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Attached photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    text = "Photo attached",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EmeraldDark
                                )
                                IconButton(
                                    onClick = { attachedImageUri = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove attached photo",
                                        tint = EmeraldDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isGenerating,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer.copy(alpha = 0.55f))
                                .testTag("yaga_ai_attach_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Attach photo",
                                tint = EmeraldDark
                            )
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    text = when (searchScope) {
                                        YagaAiSearchScope.PRODUCTS -> "Ask about products, prices, stock..."
                                        YagaAiSearchScope.SHOPS -> "Ask about verified shops or sellers..."
                                        YagaAiSearchScope.SERVICES -> "Ask about repairs, delivery, services..."
                                        YagaAiSearchScope.ALL -> "Ask Yaga AI or search Isoko..."
                                    },
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("yaga_ai_input")
                        )

                        val canSend = !isGenerating && (inputText.isNotBlank() || attachedImageUri != null)
                        if (isGenerating) {
                            IconButton(
                                onClick = { aiViewModel.cancelGeneration() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.errorContainer)
                                    .testTag("yaga_ai_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Stop generating",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val textToSend = inputText
                                    val uriToSend = attachedImageUri?.toString()
                                    inputText = ""
                                    attachedImageUri = null
                                    aiViewModel.sendMessage(textToSend, uriToSend)
                                },
                                enabled = canSend,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .testTag("yaga_ai_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send to Yaga AI",
                                    tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(innerPadding)
        ) {
            YagaAiScopeFilterStrip(
                selectedScope = searchScope,
                catalogStats = catalogStats,
                onSelectScope = { scope ->
                    aiViewModel.setSearchScope(scope)
                }
            )

            AnimatedVisibility(visible = showCatalogSearchBar) {
                YagaAiCatalogSearchBar(
                    query = catalogSearchText,
                    onQueryChange = { catalogSearchText = it },
                    selectedScope = searchScope,
                    isRefreshingCatalog = isRefreshingCatalog,
                    isGenerating = isGenerating,
                    onInstantSearch = {
                        aiViewModel.runInstantCatalogSearch(catalogSearchText, searchScope)
                    },
                    onAskAiSearch = {
                        val queryToAsk = catalogSearchText.ifBlank {
                            "Recommend the best ${searchScope.label.lowercase()} currently on Yaga Isoko"
                        }
                        aiViewModel.sendMessage(queryToAsk, scopeOverride = searchScope)
                    },
                    onQuickChipClick = { chipQuery, chipScope ->
                        catalogSearchText = chipQuery
                        aiViewModel.runInstantCatalogSearch(chipQuery, chipScope)
                    }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (messages.isEmpty() && !isGenerating && uiState !is YagaAiUiState.Error) {
                    YagaAiWelcomeContent(
                        catalogProducts = catalogProducts,
                        catalogShops = catalogShops,
                        catalogServices = catalogServices,
                        catalogStats = catalogStats,
                        preferredCurrency = preferredCurrency,
                        onPromptSelect = { starter ->
                            if (starter.runInstant) {
                                aiViewModel.runInstantCatalogSearch("", starter.scope)
                            } else {
                                aiViewModel.sendMessage(starter.prompt, scopeOverride = starter.scope)
                            }
                        },
                        onBrowseScope = { scope ->
                            aiViewModel.runInstantCatalogSearch("", scope)
                        },
                        onOpenProduct = onOpenProduct,
                        onAddToCart = { product ->
                            onAddToCart(product)
                            Toast.makeText(context, "Added ${product.title} to cart", Toast.LENGTH_SHORT).show()
                        },
                        onBrowseShop = { shop -> selectedShopSheet = shop },
                        onChatWithShop = onChatWithShop,
                        onChatWithSeller = onChatWithSeller,
                        onBrowseMarketplaceCategory = onBrowseMarketplaceCategory
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            YagaAiMessageBubble(
                                message = msg,
                                preferredCurrency = preferredCurrency,
                                onCopy = {
                                    clipboardManager.setText(AnnotatedString(msg.text))
                                    Toast.makeText(context, "Copied response", Toast.LENGTH_SHORT).show()
                                },
                                onOpenProduct = onOpenProduct,
                                onAddToCart = { product ->
                                    onAddToCart(product)
                                    Toast.makeText(context, "Added ${product.title} to cart", Toast.LENGTH_SHORT).show()
                                },
                                onChatWithSeller = onChatWithSeller,
                                onBrowseShop = { shop -> selectedShopSheet = shop },
                                onChatWithShop = onChatWithShop,
                                onFollowUpPrompt = { followUp ->
                                    aiViewModel.sendMessage(followUp, scopeOverride = msg.searchScope)
                                }
                            )
                        }

                        if (uiState is YagaAiUiState.Loading) {
                            item(key = "yaga_ai_loading") {
                                YagaAiStreamingBubble(text = "Searching catalog & thinking...", isLoadingOnly = true)
                            }
                        } else if (uiState is YagaAiUiState.Streaming) {
                            val partial = (uiState as YagaAiUiState.Streaming).partialText
                            item(key = "yaga_ai_streaming") {
                                YagaAiStreamingBubble(text = partial, isLoadingOnly = false)
                            }
                        }

                        if (uiState is YagaAiUiState.Error) {
                            val errorMsg = (uiState as YagaAiUiState.Error).message
                            item(key = "yaga_ai_error") {
                                YagaAiErrorBanner(
                                    message = errorMsg,
                                    onRetry = { aiViewModel.retryLastPrompt() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedShopSheet?.let { shop ->
        YagaAiShopStorefrontSheet(
            shop = shop,
            preferredCurrency = preferredCurrency,
            onDismiss = { selectedShopSheet = null },
            onChatWithShop = { targetShop ->
                selectedShopSheet = null
                onChatWithShop(targetShop)
            },
            onOpenProduct = { product ->
                selectedShopSheet = null
                onOpenProduct(product)
            },
            onAddToCart = { product ->
                onAddToCart(product)
                Toast.makeText(context, "Added ${product.title} to cart", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun YagaAiWelcomeContent(
    catalogProducts: List<ProductEntity>,
    catalogShops: List<YagaAiShopResult>,
    catalogServices: List<ProductEntity>,
    catalogStats: YagaAiCatalogStats,
    preferredCurrency: String,
    onPromptSelect: (AiStarterPrompt) -> Unit,
    onBrowseScope: (YagaAiSearchScope) -> Unit,
    onOpenProduct: (ProductEntity) -> Unit,
    onAddToCart: (ProductEntity) -> Unit,
    onBrowseShop: (YagaAiShopResult) -> Unit,
    onChatWithShop: (YagaAiShopResult) -> Unit,
    onChatWithSeller: (ProductEntity) -> Unit,
    onBrowseMarketplaceCategory: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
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
                            contentDescription = "Yaga AI Emblem",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Yaga AI Discovery & Assistant",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Search live products, verified shops, and local services, compare prices, or translate chats in Kirundi, French & English.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AssistChip(
                            onClick = { onBrowseScope(YagaAiSearchScope.PRODUCTS) },
                            label = { Text("${catalogStats.productCount} Products", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        AssistChip(
                            onClick = { onBrowseScope(YagaAiSearchScope.SHOPS) },
                            label = { Text("${catalogStats.shopCount} Shops", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        AssistChip(
                            onClick = { onBrowseScope(YagaAiSearchScope.SERVICES) },
                            label = { Text("${catalogStats.serviceCount} Services", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (catalogShops.isNotEmpty() || catalogProducts.isNotEmpty() || catalogServices.isNotEmpty()) {
            item {
                YagaAiFeaturedCatalogPreview(
                    featuredProducts = catalogProducts,
                    featuredShops = catalogShops,
                    featuredServices = catalogServices,
                    preferredCurrency = preferredCurrency,
                    onBrowseAll = onBrowseScope,
                    onOpenProduct = onOpenProduct,
                    onAddToCart = onAddToCart,
                    onBrowseShop = onBrowseShop,
                    onChatWithShop = onChatWithShop,
                    onChatWithSeller = onChatWithSeller
                )
            }
        } else {
            item {
                OutlinedButton(
                    onClick = { onBrowseMarketplaceCategory("All") },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Isoko Marketplace", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Text(
                    text = "Quick Actions",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        items(YAGA_AI_STARTER_PROMPTS) { item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .clickable { onPromptSelect(item) }
                    .testTag("yaga_ai_starter_${item.title.lowercase().replace(" ", "_")}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = EmeraldDark,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.subtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ArrowForwardIos,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun YagaAiMessageBubble(
    message: YagaAiMessage,
    preferredCurrency: String,
    onCopy: () -> Unit,
    onOpenProduct: (ProductEntity) -> Unit,
    onAddToCart: (ProductEntity) -> Unit,
    onChatWithSeller: (ProductEntity) -> Unit,
    onBrowseShop: (YagaAiShopResult) -> Unit,
    onChatWithShop: (YagaAiShopResult) -> Unit,
    onFollowUpPrompt: (String) -> Unit
) {
    val hasMatchedCards = message.matchedProducts.isNotEmpty() ||
        message.matchedShops.isNotEmpty() ||
        message.matchedServices.isNotEmpty()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        if (message.isUser) {
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
                color = EmeraldPrimary,
                shadowElevation = 2.dp,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (!message.imageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = message.imageUri,
                            contentDescription = "User attached photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Text(
                        text = message.text,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.18f)),
                modifier = Modifier
                    .fillMaxWidth(if (hasMatchedCards) 0.98f else 0.92f)
                    .widthIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (message.isInstantSearchResult) Icons.Default.Bolt else Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (message.isInstantSearchResult) "Yaga AI • Instant Search" else "Yaga AI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark
                            )
                            if (message.searchScope != YagaAiSearchScope.ALL) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = message.searchScope.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy response",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    SelectionContainer {
                        Text(
                            text = formatAiRichText(message.text),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            lineHeight = 20.5.sp
                        )
                    }

                    if (hasMatchedCards || message.followUpPrompts.isNotEmpty()) {
                        YagaAiMatchedResultsSection(
                            message = message,
                            preferredCurrency = preferredCurrency,
                            onOpenProduct = onOpenProduct,
                            onAddToCart = onAddToCart,
                            onChatWithSeller = onChatWithSeller,
                            onBrowseShop = onBrowseShop,
                            onChatWithShop = onChatWithShop,
                            onFollowUpPrompt = onFollowUpPrompt
                        )
                    }

                    if (!message.tokenUsage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.tokenUsage,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YagaAiStreamingBubble(
    text: String,
    isLoadingOnly: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = EmeraldPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isLoadingOnly) "Yaga AI is searching & thinking..." else "Yaga AI",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark
                    )
                }
                if (!isLoadingOnly && text.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatAiRichText(text),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 20.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun YagaAiErrorBanner(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("yaga_ai_error_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "AI Error",
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("yaga_ai_retry_button")
            ) {
                Text(
                    text = "Retry",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}
