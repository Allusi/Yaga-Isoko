package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.entity.NegotiationEntity
import com.example.data.repository.YagaRepository
import com.example.data.SupabaseService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface BidSubmissionUiState {
    object Idle : BidSubmissionUiState
    object Submitting : BidSubmissionUiState
    object Success : BidSubmissionUiState
    data class Error(val message: String) : BidSubmissionUiState
}

class BidSubmissionViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = YagaRepository(AppDatabase.getDatabase(application))
    private val supabaseService = SupabaseService()

    private val _uiState = MutableStateFlow<BidSubmissionUiState>(BidSubmissionUiState.Idle)
    val uiState: StateFlow<BidSubmissionUiState> = _uiState.asStateFlow()

    fun submitBid(productId: String, bidPrice: Double) {
        viewModelScope.launch {
            _uiState.value = BidSubmissionUiState.Submitting
            try {
                // Core validation logic
                if (bidPrice <= 0) {
                    _uiState.value = BidSubmissionUiState.Error("Bid price must be greater than zero")
                    return@launch
                }

                // Get current user details
                val user = repository.getCurrentUserDirect()
                val buyerId = user?.userId ?: "usr_self_101"
                val buyerName = user?.name ?: "Customer"

                // Get product details
                val product = repository.getProductDirect(productId)
                if (product == null) {
                    _uiState.value = BidSubmissionUiState.Error("Product not found")
                    return@launch
                }

                if (bidPrice >= product.price) {
                    _uiState.value = BidSubmissionUiState.Error("Bid price must be lower than original price")
                    return@launch
                }

                // Check for existing negotiation or make a new one
                val existing = repository.getNegotiationForProductAndBuyer(productId, buyerId)
                val negotiation = if (existing != null) {
                    existing.copy(
                        bidPrice = bidPrice,
                        status = "PENDING",
                        createdAt = System.currentTimeMillis()
                    )
                } else {
                    NegotiationEntity(
                        negotiationId = "neg_" + productId + "_" + buyerId + "_" + System.currentTimeMillis(),
                        productId = productId,
                        productTitle = product.title,
                        productPrice = product.price,
                        buyerId = buyerId,
                        buyerName = buyerName,
                        sellerId = product.sellerId,
                        sellerName = product.sellerName,
                        bidPrice = bidPrice,
                        status = "PENDING",
                        createdAt = System.currentTimeMillis()
                    )
                }

                // Save locally to database
                repository.insertNegotiationDirect(negotiation)

                // Perform network call to sync with Supabase remote database
                val networkSuccess = withContext(Dispatchers.IO) {
                    try {
                        supabaseService.syncNegotiationToSupabase(negotiation)
                    } catch (e: Exception) {
                        false
                    }
                }

                if (networkSuccess) {
                    _uiState.value = BidSubmissionUiState.Success
                } else {
                    _uiState.value = BidSubmissionUiState.Error("Failed to synchronize bid with remote database")
                }

            } catch (e: Exception) {
                _uiState.value = BidSubmissionUiState.Error("Failed to submit bid: ${e.message}")
            }
        }
    }

    fun resetState() {
        _uiState.value = BidSubmissionUiState.Idle
    }
}
