package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.PaymentGatewayHealth
import com.example.data.local.entity.ProductEntity
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

data class DeliveryMethodOption(
    val id: String,
    val title: String,
    val eta: String,
    val feeBif: Double,
    val badge: String,
    val icon: ImageVector
)

data class CheckoutPaymentOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val badgeText: String,
    val providerId: String = "COD",
    val isDigital: Boolean = false,
    val ussdCode: String? = null,
    val icon: ImageVector
)

@Composable
fun OrderCheckoutDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirmOrder: (quantity: Int, deliveryAddress: String, paymentMethod: String, notes: String) -> Unit = { _, _, _, _ -> },
    onCheckCheckoutReadiness: (suspend () -> PaymentGatewayHealth)? = null,
    onVerifyAndSubmitOrder: (suspend (
        quantity: Int,
        deliveryMethod: String,
        deliveryAddress: String,
        paymentMethod: String,
        paymentProviderId: String,
        payerPhone: String,
        paymentReference: String,
        notes: String
    ) -> Result<String>)? = null,
    onChatSeller: ((ProductEntity) -> Unit)? = null,
    onViewOrders: (() -> Unit)? = null,
    initialQuantity: Int = 1,
    bucketItems: List<Pair<ProductEntity, Int>>? = null,
    initialBuyerPhone: String = "",
    preferredCurrency: String = "BIF",
    defaultRegion: String = "Bujumbura"
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val isBucketCheckout = !bucketItems.isNullOrEmpty()
    val maxQty = product.stockCount.coerceAtLeast(1)
    val currencyFormatter = remember { NumberFormat.getNumberInstance(Locale.US) }

    var isOrderPlaced by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isCheckingReadiness by remember { mutableStateOf(onCheckCheckoutReadiness != null) }
    var checkoutHealth by remember { mutableStateOf<PaymentGatewayHealth?>(null) }
    var placedOrderSummaryRef by remember { mutableStateOf("") }
    var placedDeliverySummary by remember { mutableStateOf("") }
    var placedPaymentSummary by remember { mutableStateOf("") }
    var placedOrderCode by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(onCheckCheckoutReadiness) {
        if (onCheckCheckoutReadiness != null) {
            isCheckingReadiness = true
            checkoutHealth = try {
                onCheckCheckoutReadiness.invoke()
            } catch (e: Exception) {
                PaymentGatewayHealth(
                    backendReachable = false,
                    edgeFunctionDeployed = false,
                    digitalPaymentsEnabled = false,
                    codEnabled = false,
                    statusMessage = "Unable to reach order server (${e.message ?: "error"})."
                )
            }
            isCheckingReadiness = false
        }
    }

    var quantity by remember(product.productId, initialQuantity) {
        mutableIntStateOf(initialQuantity.coerceIn(1, maxQty))
    }

    val provinces = remember {
        listOf(
            "Bujumbura Mairie",
            "Gitega City",
            "Ngozi",
            "Kayanza",
            "Rumonge",
            "Muyinga",
            "Makamba"
        )
    }
    var deliveryProvince by remember(defaultRegion) {
        mutableStateOf(
            provinces.firstOrNull { it.startsWith(defaultRegion, ignoreCase = true) }
                ?: provinces.first()
        )
    }
    var streetAddress by remember { mutableStateOf("") }
    var contactPhone by remember(initialBuyerPhone) { mutableStateOf(initialBuyerPhone) }

    val deliveryMethods = remember {
        listOf(
            DeliveryMethodOption(
                id = "STANDARD",
                title = "Standard Delivery",
                eta = "1-2 days",
                feeBif = 2000.0,
                badge = "Best Value",
                icon = Icons.Default.LocalShipping
            ),
            DeliveryMethodOption(
                id = "EXPRESS",
                title = "Express Same-Day",
                eta = "2-4 hours",
                feeBif = 5000.0,
                badge = "Fastest",
                icon = Icons.Default.FlashOn
            ),
            DeliveryMethodOption(
                id = "PICKUP",
                title = "Self-Pickup",
                eta = "Today",
                feeBif = 0.0,
                badge = "Free",
                icon = Icons.Default.Storefront
            )
        )
    }
    var selectedDeliveryMethod by remember { mutableStateOf(deliveryMethods.first()) }

    val paymentOptions = remember {
        listOf(
            CheckoutPaymentOption(
                id = "Pay on Delivery (COD)",
                label = "Pay on Delivery (COD)",
                subtitle = "Verified server stock lock; pay cash upon delivery",
                badgeText = "Popular",
                providerId = "COD",
                isDigital = false,
                icon = Icons.Default.Payments
            ),
            CheckoutPaymentOption(
                id = "Lumicash Mobile Money",
                label = "Lumicash Mobile Money",
                subtitle = "Live Lumitel wallet push via PawaPay / Flutterwave",
                badgeText = "Instant",
                providerId = "LUMICASH",
                isDigital = true,
                ussdCode = "*163#",
                icon = Icons.Default.PhoneAndroid
            ),
            CheckoutPaymentOption(
                id = "Ecocash Mobile Money",
                label = "Ecocash Mobile Money",
                subtitle = "Live Econet Leo wallet push via PawaPay / Flutterwave",
                badgeText = "Instant",
                providerId = "ECOCASH",
                isDigital = true,
                ussdCode = "*150#",
                icon = Icons.Default.Smartphone
            ),
            CheckoutPaymentOption(
                id = "Card (Visa / Mastercard)",
                label = "Card (Visa / Mastercard)",
                subtitle = "Verified Stripe PaymentIntent settlement",
                badgeText = "Card",
                providerId = "CARD",
                isDigital = true,
                icon = Icons.Default.CreditCard
            ),
            CheckoutPaymentOption(
                id = "BCB Bank Transfer",
                label = "BCB Bank Transfer",
                subtitle = "Server-verified BCB transfer slip settlement",
                badgeText = "Bank",
                providerId = "BCB",
                isDigital = true,
                icon = Icons.Default.AccountBalance
            )
        )
    }
    var paymentMethod by remember { mutableStateOf("Pay on Delivery (COD)") }
    var mobileMoneyPhone by remember(initialBuyerPhone) { mutableStateOf(initialBuyerPhone) }
    var paymentReference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    // Normalize all amounts in BIF for accurate multi-currency & delivery fee aggregation
    val itemsSubtotalBif = remember(isBucketCheckout, bucketItems, product.price, product.currency, quantity) {
        if (isBucketCheckout) {
            bucketItems!!.sumOf { (prod, qty) ->
                CurrencyFormatter.toBif(prod.price * qty, prod.currency.ifBlank { "BIF" })
            }
        } else {
            CurrencyFormatter.toBif(product.price * quantity, product.currency.ifBlank { "BIF" })
        }
    }
    val deliveryFeeBif = selectedDeliveryMethod.feeBif
    val computedTotalBif = itemsSubtotalBif + deliveryFeeBif

    val distinctSellers = remember(isBucketCheckout, bucketItems, product) {
        if (isBucketCheckout) {
            bucketItems!!.map { it.first.sellerName }.filter { it.isNotBlank() }.distinct()
        } else {
            listOf(product.sellerName).filter { it.isNotBlank() }
        }
    }
    val pickupLocationsText = remember(isBucketCheckout, bucketItems, product) {
        if (isBucketCheckout) {
            val locs = bucketItems!!.map { it.first.location }.filter { it.isNotBlank() }.distinct()
            if (locs.size > 1) "${locs.size} seller pickup points" else (locs.firstOrNull() ?: product.location)
        } else {
            product.location.ifBlank { "Seller Location" }
        }
    }

    val selectedPaymentOption = remember(paymentMethod, paymentOptions) {
        paymentOptions.firstOrNull { it.id == paymentMethod } ?: paymentOptions.first()
    }
    val isMobileMoney = selectedPaymentOption.providerId == "LUMICASH" || selectedPaymentOption.providerId == "ECOCASH"
    val isCardPayment = selectedPaymentOption.providerId == "CARD"
    val isBankTransfer = selectedPaymentOption.providerId == "BCB"

    val deliveryReady = selectedDeliveryMethod.id == "PICKUP" || deliveryProvince.isNotBlank()
    val paymentReady = when {
        isMobileMoney -> mobileMoneyPhone.filter { it.isDigit() }.length >= 8
        isBankTransfer -> paymentReference.trim().length >= 3
        isCardPayment -> paymentReference.trim().length >= 6
        else -> true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 780.dp)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Cohesive Emerald-Gold Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(EmeraldDark, EmeraldPrimary)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isOrderPlaced) Icons.Default.CheckCircle else Icons.Default.ShoppingBag,
                                contentDescription = null,
                                tint = if (isOrderPlaced) Color.White else GoldLight,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isOrderPlaced) "Order Confirmed!" else "Checkout & Delivery",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = Color.White
                            )
                            Text(
                                text = if (isOrderPlaced) {
                                    "Receipt & live tracking ready"
                                } else {
                                    "Yaga Buyer Protection • Direct Seller Sync"
                                },
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Checkout",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Readiness Stepper Strip (active during checkout)
                if (!isOrderPlaced) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EmeraldContainer.copy(alpha = 0.4f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CheckoutStepPill(
                            step = "1",
                            label = "Items",
                            completed = true,
                            modifier = Modifier.weight(1f)
                        )
                        CheckoutStepPill(
                            step = "2",
                            label = "Delivery",
                            completed = deliveryReady,
                            modifier = Modifier.weight(1f)
                        )
                        CheckoutStepPill(
                            step = "3",
                            label = "Payment",
                            completed = paymentReady,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Scrollable Body
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    if (isOrderPlaced) {
                        OrderSuccessBody(
                            product = product,
                            quantity = quantity,
                            isBucketCheckout = isBucketCheckout,
                            bucketItems = bucketItems,
                            placedOrderCode = placedOrderCode,
                            placedOrderSummaryRef = placedOrderSummaryRef,
                            placedDeliverySummary = placedDeliverySummary,
                            placedPaymentSummary = placedPaymentSummary,
                            computedTotalBif = computedTotalBif,
                            preferredCurrency = preferredCurrency,
                            onCopyTracking = {
                                val textToCopy = "Order $placedOrderCode • $placedOrderSummaryRef"
                                clipboardManager.setText(AnnotatedString(textToCopy))
                                Toast.makeText(context, "Order reference copied!", Toast.LENGTH_SHORT).show()
                            }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Live Checkout & Payment Server Verification Status
                            if (onCheckCheckoutReadiness != null || onVerifyAndSubmitOrder != null) {
                                val health = checkoutHealth
                                val isOffline = health != null && (!health.backendReachable || !health.edgeFunctionDeployed)
                                val isDigitalReady = !isOffline && health?.digitalPaymentsEnabled == true
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = when {
                                        isCheckingReadiness -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        isOffline -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                        isDigitalReady -> EmeraldContainer.copy(alpha = 0.55f)
                                        else -> GoldAccent.copy(alpha = 0.14f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isOffline -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                            isDigitalReady -> EmeraldPrimary.copy(alpha = 0.45f)
                                            else -> GoldAccent.copy(alpha = 0.45f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("checkout_system_status_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (isCheckingReadiness) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = EmeraldPrimary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = when {
                                                    isOffline -> Icons.Default.CloudOff
                                                    isDigitalReady -> Icons.Default.VerifiedUser
                                                    else -> Icons.Default.Security
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    isOffline -> MaterialTheme.colorScheme.error
                                                    isDigitalReady -> EmeraldDark
                                                    else -> Color(0xFF92400E)
                                                },
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = when {
                                                    isCheckingReadiness -> "Verifying live stock & payment gateway..."
                                                    isOffline -> "Checkout Blocked: Server Offline"
                                                    isDigitalReady -> "Live Stock & Payment Gateway Ready"
                                                    else -> "Order Server Ready • COD Verified"
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when {
                                                    isOffline -> MaterialTheme.colorScheme.onErrorContainer
                                                    isDigitalReady -> EmeraldDark
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                            Text(
                                                text = when {
                                                    isCheckingReadiness -> "Checking Supabase order persistence and payment providers"
                                                    health != null -> health.statusMessage
                                                    else -> "Orders are verified on the live server before confirmation."
                                                },
                                                fontSize = 10.5.sp,
                                                color = if (isOffline) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isOffline && onCheckCheckoutReadiness != null) {
                                            TextButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        isCheckingReadiness = true
                                                        checkoutHealth = onCheckCheckoutReadiness.invoke()
                                                        isCheckingReadiness = false
                                                    }
                                                }
                                            ) {
                                                Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            // 1. Item / Bucket Hero Card + Live Cost Summary
                            CheckoutOrderSummaryCard(
                                product = product,
                                quantity = quantity,
                                maxQty = maxQty,
                                isBucketCheckout = isBucketCheckout,
                                bucketItems = bucketItems,
                                distinctSellers = distinctSellers,
                                selectedDeliveryMethod = selectedDeliveryMethod,
                                itemsSubtotalBif = itemsSubtotalBif,
                                deliveryFeeBif = deliveryFeeBif,
                                computedTotalBif = computedTotalBif,
                                preferredCurrency = preferredCurrency,
                                onDecreaseQty = { if (quantity > 1) quantity-- },
                                onIncreaseQty = { if (quantity < maxQty) quantity++ }
                            )

                            // 2. Delivery Method Selector
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectionHeaderRow(
                                    title = "1. Delivery Option",
                                    subtitle = if (selectedDeliveryMethod.id == "PICKUP") "Zero delivery fee" else "Tracked door-to-door"
                                )
                                deliveryMethods.forEach { method ->
                                    val isSelected = selectedDeliveryMethod.id == method.id
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSelected) EmeraldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedDeliveryMethod = method }
                                            .testTag("delivery_method_${method.id.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) EmeraldPrimary.copy(alpha = 0.14f)
                                                        else MaterialTheme.colorScheme.surface
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = method.icon,
                                                    contentDescription = null,
                                                    tint = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = method.title,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = if (method.feeBif == 0.0) EmeraldContainer else GoldAccent.copy(alpha = 0.18f)
                                                    ) {
                                                        Text(
                                                            text = method.badge,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (method.feeBif == 0.0) EmeraldDark else Color(0xFF92400E),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (method.id == "PICKUP") "Pickup: $pickupLocationsText" else "Est. ${method.eta}",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = if (method.feeBif == 0.0) "FREE" else "+${CurrencyFormatter.formatCompactPrice(method.feeBif, preferredCurrency)}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isSelected || method.feeBif == 0.0) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // 3. Delivery Destination (animated)
                            AnimatedVisibility(
                                visible = selectedDeliveryMethod.id != "PICKUP",
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SectionHeaderRow(
                                        title = "2. Delivery Destination",
                                        subtitle = "Select province & street"
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(provinces) { prov ->
                                            FilterChip(
                                                selected = (deliveryProvince == prov),
                                                onClick = { deliveryProvince = prov },
                                                label = { Text(prov, fontSize = 11.sp) },
                                                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = EmeraldContainer,
                                                    selectedLabelColor = EmeraldDark
                                                )
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = streetAddress,
                                        onValueChange = {
                                            streetAddress = it
                                            validationError = null
                                        },
                                        label = { Text("Quarter / Street / Landmark (Optional)", fontSize = 12.sp) },
                                        placeholder = { Text("e.g., Rohero II, Av. de l'Uprona #14", fontSize = 12.sp) },
                                        leadingIcon = {
                                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("checkout_street_input")
                                    )
                                    OutlinedTextField(
                                        value = contactPhone,
                                        onValueChange = {
                                            contactPhone = it
                                            validationError = null
                                        },
                                        label = { Text("Recipient Phone (Optional)", fontSize = 12.sp) },
                                        placeholder = { Text("+257 79 000 000", fontSize = 12.sp) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Phone, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                        },
                                        trailingIcon = {
                                            if (initialBuyerPhone.isNotBlank() && contactPhone.isBlank()) {
                                                TextButton(
                                                    onClick = { contactPhone = initialBuyerPhone },
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Text("Use Mine", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("checkout_contact_phone_input")
                                    )
                                }
                            }

                            // 4. Payment Method Selector
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectionHeaderRow(
                                    title = "3. Payment Method",
                                    subtitle = if (isMobileMoney || isBankTransfer) "Digital Transfer" else "Pay at Handover"
                                )
                                paymentOptions.forEach { opt ->
                                    val isSelected = paymentMethod == opt.id
                                    val providerUnsupported = checkoutHealth != null && opt.isDigital && !checkoutHealth!!.digitalPaymentsEnabled
                                    val effectiveBadge = if (providerUnsupported) "Gateway Off" else opt.badgeText
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSelected) EmeraldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                paymentMethod = opt.id
                                                validationError = null
                                            }
                                            .testTag("payment_option_${opt.id.substringBefore(" ").lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = {
                                                    paymentMethod = opt.id
                                                    validationError = null
                                                },
                                                colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                                            )
                                            Icon(
                                                imageVector = opt.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = opt.label,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        color = if (providerUnsupported) Color(0xFFF59E0B).copy(alpha = 0.2f) else EmeraldPrimary.copy(alpha = 0.14f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = effectiveBadge,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (providerUnsupported) Color(0xFF92400E) else EmeraldPrimary,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (providerUnsupported) {
                                                        "Server payment gateway secret required before accepting live payments"
                                                    } else {
                                                        opt.subtitle
                                                    },
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                // Contextual Mobile Money Input & USSD Helper
                                AnimatedVisibility(visible = isMobileMoney) {
                                    val selectedOpt = paymentOptions.firstOrNull { it.id == paymentMethod }
                                    val formattedTotalDisplay = CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF")
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = EmeraldContainer.copy(alpha = 0.3f),
                                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (paymentMethod.contains("Lumicash")) {
                                                    "Enter your Lumicash wallet number to authorize $formattedTotalDisplay"
                                                } else {
                                                    "Enter your Ecocash wallet number to authorize $formattedTotalDisplay"
                                                },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EmeraldDark
                                            )

                                            // Quick action row: Same as recipient phone + Dial USSD
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (contactPhone.isNotBlank() && mobileMoneyPhone != contactPhone) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            mobileMoneyPhone = contactPhone
                                                            validationError = null
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                                    ) {
                                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Same as recipient", fontSize = 11.sp)
                                                    }
                                                }
                                                selectedOpt?.ussdCode?.let { ussd ->
                                                    FilledTonalButton(
                                                        onClick = {
                                                            try {
                                                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(ussd)}"))
                                                                context.startActivity(intent)
                                                            } catch (_: Exception) {
                                                                clipboardManager.setText(AnnotatedString(ussd))
                                                                Toast.makeText(context, "Copied USSD $ussd", Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        colors = ButtonDefaults.filledTonalButtonColors(
                                                            containerColor = EmeraldContainer,
                                                            contentColor = EmeraldDark
                                                        ),
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                                    ) {
                                                        Icon(Icons.Default.Dialpad, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Dial $ussd", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }

                                            OutlinedTextField(
                                                value = mobileMoneyPhone,
                                                onValueChange = {
                                                    mobileMoneyPhone = it
                                                    validationError = null
                                                },
                                                label = { Text("Mobile Money Phone *", fontSize = 12.sp) },
                                                placeholder = { Text("+257 79 123 456", fontSize = 12.sp) },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("checkout_momo_phone_input")
                                            )
                                            OutlinedTextField(
                                                value = paymentReference,
                                                onValueChange = { paymentReference = it },
                                                label = { Text("Transaction ID / Ref (Optional)", fontSize = 12.sp) },
                                                placeholder = { Text("Auto-generated if sent via prompt", fontSize = 12.sp) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("checkout_momo_ref_input")
                                            )
                                        }
                                    }
                                }

                                // Contextual Card Payment Reference Input
                                AnimatedVisibility(visible = isCardPayment) {
                                    val formattedTotalDisplay = CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF")
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = EmeraldContainer.copy(alpha = 0.25f),
                                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Authorize $formattedTotalDisplay via Stripe PaymentIntent verification.",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EmeraldDark
                                            )
                                            OutlinedTextField(
                                                value = paymentReference,
                                                onValueChange = {
                                                    paymentReference = it
                                                    validationError = null
                                                },
                                                label = { Text("Stripe PaymentIntent ID *", fontSize = 12.sp) },
                                                placeholder = { Text("e.g., pi_3Q...", fontSize = 12.sp) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("checkout_card_ref_input")
                                            )
                                        }
                                    }
                                }

                                // Contextual BCB Bank Transfer Input
                                AnimatedVisibility(visible = isBankTransfer) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = GoldAccent.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val formattedTotalDisplay = CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF")
                                            Text(
                                                text = "Transfer $formattedTotalDisplay via BCB to ${product.sellerName} and enter your slip/transfer reference.",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF78350F)
                                            )
                                            if (product.sellerPhone.isNotBlank()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color.White.copy(alpha = 0.6f))
                                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "Seller Ref Contact: ${product.sellerPhone}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = Color(0xFF78350F)
                                                    )
                                                    TextButton(
                                                        onClick = {
                                                            clipboardManager.setText(AnnotatedString(product.sellerPhone))
                                                            Toast.makeText(context, "Seller phone copied", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier.minimumInteractiveComponentSize()
                                                    ) {
                                                        Text("Copy", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                            OutlinedTextField(
                                                value = paymentReference,
                                                onValueChange = {
                                                    paymentReference = it
                                                    validationError = null
                                                },
                                                label = { Text("BCB Transfer Reference *", fontSize = 12.sp) },
                                                placeholder = { Text("e.g., BCB-2026-8842", fontSize = 12.sp) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("checkout_bank_ref_input")
                                            )
                                        }
                                    }
                                }
                            }

                            // 5. Delivery Instructions
                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("Delivery Instructions (Optional)", fontSize = 12.sp) },
                                placeholder = { Text("Call when at the gate, preferred time...", fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(Icons.Default.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_notes_input")
                            )

                            // Buyer Protection Trust Strip
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldContainer.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = EmeraldDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Order chat & status tracking stay open until you confirm delivery.",
                                        fontSize = 11.sp,
                                        color = EmeraldDark,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            if (validationError != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("checkout_validation_error")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = validationError!!,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Sticky Bottom Action Bar (always visible without scrolling)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isOrderPlaced) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (onViewOrders != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onViewOrders()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("view_orders_from_success")
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("My Orders", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onChatSeller?.invoke(product)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("chat_seller_from_order_success")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Chat with Seller", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Close", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                enabled = !isSubmitting,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Cancel", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    if (isSubmitting) return@Button
                                    if (isMobileMoney && mobileMoneyPhone.filter { it.isDigit() }.length < 8) {
                                        validationError = "Enter a valid Mobile Money phone number (at least 8 digits)."
                                        return@Button
                                    }
                                    if (isBankTransfer && paymentReference.trim().length < 3) {
                                        validationError = "Enter your BCB transfer slip reference."
                                        return@Button
                                    }
                                    if (isCardPayment && paymentReference.trim().length < 6) {
                                        validationError = "Enter a valid Stripe PaymentIntent reference."
                                        return@Button
                                    }

                                    val deliveryFeeDisplay = CurrencyFormatter.formatCompactPrice(deliveryFeeBif, preferredCurrency)
                                    val composedDelivery = when {
                                        selectedDeliveryMethod.id == "PICKUP" ->
                                            "Self-Pickup at $pickupLocationsText (FREE)"
                                        streetAddress.isNotBlank() ->
                                            "$deliveryProvince — ${streetAddress.trim()} (${selectedDeliveryMethod.title}: ${currencyFormatter.format(deliveryFeeBif.toInt())} F)"
                                        else ->
                                            "$deliveryProvince (${selectedDeliveryMethod.title}: ${currencyFormatter.format(deliveryFeeBif.toInt())} F)"
                                    }

                                    val composedPayment = when {
                                        isMobileMoney -> {
                                            val refPart = paymentReference.trim().takeIf { it.isNotBlank() }?.let { " • Ref: $it" } ?: ""
                                            "$paymentMethod (${mobileMoneyPhone.trim()}$refPart)"
                                        }
                                        isBankTransfer || isCardPayment ->
                                            "$paymentMethod (Ref: ${paymentReference.trim()})"
                                        else -> paymentMethod
                                    }

                                    val composedNotes = buildList {
                                        if (contactPhone.isNotBlank()) add("Phone: ${contactPhone.trim()}")
                                        if (notes.isNotBlank()) add(notes.trim())
                                    }.joinToString(" | ")

                                    if (onVerifyAndSubmitOrder != null) {
                                        if (checkoutHealth != null && (!checkoutHealth!!.backendReachable || !checkoutHealth!!.edgeFunctionDeployed)) {
                                            validationError = checkoutHealth!!.statusMessage.ifBlank {
                                                "Checkout blocked: checkout verification service is offline or not deployed."
                                            }
                                            return@Button
                                        }
                                        if (!selectedPaymentOption.isDigital && checkoutHealth != null && !checkoutHealth!!.codEnabled) {
                                            validationError = "Pay on Delivery (COD) is currently unavailable on the server."
                                            return@Button
                                        }
                                        if (selectedPaymentOption.isDigital && checkoutHealth != null && !checkoutHealth!!.digitalPaymentsEnabled) {
                                            validationError = "${selectedPaymentOption.label} is blocked because no live payment gateway secret is configured on the server. Select Pay on Delivery (COD) instead."
                                            return@Button
                                        }
                                        isSubmitting = true
                                        validationError = null
                                        coroutineScope.launch {
                                            val result = try {
                                                onVerifyAndSubmitOrder.invoke(
                                                    quantity,
                                                    selectedDeliveryMethod.id,
                                                    composedDelivery,
                                                    composedPayment,
                                                    selectedPaymentOption.providerId,
                                                    mobileMoneyPhone.trim(),
                                                    paymentReference.trim(),
                                                    composedNotes
                                                )
                                            } catch (e: Exception) {
                                                Result.failure(e)
                                            }
                                            isSubmitting = false
                                            result.onSuccess { verifiedCode ->
                                                placedOrderCode = verifiedCode
                                                placedOrderSummaryRef = "${product.title.take(12).uppercase().replace(" ", "")} • ${CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF")} ($deliveryFeeDisplay ship)"
                                                placedDeliverySummary = composedDelivery
                                                placedPaymentSummary = composedPayment
                                                isOrderPlaced = true
                                            }.onFailure { err ->
                                                validationError = err.message ?: "Checkout verification failed. Order was not placed."
                                            }
                                        }
                                    } else {
                                        onConfirmOrder(quantity, composedDelivery, composedPayment, composedNotes)
                                        placedOrderCode = "#ORD-${(System.currentTimeMillis() % 1000000).toString().padStart(6, '0')}"
                                        placedOrderSummaryRef = "${product.title.take(12).uppercase().replace(" ", "")} • ${CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF")} ($deliveryFeeDisplay ship)"
                                        placedDeliverySummary = composedDelivery
                                        placedPaymentSummary = composedPayment
                                        isOrderPlaced = true
                                    }
                                },
                                enabled = !isSubmitting && !isCheckingReadiness,
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("confirm_order_now_button")
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.Black
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Verifying...",
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                } else {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Confirm (${CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF")})",
                                        fontWeight = FontWeight.ExtraBold,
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
    }
}

@Composable
private fun CheckoutStepPill(
    step: String,
    label: String,
    completed: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (completed) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            1.dp,
            if (completed) EmeraldPrimary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (completed) EmeraldPrimary else MaterialTheme.colorScheme.outline),
                contentAlignment = Alignment.Center
            ) {
                if (completed) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                } else {
                    Text(step, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (completed) FontWeight.Bold else FontWeight.Medium,
                color = if (completed) EmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = EmeraldPrimary
        )
    }
}

@Composable
private fun CheckoutOrderSummaryCard(
    product: ProductEntity,
    quantity: Int,
    maxQty: Int,
    isBucketCheckout: Boolean,
    bucketItems: List<Pair<ProductEntity, Int>>?,
    distinctSellers: List<String>,
    selectedDeliveryMethod: DeliveryMethodOption,
    itemsSubtotalBif: Double,
    deliveryFeeBif: Double,
    computedTotalBif: Double,
    preferredCurrency: String,
    onDecreaseQty: () -> Unit,
    onIncreaseQty: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isBucketCheckout && !bucketItems.isNullOrEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bucket Checkout (${bucketItems.sumOf { it.second }} items)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldContainer
                    ) {
                        Text(
                            text = "${distinctSellers.size.coerceAtLeast(1)} seller(s)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDark,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                bucketItems.forEach { (itemProd, itemQty) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProductMiniThumb(imageUrl = itemProd.imageUrls.firstOrNull(), title = itemProd.title, sizeDp = 40)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$itemQty × ${itemProd.title}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${itemProd.sellerName} • ${itemProd.location}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = CurrencyFormatter.formatPrice(itemProd.price * itemQty, preferredCurrency, itemProd.currency),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProductMiniThumb(imageUrl = product.imageUrls.firstOrNull(), title = product.title, sizeDp = 58)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = product.title,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = product.sellerName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (product.isVerifiedSeller) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = "Verified Seller",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = "• ${product.location}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${CurrencyFormatter.formatPrice(product.price, preferredCurrency, product.currency)} / unit",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldContainer
                            ) {
                                Text(
                                    text = "${product.stockCount} left",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldDark,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Accessible 48dp touch-target Quantity Stepper
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Quantity", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            text = "${product.condition} • Max $maxQty",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedIconButton(
                            onClick = onDecreaseQty,
                            enabled = quantity > 1,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("checkout_qty_minus")
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = "$quantity",
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp),
                            fontSize = 16.sp
                        )
                        OutlinedIconButton(
                            onClick = onIncreaseQty,
                            enabled = quantity < maxQty,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("checkout_qty_plus")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase quantity", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Items Subtotal", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = CurrencyFormatter.formatPrice(itemsSubtotalBif, preferredCurrency, "BIF"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Delivery (${selectedDeliveryMethod.title})",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (deliveryFeeBif == 0.0) "FREE" else CurrencyFormatter.formatPrice(deliveryFeeBif, preferredCurrency, "BIF"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (deliveryFeeBif == 0.0) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text(
                        text = CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF"),
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        modifier = Modifier.testTag("checkout_total_amount")
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductMiniThumb(
    imageUrl: String?,
    title: String,
    sizeDp: Int
) {
    if (!imageUrl.isNullOrBlank()) {
        AsyncImage(
            model = imageUrl,
            contentDescription = title,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(EmeraldContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ShoppingBag,
                contentDescription = null,
                tint = EmeraldPrimary,
                modifier = Modifier.size((sizeDp * 0.48f).dp)
            )
        }
    }
}

@Composable
private fun OrderSuccessBody(
    product: ProductEntity,
    quantity: Int,
    isBucketCheckout: Boolean,
    bucketItems: List<Pair<ProductEntity, Int>>?,
    placedOrderCode: String,
    placedOrderSummaryRef: String,
    placedDeliverySummary: String,
    placedPaymentSummary: String,
    computedTotalBif: Double,
    preferredCurrency: String,
    onCopyTracking: () -> Unit
) {
    var popped by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { popped = true }
    val checkScale by animateFloatAsState(
        targetValue = if (popped) 1f else 0.7f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "successScale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .scale(checkScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(colors = listOf(EmeraldContainer, EmeraldPrimary.copy(alpha = 0.2f)))
                )
                .border(2.dp, EmeraldPrimary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Check,
                contentDescription = "Order Confirmed",
                tint = EmeraldDark,
                modifier = Modifier.size(38.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Order Placed Successfully",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
            color = EmeraldPrimary
        )

        if (placedOrderSummaryRef.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmeraldContainer.copy(alpha = 0.6f),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onCopyTracking() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Tracking Ref: $placedOrderCode • $placedOrderSummaryRef",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Tracking", tint = EmeraldDark, modifier = Modifier.size(13.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Itemized Receipt Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isBucketCheckout && !bucketItems.isNullOrEmpty()) {
                    Text(
                        text = "Shopping Bucket (${bucketItems.sumOf { it.second }} items)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    bucketItems.forEach { (itemProd, itemQty) ->
                        Text(
                            text = "• $itemQty × ${itemProd.title} (${CurrencyFormatter.formatPrice(itemProd.price * itemQty, preferredCurrency, itemProd.currency)})",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProductMiniThumb(imageUrl = product.imageUrls.firstOrNull(), title = product.title, sizeDp = 44)
                        Column {
                            Text(product.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Seller: ${product.sellerName} • Qty: $quantity", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ReceiptLine(label = "Delivery", value = placedDeliverySummary)
                ReceiptLine(label = "Payment", value = placedPaymentSummary)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total Paid / Due:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        text = CurrencyFormatter.formatPrice(computedTotalBif, preferredCurrency, "BIF"),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = EmeraldPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Live Next Steps Preview
        Surface(
            color = EmeraldContainer.copy(alpha = 0.4f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "What happens next",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldDark
                )
                Text(
                    text = if (isBucketCheckout) {
                        "Your bucket orders have been saved and synced. Sellers will confirm stock & dispatch time in My Orders."
                    } else {
                        "Your order has been sent to ${product.sellerName}. Track live delivery updates in My Orders or chat directly."
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReceiptLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label:",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
