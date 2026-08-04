package com.example.ui.screens.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@Composable
fun AccountTypeScreen(
    selectedType: String,
    onTypeSelected: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var accountType by remember { mutableStateOf(selectedType) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmeraldDark)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Column {
                TextButton(onClick = onBack, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("← Back", color = EmeraldLight)
                }

                Text(
                    text = "Select Account Type",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Choose how you want to use Yaga Isoko. You can update this later in Profile settings.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
            }

            // Options Cards
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Personal Account Card
                Card(
                    onClick = { accountType = "PERSONAL" },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (accountType == "PERSONAL") Color(0xFF0F3A34) else Color(0xFF0F2623)
                    ),
                    border = BorderStroke(
                        width = if (accountType == "PERSONAL") 2.dp else 1.dp,
                        color = if (accountType == "PERSONAL") EmeraldLight else Color.White.copy(0.15f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("select_personal_account")
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldPrimary,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = Color.White)
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Personal Account",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "1-on-1 chat, friend requests, browsing Isoko marketplace, and sharing personal status updates.",
                                color = Color.White.copy(0.7f),
                                fontSize = 13.sp
                            )
                        }

                        if (accountType == "PERSONAL") {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldLight, modifier = Modifier.size(24.dp))
                        }
                    }
                }

                // Business Account Card
                Card(
                    onClick = { accountType = "BUSINESS" },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (accountType == "BUSINESS") Color(0xFF0F3A34) else Color(0xFF0F2623)
                    ),
                    border = BorderStroke(
                        width = if (accountType == "BUSINESS") 2.dp else 1.dp,
                        color = if (accountType == "BUSINESS") GoldAccent else Color.White.copy(0.15f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("select_business_account")
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GoldAccent,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.BusinessCenter, contentDescription = null, tint = Color.Black)
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Business Account",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = GoldAccent.copy(0.2f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "PRO",
                                        color = GoldAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Marketplace seller profile, listing catalog, business hours, store location, and customer inquiries.",
                                color = Color.White.copy(0.7f),
                                fontSize = 13.sp
                            )
                        }

                        if (accountType == "BUSINESS") {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }

            // Continue Button
            Button(
                onClick = {
                    onTypeSelected(accountType)
                    onNext()
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (accountType == "BUSINESS") GoldAccent else EmeraldPrimary,
                    contentColor = if (accountType == "BUSINESS") Color.Black else Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("confirm_account_type_button")
            ) {
                Text(
                    text = "Continue with ${if (accountType == "BUSINESS") "Business" else "Personal"} Profile",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        }
    }
}
