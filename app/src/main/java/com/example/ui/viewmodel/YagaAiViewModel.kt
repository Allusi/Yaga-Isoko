package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatTurn
import com.example.data.GeminiRestService
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SellerProfileEntity
import com.example.data.repository.YagaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

private const val TAG = "YagaAiViewModel"

enum class YagaAiSearchScope(val label: String) {
    ALL("All"),
    PRODUCTS("Products"),
    SHOPS("Shops"),
    SERVICES("Services")
}

data class YagaAiShopResult(
    val sellerId: String,
    val ownerUserId: String,
    val storeName: String,
    val category: String,
    val address: String,
    val hours: String,
    val phone: String,
    val bio: String,
    val logoUrl: String,
    val verified: Boolean,
    val rating: Float,
    val totalReviews: Int,
    val totalSales: Int,
    val listingCount: Int,
    val products: List<ProductEntity>
)

data class YagaAiCatalogStats(
    val productCount: Int = 0,
    val shopCount: Int = 0,
    val serviceCount: Int = 0
)

data class YagaAiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val imageUri: String? = null,
    val tokenUsage: String? = null,
    val matchedProducts: List<ProductEntity> = emptyList(),
    val matchedShops: List<YagaAiShopResult> = emptyList(),
    val matchedServices: List<ProductEntity> = emptyList(),
    val searchScope: YagaAiSearchScope = YagaAiSearchScope.ALL,
    val searchQueryUsed: String? = null,
    val followUpPrompts: List<String> = emptyList(),
    val isInstantSearchResult: Boolean = false
)

sealed interface YagaAiUiState {
    data object Idle : YagaAiUiState
    data object Loading : YagaAiUiState
    data class Streaming(val partialText: String) : YagaAiUiState
    data class Success(val text: String) : YagaAiUiState
    data class Error(val message: String) : YagaAiUiState
}

private data class CatalogMatchBundle(
    val products: List<ProductEntity> = emptyList(),
    val shops: List<YagaAiShopResult> = emptyList(),
    val services: List<ProductEntity> = emptyList(),
    val maxPriceBudget: Double? = null
) {
    fun hasAnyMatches(): Boolean = products.isNotEmpty() || shops.isNotEmpty() || services.isNotEmpty()
}

class YagaAiViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val BASE_SYSTEM_PROMPT =
            "You are Yaga AI, the smart built-in assistant and shopping guide for Yaga Isoko Burundi. " +
                "You help users search real Isoko products, verified shops, and local services, " +
                "write and reply to messages, translate naturally between Kirundi, French, English, and Swahili, " +
                "craft compelling Isoko marketplace listings, suggest fair BIF prices and negotiation tips, " +
                "and analyze product photos. " +
                "When catalog search results are provided in context, recommend ONLY those real listings and shops accurately " +
                "(mentioning names, BIF prices, locations, and stock) without inventing fake stores or fake items. " +
                "Keep responses helpful, structured, and concise."

        private val DISCOVERY_KEYWORDS = setOf(
            "product", "products", "item", "items", "buy", "sell", "shop", "shops", "store", "stores",
            "seller", "sellers", "service", "services", "price", "prices", "cost", "cheap", "cheapest",
            "affordable", "under", "below", "budget", "find", "search", "looking", "recommend",
            "available", "stock", "bujumbura", "gitega", "ngozi", "burundi", "isoko", "electronics",
            "phone", "laptop", "fashion", "clothes", "shoes", "food", "grocery", "home", "furniture",
            "vehicle", "car", "moto", "repair", "delivery", "cleaning", "salon", "plumber", "electrician",
            "mechanic", "catering", "design", "photography", "tailor", "install", "boutique", "duka",
            "ibicuruzwa", "serivisi", "amafaranga", "produit", "produits", "boutique", "magasin"
        )

        private val STOP_WORDS = setOf(
            "find", "search", "show", "me", "for", "a", "an", "the", "in", "at", "on", "of", "to",
            "with", "and", "or", "is", "are", "any", "some", "best", "top", "good", "near", "around",
            "looking", "need", "want", "please", "can", "you", "i", "am", "what", "which", "where",
            "product", "products", "item", "items", "shop", "shops", "store", "stores", "seller",
            "sellers", "service", "services", "available", "isoko", "yaga", "all", "list", "give",
            "cheapest", "cheap", "affordable", "under", "below", "less", "than", "max", "budget", "bif"
        )

        private val SERVICE_TERMS = listOf(
            "service", "repair", "delivery", "cleaning", "install", "installation", "plumb",
            "electric", "mechanic", "tutor", "design", "transport", "salon", "catering",
            "photography", "tailor", "maintenance", "moving", "printing", "consultation"
        )
    }

    private val repository = YagaRepository(AppDatabase.getDatabase(application))
    private val aiService = GeminiRestService()
    private val conversationHistory = mutableListOf<AiChatTurn>()

    private var activeGenerationJob: Job? = null
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedImageUri: String? = null

    private val _messages = MutableStateFlow<List<YagaAiMessage>>(emptyList())
    val messages: StateFlow<List<YagaAiMessage>> = _messages.asStateFlow()

    private val _uiState = MutableStateFlow<YagaAiUiState>(YagaAiUiState.Idle)
    val uiState: StateFlow<YagaAiUiState> = _uiState.asStateFlow()

    private val _searchScope = MutableStateFlow(YagaAiSearchScope.ALL)
    val searchScope: StateFlow<YagaAiSearchScope> = _searchScope.asStateFlow()

    private val _catalogProducts = MutableStateFlow<List<ProductEntity>>(emptyList())
    val catalogProducts: StateFlow<List<ProductEntity>> = _catalogProducts.asStateFlow()

    private val _catalogShops = MutableStateFlow<List<YagaAiShopResult>>(emptyList())
    val catalogShops: StateFlow<List<YagaAiShopResult>> = _catalogShops.asStateFlow()

    private val _catalogServices = MutableStateFlow<List<ProductEntity>>(emptyList())
    val catalogServices: StateFlow<List<ProductEntity>> = _catalogServices.asStateFlow()

    private val _catalogStats = MutableStateFlow(YagaAiCatalogStats())
    val catalogStats: StateFlow<YagaAiCatalogStats> = _catalogStats.asStateFlow()

    private val _isRefreshingCatalog = MutableStateFlow(false)
    val isRefreshingCatalog: StateFlow<Boolean> = _isRefreshingCatalog.asStateFlow()

    init {
        viewModelScope.launch {
            refreshCatalog(syncRemote = true)
        }
    }

    fun setSearchScope(scope: YagaAiSearchScope) {
        _searchScope.value = scope
    }

    fun refreshCatalog(syncRemote: Boolean = true) {
        viewModelScope.launch {
            refreshCatalogSuspend(syncRemote = syncRemote)
        }
    }

    private suspend fun refreshCatalogSuspend(syncRemote: Boolean) = withContext(Dispatchers.IO) {
        _isRefreshingCatalog.value = true
        try {
            val localProducts = repository.getDirectAllProducts()
            var remoteSellers: List<SellerProfileEntity> = emptyList()

            if (syncRemote) {
                coroutineScope {
                    val productsJob = async {
                        try {
                            repository.fetchProductsAndSync()
                        } catch (e: Exception) {
                            Log.w(TAG, "Product sync during Yaga AI refresh failed: ${e.message}")
                        }
                    }
                    val sellersJob = async {
                        try {
                            repository.fetchAllSellerProfilesFromSupabase(80)
                        } catch (e: Exception) {
                            Log.w(TAG, "Seller profiles sync during Yaga AI refresh failed: ${e.message}")
                            emptyList()
                        }
                    }
                    productsJob.await()
                    remoteSellers = sellersJob.await()
                }
            } else {
                remoteSellers = try {
                    repository.fetchAllSellerProfilesFromSupabase(80)
                } catch (_: Exception) {
                    emptyList()
                }
            }

            val finalProducts = repository.getDirectAllProducts().ifEmpty { localProducts }
            val serviceItems = finalProducts.filter { isServiceListing(it) }
            val productItems = finalProducts.filter { !isServiceListing(it) }
            val mergedShops = buildShopDirectory(finalProducts, remoteSellers)

            _catalogProducts.value = productItems
            _catalogServices.value = serviceItems
            _catalogShops.value = mergedShops
            _catalogStats.value = YagaAiCatalogStats(
                productCount = productItems.size,
                shopCount = mergedShops.size,
                serviceCount = serviceItems.size
            )
        } finally {
            _isRefreshingCatalog.value = false
        }
    }

    fun runInstantCatalogSearch(
        rawQuery: String,
        scope: YagaAiSearchScope = _searchScope.value
    ) {
        val cleanQuery = rawQuery.trim()
        val effectiveQuery = cleanQuery.ifBlank {
            when (scope) {
                YagaAiSearchScope.ALL -> "Show top products, verified shops, and services"
                YagaAiSearchScope.PRODUCTS -> "Top products on Isoko"
                YagaAiSearchScope.SHOPS -> "Verified shops on Isoko"
                YagaAiSearchScope.SERVICES -> "Available local services on Isoko"
            }
        }
        _searchScope.value = scope

        val userMsg = YagaAiMessage(
            isUser = true,
            text = effectiveQuery,
            searchScope = scope,
            searchQueryUsed = cleanQuery
        )
        _messages.value = _messages.value + userMsg

        viewModelScope.launch {
            if (_catalogProducts.value.isEmpty() && _catalogShops.value.isEmpty() && _catalogServices.value.isEmpty()) {
                refreshCatalogSuspend(syncRemote = true)
            }
            val matches = searchCatalog(cleanQuery, scope)
            val summary = buildLocalCatalogSummary(
                query = cleanQuery,
                scope = scope,
                matches = matches
            )
            val followUps = buildFollowUpPrompts(cleanQuery, scope, matches)

            _messages.value = _messages.value + YagaAiMessage(
                isUser = false,
                text = summary,
                matchedProducts = matches.products,
                matchedShops = matches.shops,
                matchedServices = matches.services,
                searchScope = scope,
                searchQueryUsed = cleanQuery,
                followUpPrompts = followUps,
                isInstantSearchResult = true
            )
            _uiState.value = YagaAiUiState.Success(summary)
        }
    }

    fun sendMessage(
        prompt: String,
        imageUriString: String? = null,
        scopeOverride: YagaAiSearchScope? = null
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() && imageUriString.isNullOrBlank()) return
        if (_uiState.value is YagaAiUiState.Loading || _uiState.value is YagaAiUiState.Streaming) return

        val effectiveScope = scopeOverride ?: _searchScope.value
        scopeOverride?.let { _searchScope.value = it }

        val effectivePrompt = cleanPrompt.ifBlank { "Please analyze this image and tell me what you notice." }
        lastSubmittedPrompt = effectivePrompt
        lastSubmittedImageUri = imageUriString

        val userMsg = YagaAiMessage(
            isUser = true,
            text = effectivePrompt,
            imageUri = imageUriString,
            searchScope = effectiveScope
        )
        _messages.value = _messages.value + userMsg
        generateReply(effectivePrompt, imageUriString, effectiveScope)
    }

    fun retryLastPrompt() {
        if (lastSubmittedPrompt.isBlank() && lastSubmittedImageUri.isNullOrBlank()) return
        if (_uiState.value is YagaAiUiState.Loading || _uiState.value is YagaAiUiState.Streaming) return
        generateReply(lastSubmittedPrompt, lastSubmittedImageUri, _searchScope.value)
    }

    fun cancelGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        if (_uiState.value is YagaAiUiState.Loading || _uiState.value is YagaAiUiState.Streaming) {
            val partial = (_uiState.value as? YagaAiUiState.Streaming)?.partialText?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                conversationHistory.add(AiChatTurn(role = "user", text = lastSubmittedPrompt))
                conversationHistory.add(AiChatTurn(role = "assistant", text = partial))
                _messages.value = _messages.value + YagaAiMessage(
                    isUser = false,
                    text = partial
                )
            }
            _uiState.value = YagaAiUiState.Idle
        }
    }

    fun clearConversation() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        conversationHistory.clear()
        lastSubmittedPrompt = ""
        lastSubmittedImageUri = null
        _messages.value = emptyList()
        _uiState.value = YagaAiUiState.Idle
    }

    private fun generateReply(
        promptText: String,
        imageUriString: String?,
        scope: YagaAiSearchScope
    ) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _uiState.value = YagaAiUiState.Loading
            val accumulatedText = StringBuilder()

            val shouldSearchCatalog = shouldTriggerCatalogSearch(promptText, scope)
            var catalogMatches = CatalogMatchBundle()

            try {
                if (shouldSearchCatalog) {
                    if (_catalogProducts.value.isEmpty() && _catalogShops.value.isEmpty() && _catalogServices.value.isEmpty()) {
                        refreshCatalogSuspend(syncRemote = true)
                    }
                    catalogMatches = searchCatalog(promptText, scope)
                }

                val attachedBitmap = if (!imageUriString.isNullOrBlank()) {
                    loadScaledBitmap(imageUriString)
                } else {
                    null
                }

                val effectiveSystemPrompt = if (shouldSearchCatalog) {
                    buildGroundedSystemPrompt(promptText, scope, catalogMatches)
                } else {
                    BASE_SYSTEM_PROMPT
                }

                val historySnapshot = conversationHistory.toList()

                val completionResult = withTimeout(45_000L) {
                    aiService.streamChatCompletion(
                        systemPrompt = effectiveSystemPrompt,
                        history = historySnapshot,
                        userPrompt = promptText,
                        attachedBitmap = attachedBitmap
                    ) { delta ->
                        accumulatedText.append(delta)
                        _uiState.value = YagaAiUiState.Streaming(accumulatedText.toString())
                    }
                }

                val finalReply = accumulatedText.toString().ifBlank { completionResult.text }.trim()
                if (finalReply.isNotEmpty()) {
                    conversationHistory.add(AiChatTurn(role = "user", text = promptText))
                    conversationHistory.add(AiChatTurn(role = "assistant", text = finalReply))
                    _messages.value = _messages.value + YagaAiMessage(
                        isUser = false,
                        text = finalReply,
                        tokenUsage = completionResult.formatUsageSummary(),
                        matchedProducts = catalogMatches.products,
                        matchedShops = catalogMatches.shops,
                        matchedServices = catalogMatches.services,
                        searchScope = scope,
                        searchQueryUsed = if (shouldSearchCatalog) promptText else null,
                        followUpPrompts = buildFollowUpPrompts(promptText, scope, catalogMatches)
                    )
                    _uiState.value = YagaAiUiState.Success(finalReply)
                } else if (catalogMatches.hasAnyMatches()) {
                    deliverLocalFallbackMatches(promptText, scope, catalogMatches)
                } else {
                    _uiState.value = YagaAiUiState.Error("Yaga AI returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Yaga AI generation timed out", e)
                val partial = accumulatedText.toString().trim()
                if (partial.isNotEmpty()) {
                    conversationHistory.add(AiChatTurn(role = "user", text = promptText))
                    conversationHistory.add(AiChatTurn(role = "assistant", text = partial))
                    _messages.value = _messages.value + YagaAiMessage(
                        isUser = false,
                        text = partial,
                        matchedProducts = catalogMatches.products,
                        matchedShops = catalogMatches.shops,
                        matchedServices = catalogMatches.services,
                        searchScope = scope,
                        followUpPrompts = buildFollowUpPrompts(promptText, scope, catalogMatches)
                    )
                    _uiState.value = YagaAiUiState.Success(partial)
                } else if (catalogMatches.hasAnyMatches()) {
                    deliverLocalFallbackMatches(promptText, scope, catalogMatches)
                } else {
                    _uiState.value = YagaAiUiState.Error("Request timed out after 45 seconds. Check your connection and retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Yaga AI generation failed", e)
                val partial = accumulatedText.toString().trim()
                if (partial.isNotEmpty()) {
                    conversationHistory.add(AiChatTurn(role = "user", text = promptText))
                    conversationHistory.add(AiChatTurn(role = "assistant", text = partial))
                    _messages.value = _messages.value + YagaAiMessage(
                        isUser = false,
                        text = partial,
                        matchedProducts = catalogMatches.products,
                        matchedShops = catalogMatches.shops,
                        matchedServices = catalogMatches.services,
                        searchScope = scope,
                        followUpPrompts = buildFollowUpPrompts(promptText, scope, catalogMatches)
                    )
                    _uiState.value = YagaAiUiState.Success(partial)
                } else if (catalogMatches.hasAnyMatches()) {
                    deliverLocalFallbackMatches(promptText, scope, catalogMatches)
                } else {
                    _uiState.value = YagaAiUiState.Error(
                        e.localizedMessage ?: "Unable to connect to Yaga AI right now."
                    )
                }
            }
        }
    }

    private fun deliverLocalFallbackMatches(
        promptText: String,
        scope: YagaAiSearchScope,
        catalogMatches: CatalogMatchBundle
    ) {
        val fallbackSummary = buildLocalCatalogSummary(promptText, scope, catalogMatches)
        conversationHistory.add(AiChatTurn(role = "user", text = promptText))
        conversationHistory.add(AiChatTurn(role = "assistant", text = fallbackSummary))
        _messages.value = _messages.value + YagaAiMessage(
            isUser = false,
            text = fallbackSummary,
            matchedProducts = catalogMatches.products,
            matchedShops = catalogMatches.shops,
            matchedServices = catalogMatches.services,
            searchScope = scope,
            searchQueryUsed = promptText,
            followUpPrompts = buildFollowUpPrompts(promptText, scope, catalogMatches),
            isInstantSearchResult = true
        )
        _uiState.value = YagaAiUiState.Success(fallbackSummary)
    }

    private fun shouldTriggerCatalogSearch(promptText: String, scope: YagaAiSearchScope): Boolean {
        if (scope != YagaAiSearchScope.ALL) return true
        val lower = promptText.lowercase(Locale.US)
        val tokens = lower.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        if (tokens.any { it in DISCOVERY_KEYWORDS }) return true
        // Also match if prompt mentions any live product title, category, or shop name
        val allNames = _catalogProducts.value.map { it.title.lowercase(Locale.US) } +
            _catalogServices.value.map { it.title.lowercase(Locale.US) } +
            _catalogShops.value.map { it.storeName.lowercase(Locale.US) }
        return tokens.filter { it.length >= 3 && it !in STOP_WORDS }.any { token ->
            allNames.any { name -> name.contains(token) }
        }
    }

    private fun isServiceListing(product: ProductEntity): Boolean {
        if (product.category.equals("Services", ignoreCase = true)) return true
        val combined = "${product.title} ${product.description} ${product.category}".lowercase(Locale.US)
        return SERVICE_TERMS.any { term -> combined.contains(term) }
    }

    private fun buildShopDirectory(
        allProducts: List<ProductEntity>,
        remoteSellers: List<SellerProfileEntity>
    ): List<YagaAiShopResult> {
        val result = mutableListOf<YagaAiShopResult>()
        val matchedProductIds = mutableSetOf<String>()

        for (seller in remoteSellers) {
            val shopProducts = allProducts.filter { p ->
                p.sellerId == seller.userId ||
                    p.sellerId == seller.sellerId ||
                    (seller.storeName.isNotBlank() && p.sellerName.equals(seller.storeName, ignoreCase = true))
            }
            shopProducts.forEach { matchedProductIds.add(it.productId) }
            val computedRating = if (shopProducts.isNotEmpty() && seller.totalReviews == 0) {
                shopProducts.map { it.rating }.average().toFloat()
            } else {
                seller.rating
            }
            result.add(
                YagaAiShopResult(
                    sellerId = seller.sellerId,
                    ownerUserId = seller.userId,
                    storeName = seller.storeName,
                    category = seller.storeCategory.ifBlank { "General Store" },
                    address = seller.storeAddress.ifBlank { "Bujumbura, Burundi" },
                    hours = seller.storeHours.ifBlank { "Mon - Sat: 8:00 AM - 6:00 PM" },
                    phone = seller.storePhone,
                    bio = seller.storeBio,
                    logoUrl = seller.storeLogoUrl,
                    verified = seller.verified,
                    rating = computedRating,
                    totalReviews = seller.totalReviews.takeIf { it > 0 } ?: shopProducts.sumOf { it.reviewCount },
                    totalSales = seller.totalSales,
                    listingCount = shopProducts.size,
                    products = shopProducts
                )
            )
        }

        // Also include sellers derived from marketplace products if they don't already have a SellerProfile row
        val remainingBySeller = allProducts
            .filter { it.productId !in matchedProductIds && it.sellerName.isNotBlank() }
            .groupBy { it.sellerId.ifBlank { it.sellerName.lowercase(Locale.US) } }

        for ((sellerKey, sellerProducts) in remainingBySeller) {
            val first = sellerProducts.first()
            val avgRating = sellerProducts.map { it.rating }.average().toFloat()
            val totalReviews = sellerProducts.sumOf { it.reviewCount }
            val topCategory = sellerProducts.groupingBy { it.category }.eachCount()
                .maxByOrNull { it.value }?.key ?: "General Store"
            result.add(
                YagaAiShopResult(
                    sellerId = sellerKey,
                    ownerUserId = first.sellerId,
                    storeName = first.sellerName,
                    category = topCategory,
                    address = first.location.ifBlank { "Bujumbura, Burundi" },
                    hours = "Mon - Sat: 8:00 AM - 6:00 PM",
                    phone = first.sellerPhone,
                    bio = "Offering ${sellerProducts.size} listing${if (sellerProducts.size == 1) "" else "s"} on Yaga Isoko.",
                    logoUrl = "",
                    verified = first.isVerifiedSeller,
                    rating = avgRating,
                    totalReviews = totalReviews,
                    totalSales = 0,
                    listingCount = sellerProducts.size,
                    products = sellerProducts
                )
            )
        }

        return result.sortedWith(
            compareByDescending<YagaAiShopResult> { it.verified }
                .thenByDescending { it.listingCount }
                .thenByDescending { it.rating }
        )
    }

    private fun extractMaxPriceBudget(query: String): Double? {
        val lower = query.lowercase(Locale.US).replace(",", "").replace(" ", "")
        val regex = Regex("""(?:under|below|max|moinsde|<|<=)(\d+(?:\.\d+)?)(k|m)?""")
        val match = regex.find(lower) ?: return null
        val base = match.groupValues[1].toDoubleOrNull() ?: return null
        return when (match.groupValues[2]) {
            "k" -> base * 1_000.0
            "m" -> base * 1_000_000.0
            else -> base
        }
    }

    private fun searchCatalog(query: String, scope: YagaAiSearchScope): CatalogMatchBundle {
        val maxPrice = extractMaxPriceBudget(query)
        val tokens = query.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }

        val wantsCheapest = query.contains("cheap", ignoreCase = true) ||
            query.contains("lowest", ignoreCase = true) ||
            query.contains("affordable", ignoreCase = true) ||
            maxPrice != null

        fun scoreProduct(p: ProductEntity): Int {
            if (maxPrice != null && p.price > maxPrice) return -1
            if (tokens.isEmpty()) {
                var base = if (p.isAvailable && p.stockCount > 0) 40 else 5
                if (p.isVerifiedSeller) base += 10
                base += (p.rating * 4).toInt()
                return base
            }
            val titleLower = p.title.lowercase(Locale.US)
            val descLower = p.description.lowercase(Locale.US)
            val catLower = p.category.lowercase(Locale.US)
            val sellerLower = p.sellerName.lowercase(Locale.US)
            val locLower = p.location.lowercase(Locale.US)

            var score = 0
            for (t in tokens) {
                when {
                    titleLower.contains(t) -> score += 25
                    catLower.contains(t) -> score += 16
                    sellerLower.contains(t) -> score += 14
                    locLower.contains(t) -> score += 12
                    descLower.contains(t) -> score += 8
                }
            }
            if (score <= 0) return 0
            if (p.isAvailable && p.stockCount > 0) score += 8
            if (p.isVerifiedSeller) score += 5
            score += (p.rating * 2).toInt()
            return score
        }

        fun scoreShop(shop: YagaAiShopResult): Int {
            if (tokens.isEmpty()) {
                var base = if (shop.verified) 20 else 5
                base += shop.listingCount * 4
                base += (shop.rating * 3).toInt()
                return base
            }
            val nameLower = shop.storeName.lowercase(Locale.US)
            val catLower = shop.category.lowercase(Locale.US)
            val addrLower = shop.address.lowercase(Locale.US)
            val bioLower = shop.bio.lowercase(Locale.US)
            val prodBlob = shop.products.joinToString(" ") { "${it.title} ${it.category}" }.lowercase(Locale.US)

            var score = 0
            for (t in tokens) {
                when {
                    nameLower.contains(t) -> score += 28
                    catLower.contains(t) -> score += 18
                    addrLower.contains(t) -> score += 14
                    prodBlob.contains(t) -> score += 12
                    bioLower.contains(t) -> score += 8
                }
            }
            if (score <= 0) return 0
            if (shop.verified) score += 8
            score += minOf(shop.listingCount, 5) * 3
            return score
        }

        val includeProducts = scope == YagaAiSearchScope.ALL || scope == YagaAiSearchScope.PRODUCTS
        val includeShops = scope == YagaAiSearchScope.ALL || scope == YagaAiSearchScope.SHOPS
        val includeServices = scope == YagaAiSearchScope.ALL || scope == YagaAiSearchScope.SERVICES

        val matchedProducts = if (includeProducts) {
            val scored = _catalogProducts.value
                .map { it to scoreProduct(it) }
                .filter { it.second > 0 }
            val sorted = if (wantsCheapest) {
                scored.sortedWith(compareBy<Pair<ProductEntity, Int>> { it.first.price }.thenByDescending { it.second })
            } else {
                scored.sortedWith(compareByDescending<Pair<ProductEntity, Int>> { it.second }.thenByDescending { it.first.rating })
            }
            sorted.map { it.first }.take(6)
        } else {
            emptyList()
        }

        val matchedShops = if (includeShops) {
            _catalogShops.value
                .map { it to scoreShop(it) }
                .filter { it.second > 0 }
                .sortedWith(compareByDescending<Pair<YagaAiShopResult, Int>> { it.second }.thenByDescending { it.first.listingCount })
                .map { it.first }
                .take(5)
        } else {
            emptyList()
        }

        val matchedServices = if (includeServices) {
            _catalogServices.value
                .map { it to scoreProduct(it) }
                .filter { it.second > 0 }
                .sortedWith(compareByDescending<Pair<ProductEntity, Int>> { it.second }.thenByDescending { it.first.rating })
                .map { it.first }
                .take(5)
        } else {
            emptyList()
        }

        return CatalogMatchBundle(
            products = matchedProducts,
            shops = matchedShops,
            services = matchedServices,
            maxPriceBudget = maxPrice
        )
    }

    private fun buildGroundedSystemPrompt(
        query: String,
        scope: YagaAiSearchScope,
        matches: CatalogMatchBundle
    ): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        val sb = StringBuilder(BASE_SYSTEM_PROMPT)
        sb.append("\n\nActive Search Mode: ").append(scope.label)
        sb.append("\nUser Query: \"").append(query).append("\"")
        if (matches.maxPriceBudget != null) {
            sb.append("\nDetected Budget Ceiling: ").append(nf.format(matches.maxPriceBudget.toLong())).append(" BIF")
        }

        if (!matches.hasAnyMatches()) {
            sb.append(
                "\n\nLive Isoko Catalog Matches: No exact matching products, shops, or services were found for this query " +
                    "(catalog currently has ${_catalogProducts.value.size} products, ${_catalogShops.value.size} shops, ${_catalogServices.value.size} services). " +
                    "Be honest that no exact listing matched, do NOT invent fake products or shops, and suggest helpful search terms or categories on Isoko."
            )
            return sb.toString()
        }

        sb.append("\n\nReal Isoko Catalog Matches (these interactive cards will be displayed directly below your message):")
        if (matches.products.isNotEmpty()) {
            sb.append("\nPRODUCTS:")
            matches.products.forEach { p ->
                val stockText = if (p.isAvailable && p.stockCount > 0) "${p.stockCount} in stock" else "Out of stock"
                sb.append("\n- ${p.title} | ${nf.format(p.price.toLong())} ${p.currency} | Category: ${p.category} | Seller: ${p.sellerName} | Location: ${p.location} | Rating: ${p.rating}★ | $stockText")
            }
        }
        if (matches.shops.isNotEmpty()) {
            sb.append("\nSHOPS:")
            matches.shops.forEach { s ->
                val ver = if (s.verified) "Verified" else "Standard"
                sb.append("\n- ${s.storeName} ($ver) | Category: ${s.category} | Address: ${s.address} | Hours: ${s.hours} | ${s.listingCount} items | Rating: ${String.format(Locale.US, "%.1f", s.rating)}★")
            }
        }
        if (matches.services.isNotEmpty()) {
            sb.append("\nSERVICES:")
            matches.services.forEach { svc ->
                sb.append("\n- ${svc.title} | ${nf.format(svc.price.toLong())} ${svc.currency} | Provider: ${svc.sellerName} | Location: ${svc.location} | ${svc.description.take(90)}")
            }
        }
        sb.append("\nSummarize the best matches concisely and tell the user they can tap the cards below to view details, browse a shop, add to cart, or message the seller.")
        return sb.toString()
    }

    private fun buildLocalCatalogSummary(
        query: String,
        scope: YagaAiSearchScope,
        matches: CatalogMatchBundle
    ): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        if (!matches.hasAnyMatches()) {
            val budgetNote = matches.maxPriceBudget?.let { " under ${nf.format(it.toLong())} BIF" }.orEmpty()
            return "No exact ${scope.label.lowercase(Locale.US)} matched \"${query.ifBlank { scope.label }}\"$budgetNote right now.\n\n" +
                "• Try broader keywords (e.g. phone, laptop, fashion, Bujumbura, delivery).\n" +
                "• Switch filter tabs above between All, Products, Shops, and Services."
        }

        val parts = mutableListOf<String>()
        if (matches.products.isNotEmpty()) {
            val top = matches.products.first()
            parts.add(
                "**${matches.products.size} Product${if (matches.products.size == 1) "" else "s"}**: Top pick is **${top.title}** at **${nf.format(top.price.toLong())} ${top.currency}** from ${top.sellerName}."
            )
        }
        if (matches.shops.isNotEmpty()) {
            val topShop = matches.shops.first()
            parts.add(
                "**${matches.shops.size} Shop${if (matches.shops.size == 1) "" else "s"}**: Featuring **${topShop.storeName}** (${topShop.category} • ${topShop.address})."
            )
        }
        if (matches.services.isNotEmpty()) {
            val topSvc = matches.services.first()
            parts.add(
                "**${matches.services.size} Service${if (matches.services.size == 1) "" else "s"}**: Including **${topSvc.title}** by ${topSvc.sellerName} (${nf.format(topSvc.price.toLong())} ${topSvc.currency})."
            )
        }

        val header = if (query.isBlank()) {
            "Here are the top ${scope.label.lowercase(Locale.US)} on Yaga Isoko right now:"
        } else {
            "Here is what I found on Yaga Isoko for **\"$query\"**:"
        }
        return "$header\n\n" + parts.joinToString("\n• ", prefix = "• ") +
            "\n\nTap any card below to view full details, browse a shop's catalog, or chat directly."
    }

    private fun buildFollowUpPrompts(
        query: String,
        scope: YagaAiSearchScope,
        matches: CatalogMatchBundle
    ): List<String> {
        val prompts = mutableListOf<String>()
        if (matches.products.size >= 2) {
            prompts.add("Compare the top 2 products")
        }
        if (matches.products.isNotEmpty() || matches.services.isNotEmpty()) {
            prompts.add("Draft a polite price offer in Kirundi")
        }
        if (matches.shops.isNotEmpty()) {
            prompts.add("Which of these shops has the best rating?")
        }
        if (scope != YagaAiSearchScope.SERVICES && matches.services.isEmpty()) {
            prompts.add("Find related local services")
        }
        if (prompts.isEmpty() && query.isNotBlank()) {
            prompts.add("Show verified shops in Bujumbura")
        }
        return prompts.take(3)
    }

    private suspend fun loadScaledBitmap(uriString: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val ctx = getApplication<Application>()
            val uri = Uri.parse(uriString)
            val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(ctx.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = false
                }
            } else {
                ctx.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return@withContext null

            val maxDimension = 1280
            val width = rawBitmap.width
            val height = rawBitmap.height
            if (width <= maxDimension && height <= maxDimension) {
                rawBitmap
            } else {
                val scale = maxDimension.toFloat() / maxOf(width, height).toFloat()
                Bitmap.createScaledBitmap(
                    rawBitmap,
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image for Yaga AI", e)
            null
        }
    }
}
