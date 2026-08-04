package com.example.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.entity.UserEntity
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    user: UserEntity?,
    onSwitchAccountType: (String) -> Unit,
    onTogglePrivacy: (String) -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSellerDashboard: () -> Unit,
    onOpenMarketplaceListings: () -> Unit,
    onOpenMyOrders: () -> Unit,
    onResetOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showQrDialog by remember { mutableStateOf(false) }
    var showCreateShopPrompt by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Account Profile", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = LightGreenPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Header Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(
                            shape = CircleShape,
                            color = GoldAccent,
                            modifier = Modifier.size(84.dp)
                        ) {
                            if (!user?.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(user.avatarUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Profile Picture",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = user?.name?.take(1)?.uppercase() ?: "A",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 32.sp
                                    )
                                }
                            }
                        }

                        // Edit Badge
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(LightGreenPrimary)
                                .clickable { onOpenEditProfile() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = (user?.name ?: "").ifEmpty { "User" },
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    if (!user?.email.isNullOrBlank()) {
                        Text(
                            text = user?.email ?: "",
                            color = Color.White.copy(0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "${(user?.phone ?: "").ifEmpty { "+257 79 123 456" }} • ${(user?.location ?: "").ifEmpty { "Bujumbura, Burundi" }}",
                        color = EmeraldLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = (user?.bio ?: "").ifEmpty { "Using Yaga Isoko Burundi" },
                        color = Color.White.copy(0.85f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = GoldAccent.copy(0.2f),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "VERIFIED ${user?.accountType ?: "PERSONAL"} ACCOUNT",
                                    color = GoldAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Main Header Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenEditProfile,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LightGreenPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("header_edit_profile_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit Profile", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = { showQrDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.6f)),
                            modifier = Modifier.testTag("header_qr_code_btn")
                        ) {
                            Icon(Icons.Default.QrCode, contentDescription = "QR Code", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Menu Options Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Settings Shortcut
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSettings() }
                            .testTag("profile_settings_shortcut"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LightGreenPrimary.copy(alpha = 0.15f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Settings, contentDescription = null, tint = LightGreenPrimary)
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("Settings & Preferences", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Account, notifications, currency & region", fontSize = 12.sp, color = TextSecondaryLight)
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondaryLight)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    // My Listings Shortcut
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMarketplaceListings() }
                            .testTag("profile_listings_shortcut"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GoldAccent.copy(alpha = 0.15f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent)
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("Isoko Marketplace Listings", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("View products posted in Burundi catalog", fontSize = 12.sp, color = TextSecondaryLight)
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondaryLight)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    // My Orders Shortcut
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMyOrders() }
                            .testTag("profile_orders_shortcut"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldPrimary.copy(alpha = 0.15f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.LocalShipping, contentDescription = null, tint = EmeraldPrimary)
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("My Orders & Reviews", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Track your purchases and leave reviews", fontSize = 12.sp, color = TextSecondaryLight)
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondaryLight)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Account Type Switch Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Account Mode", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Switch between personal usage and business catalog mode.",
                        fontSize = 12.sp,
                        color = TextSecondaryLight
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isPersonal = user?.accountType == "PERSONAL"
                        FilterChip(
                            selected = isPersonal,
                            onClick = { onSwitchAccountType("PERSONAL") },
                            label = { Text("Personal Profile") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_personal_profile_chip")
                        )

                        val isBusiness = user?.accountType == "BUSINESS"
                        FilterChip(
                            selected = isBusiness,
                            onClick = {
                                onSwitchAccountType("BUSINESS")
                                if (user?.businessName.isNullOrBlank()) {
                                    showCreateShopPrompt = true
                                }
                            },
                            label = { Text("Business Profile") },
                            leadingIcon = { Icon(Icons.Default.BusinessCenter, contentDescription = null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_business_profile_chip")
                        )
                    }
                }
            }

            if (user?.accountType == "BUSINESS") {
                Spacer(modifier = Modifier.height(16.dp))

                // Business Details Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Business Store Information", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GoldAccent)
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldAccent)
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        ProfileDetailRow(label = "STORE NAME", value = user.businessName.ifBlank { "Bujumbura Tech Hub Store" })
                        ProfileDetailRow(label = "CATEGORY", value = user.businessCategory.ifBlank { "Electronics & Gadgets" })
                        ProfileDetailRow(label = "ADDRESS", value = user.businessAddress.ifBlank { "Avenue de l'Indépendance, Bujumbura" })
                        ProfileDetailRow(label = "BUSINESS HOURS", value = user.businessHours.ifBlank { "Mon - Sat: 8:00 AM - 7:00 PM" })

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                if (user?.businessName.isNullOrBlank()) {
                                    showCreateShopPrompt = true
                                } else {
                                    onOpenSellerDashboard()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Seller Dashboard", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Privacy & Security Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Privacy & Security Quick Toggles", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Online Presence", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Show when you are active on Yaga chat", fontSize = 12.sp, color = TextSecondaryLight)
                        }
                        Switch(
                            checked = user?.onlinePresence == true,
                            onCheckedChange = { onTogglePrivacy("ONLINE") },
                            modifier = Modifier.testTag("toggle_online_presence_switch")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto Contact Syncing", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Sync phone contacts to find friends automatically", fontSize = 12.sp, color = TextSecondaryLight)
                        }
                        Switch(
                            checked = user?.allowContactSync == true,
                            onCheckedChange = { onTogglePrivacy("CONTACTS") }
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Read Receipts (Blue Ticks)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Send and receive read status for chat messages", fontSize = 12.sp, color = TextSecondaryLight)
                        }
                        Switch(
                            checked = user?.allowReadReceipts == true,
                            onCheckedChange = { onTogglePrivacy("RECEIPTS") }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Onboarding Reset / Logout Button
            OutlinedButton(
                onClick = onResetOnboarding,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reset_onboarding_button")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Re-run Onboarding Flow / Log Out", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }

    // QR Code Modal Dialog
    if (showQrDialog) {
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = {
                Text(
                    text = "${user?.name ?: "Yaga"} Profile QR Code",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Scan to connect on Yaga chat or view Isoko listings", fontSize = 12.sp, color = TextSecondaryLight)
                    Spacer(modifier = Modifier.height(16.dp))

                    // QR Visual Representation
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(2.dp, LightGreenPrimary),
                        modifier = Modifier
                            .size(180.dp)
                            .padding(8.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = "QR Code",
                                tint = EmeraldDark,
                                modifier = Modifier.fillMaxSize(0.9f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "yaga.bi/user/${user?.userId ?: "101"}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = LightGreenPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        Toast.makeText(context, "Profile link copied to clipboard!", Toast.LENGTH_SHORT).show()
                        showQrDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LightGreenPrimary)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Link")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQrDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showCreateShopPrompt) {
        AlertDialog(
            onDismissRequest = { showCreateShopPrompt = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Create Business Shop",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "You haven't set up your business details yet. To list products in the marketplace and manage orders, please configure your shop name, category, and address for business purposes.",
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateShopPrompt = false
                        onOpenEditProfile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create Shop Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateShopPrompt = false }) {
                    Text("Maybe Later")
                }
            }
        )
    }
}

@Composable
fun ProfileDetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondaryLight)
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
