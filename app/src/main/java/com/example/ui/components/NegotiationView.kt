package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.util.CurrencyFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NegotiationView(
    product: ProductEntity,
    currentBid: Double?,
    status: String?,
    onBidProposed: (Double) -> Unit,
    modifier: Modifier = Modifier,
    preferredCurrency: String = "BIF"
) {
    val activeCurrency = preferredCurrency.ifBlank { product.currency.ifBlank { "BIF" } }
    var bidInput by remember(product.productId) {
        mutableStateOf(currentBid?.toInt()?.toString() ?: "")
    }
    var selectedPercentage by remember(product.productId) {
        mutableStateOf<Double?>(null)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("negotiation_view_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            // Section Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PriceChange,
                    contentDescription = "Negotiation Tool",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Negotiation & Bidding",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Product card preview inside the negotiation view
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .testTag("product_preview_card")
            ) {
                Row(
                    modifier = Modifier
                        .padding(10.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val imageUrl = product.imageUrls.firstOrNull()
                    if (!imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = product.title,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Text(
                                text = "📦",
                                fontSize = 24.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = product.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = product.category,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = CurrencyFormatter.formatPrice(product.price, activeCurrency, product.currency),
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary,
                                fontSize = 14.sp,
                                textDecoration = if (currentBid != null) TextDecoration.LineThrough else null
                            )
                            if (currentBid != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = CurrencyFormatter.formatPrice(currentBid, activeCurrency, product.currency),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldDark,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Display current negotiation status
            if (status != null && currentBid != null) {
                val formattedBid = CurrencyFormatter.formatPrice(currentBid, activeCurrency, product.currency)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when (status) {
                        "ACCEPTED" -> EmeraldContainer
                        "DECLINED" -> MaterialTheme.colorScheme.errorContainer
                        else -> Color(0xFFFEF3C7) // Warning soft yellow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (status) {
                                "ACCEPTED" -> Icons.Default.CheckCircle
                                "DECLINED" -> Icons.Default.Cancel
                                else -> Icons.Default.Pending
                            },
                            contentDescription = null,
                            tint = when (status) {
                                "ACCEPTED" -> EmeraldPrimary
                                "DECLINED" -> MaterialTheme.colorScheme.error
                                else -> Color(0xFFD97706)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (status) {
                                "ACCEPTED" -> "Bid of $formattedBid Accepted! Price updated! 🎉"
                                "DECLINED" -> "Bid of $formattedBid Declined. Try proposing a new bid."
                                else -> "Pending Seller confirmation for $formattedBid... ⏳"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when (status) {
                                "ACCEPTED" -> EmeraldDark
                                "DECLINED" -> MaterialTheme.colorScheme.onErrorContainer
                                else -> Color(0xFFB45309)
                            }
                        )
                    }
                }
            }

            // Quick percent discount chips
            Text(
                text = "Quick discount suggestions:",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(0.90, 0.85, 0.80, 0.75).forEach { pct ->
                    val discountedPrice = (product.price * pct).toInt()
                    val pctOff = ((1 - pct) * 100).toInt()
                    val isSelected = selectedPercentage == pct

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) EmeraldContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                selectedPercentage = pct
                                bidInput = discountedPrice.toString()
                            }
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .testTag("discount_chip_$pctOff")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(6.dp)
                        ) {
                            Text(
                                text = "-$pctOff%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) EmeraldPrimary else EmeraldDark
                            )
                            Text(
                                text = CurrencyFormatter.formatCompactPrice(
                                    CurrencyFormatter.toBif(discountedPrice.toDouble(), product.currency),
                                    activeCurrency
                                ),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isSelected) EmeraldDark else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Text field input for custom amount
            OutlinedTextField(
                value = bidInput,
                onValueChange = {
                    bidInput = it
                    selectedPercentage = null
                },
                label = { Text("Propose Bid Price (${product.currency.ifBlank { "BIF" }})") },
                placeholder = { Text("e.g. ${(product.price * 0.85).toInt()}") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_bid_input"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (bidInput.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                bidInput = ""
                                selectedPercentage = null
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear Input",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    focusedLabelColor = EmeraldPrimary
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Propose Button
            val finalBidPrice = bidInput.toDoubleOrNull()
            val isButtonEnabled = finalBidPrice != null && finalBidPrice > 0 && finalBidPrice < product.price

            Button(
                onClick = {
                    if (finalBidPrice != null) {
                        onBidProposed(finalBidPrice)
                    }
                },
                enabled = isButtonEnabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("submit_bid_button"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (finalBidPrice != null) {
                        "Submit Bid (${CurrencyFormatter.formatPrice(finalBidPrice, activeCurrency, product.currency)})"
                    } else {
                        "Propose Bid"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}
