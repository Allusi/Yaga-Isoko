package com.example.ui.screens.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.OrderEntity
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderHandlingScreen(
    order: OrderEntity,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Order Handling") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary, titleContentColor = Color.White, navigationIconContentColor = Color.White)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Order #${order.orderId.takeLast(6)}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Product: ${order.productTitle}")
                        Text("Price: ${order.productPrice.toInt()} F")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Current Status: ", fontWeight = FontWeight.Bold)
                        Text(order.status, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Progress Bar
            item {
                Text("Order Progress", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(16.dp))
                
                val steps = listOf("Order Placed", "Processing", "Shipped", "Delivered")
                val statusMap = mapOf(
                    "PENDING" to 0,
                    "CONFIRMED" to 1,
                    "SHIPPED" to 2,
                    "DELIVERED" to 3
                )
                val currentIndex = statusMap[order.status] ?: 0
                
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Horizontal line with dots
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        // Background Line
                        Divider(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                            thickness = 2.dp,
                            color = Color.LightGray
                        )
                        // Active Line
                        Divider(
                            modifier = Modifier
                                .fillMaxWidth(fraction = (currentIndex.toFloat() / (steps.size - 1)).coerceAtLeast(0.01f))
                                .padding(horizontal = 24.dp),
                            thickness = 2.dp,
                            color = EmeraldPrimary
                        )
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            steps.forEachIndexed { index, _ ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (index <= currentIndex) EmeraldPrimary else Color.White,
                                    border = BorderStroke(2.dp, if (index <= currentIndex) EmeraldPrimary else Color.LightGray),
                                    modifier = Modifier.size(16.dp)
                                ) {}
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        steps.forEachIndexed { index, label ->
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = if (index == currentIndex) FontWeight.Bold else FontWeight.Normal,
                                color = if (index <= currentIndex) EmeraldPrimary else Color.Gray,
                                modifier = Modifier.width(60.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Update History", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            
            // Vertical timeline
            val stepsDisplay = listOf("Order Placed", "Processing", "Shipped", "Delivered")
            val statusMap = mapOf("PENDING" to 0, "CONFIRMED" to 1, "SHIPPED" to 2, "DELIVERED" to 3)
            val currentIdx = statusMap[order.status] ?: 0
            
            items(stepsDisplay.size) { index ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (index <= currentIdx) Icons.Default.CheckCircle else Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (index <= currentIdx) EmeraldPrimary else Color.Gray,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stepsDisplay[index], color = if (index <= currentIdx) Color.Black else Color.Gray)
                }
                if (index < stepsDisplay.size - 1) {
                    Box(modifier = Modifier.padding(start = 11.dp, top = 4.dp, bottom = 4.dp).width(2.dp).height(20.dp).background(if (index < currentIdx) EmeraldPrimary else Color.Gray))
                }
            }
        }
    }
}
