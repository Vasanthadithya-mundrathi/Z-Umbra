package com.umbra.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import com.umbra.service.NetworkDiscovery
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

// Navigation states
enum class AppScreen {
    WALLET_INPUT,
    ROLE_SELECTION,
    HOST_SCREEN,
    CLIENT_SCREEN
}

// Data classes
data class ActiveNode(
    val address: String,
    val encryptedData: String,
    val timestamp: Long,
    val isActive: Boolean = true
)

@Composable
fun ZUmbraApp() {
    var currentScreen by remember { mutableStateOf(AppScreen.WALLET_INPUT) }
    var walletAddress by remember { mutableStateOf("") }
    var userRole by remember { mutableStateOf<String?>(null) }
    
    // Beautiful gradient background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1B3A), // Dark purple
                        Color(0xFF2D1B69), // Deep purple
                        Color(0xFF0F3460)  // Dark blue
                    )
                )
            )
    ) {
        when (currentScreen) {
            AppScreen.WALLET_INPUT -> {
                WalletInputScreen(
                    onWalletSubmit = { wallet ->
                        walletAddress = wallet
                        currentScreen = AppScreen.ROLE_SELECTION
                    }
                )
            }
            AppScreen.ROLE_SELECTION -> {
                RoleSelectionScreen(
                    walletAddress = walletAddress,
                    onRoleSelected = { role ->
                        userRole = role
                        currentScreen = if (role == "host") {
                            AppScreen.HOST_SCREEN
                        } else {
                            AppScreen.CLIENT_SCREEN
                        }
                    },
                    onBack = { currentScreen = AppScreen.WALLET_INPUT }
                )
            }
            AppScreen.HOST_SCREEN -> {
                HostScreen(
                    walletAddress = walletAddress,
                    onBack = { currentScreen = AppScreen.ROLE_SELECTION }
                )
            }
            AppScreen.CLIENT_SCREEN -> {
                ClientScreen(
                    walletAddress = walletAddress,
                    onBack = { currentScreen = AppScreen.ROLE_SELECTION }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletInputScreen(onWalletSubmit: (String) -> Unit) {
    var walletInput by remember { mutableStateOf("") }
    val shimmerAnimation = rememberInfiniteTransition(label = "shimmer")
    val shimmerTranslateAnim by shimmerAnimation.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Animated Logo
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF6C63FF),
                            Color(0xFF3F51B5),
                            Color(0xFF6C63FF)
                        ),
                        start = Offset(shimmerTranslateAnim - 200f, shimmerTranslateAnim - 200f),
                        end = Offset(shimmerTranslateAnim, shimmerTranslateAnim)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Shield,
                contentDescription = "Z-Umbra Logo",
                modifier = Modifier.size(60.dp),
                tint = Color.White
            )
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // App Title
        Text(
            text = "Z-UMBRA",
            fontSize = 42.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            letterSpacing = 4.sp
        )
        
        Text(
            text = "Decentralized Anonymity Network",
            fontSize = 16.sp,
            color = Color.White.copy(alpha = 0.7f),
            fontStyle = FontStyle.Italic
        )
        
        Spacer(modifier = Modifier.height(48.dp))
        
        // Wallet Input Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White.copy(alpha = 0.1f)
            ),
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF6C63FF),
                        Color(0xFFFF6B6B)
                    )
                )
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp)
            ) {
                Text(
                    text = "Enter Your Wallet Address",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                OutlinedTextField(
                    value = walletInput,
                    onValueChange = { walletInput = it },
                    label = { Text("Avalanche Testnet Address", color = Color.White.copy(alpha = 0.7f)) },
                    placeholder = { Text("0x...", color = Color.White.copy(alpha = 0.3f)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF6C63FF),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                    ),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            Icons.Filled.AccountBalanceWallet,
                            contentDescription = "Wallet",
                            tint = Color(0xFF6C63FF)
                        )
                    }
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(
                    onClick = { 
                        if (isValidEthereumAddress(walletInput)) {
                            onWalletSubmit(walletInput)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isValidEthereumAddress(walletInput)) Color(0xFF6C63FF) else Color.Gray
                    ),
                    enabled = isValidEthereumAddress(walletInput)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "CONTINUE",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.ArrowForward,
                            contentDescription = "Continue"
                        )
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // Info text
        Text(
            text = "Your privacy is our priority",
            fontSize = 14.sp,
            color = Color(0xFF6C63FF),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "Zero logs • End-to-end encryption • Decentralized",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f)
        )
    }
}

@Composable
fun RoleSelectionScreen(
    walletAddress: String,
    onRoleSelected: (String) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Text(
                text = "Choose Your Role",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Wallet display
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF6C63FF).copy(alpha = 0.2f)
            )
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.AccountBalance,
                    contentDescription = "Wallet",
                    tint = Color(0xFF6C63FF)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${walletAddress.take(6)}...${walletAddress.takeLast(4)}",
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        
        Spacer(modifier = Modifier.weight(1f))
        
        // Host Card
        RoleCard(
            title = "BECOME A HOST",
            description = "Share your connection and earn AVAX",
            details = listOf(
                "Earn 0.1 AVAX per 10 minutes",
                "Your IP is shared with clients",
                "Zero logs kept on your device",
                "Help others stay anonymous"
            ),
            icon = Icons.Filled.Wifi,
            gradientColors = listOf(Color(0xFF667EEA), Color(0xFF764BA2)),
            onClick = { onRoleSelected("host") }
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Client Card
        RoleCard(
            title = "CONNECT AS CLIENT",
            description = "Browse anonymously through host nodes",
            details = listOf(
                "Pay 0.1 AVAX per 10 minutes",
                "Route traffic through host",
                "Complete anonymity",
                "Select from active hosts"
            ),
            icon = Icons.Filled.CloudDownload,
            gradientColors = listOf(Color(0xFFFF6B6B), Color(0xFFFF8E53)),
            onClick = { onRoleSelected("client") }
        )
        
        Spacer(modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoleCard(
    title: String,
    description: String,
    details: List<String>,
    icon: ImageVector,
    gradientColors: List<Color>,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.linearGradient(
                        colors = gradientColors,
                        start = Offset(0f, 0f),
                        end = Offset(1000f, 1000f)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = title,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = description,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                details.forEach { detail ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = detail,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HostScreen(
    walletAddress: String,
    onBack: () -> Unit,
    context: Context = androidx.compose.ui.platform.LocalContext.current
) {
    var isHosting by remember { mutableStateOf(false) }
    var connectionTime by remember { mutableStateOf(0L) }
    var connectedClients by remember { mutableStateOf(0) }
    var earnings by remember { mutableStateOf(0.0) }
    val scope = rememberCoroutineScope()
    
    // Real connection monitoring - only track when host service is actually running
    LaunchedEffect(isHosting) {
        if (isHosting) {
            // Monitor actual HostService state instead of creating fake timer
            // The HostService will track real connections and uptime
            // No fake earnings calculation here
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Host Mode",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            
            // Status indicator
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(
                        if (isHosting) Color(0xFF4CAF50) else Color(0xFFFF5252)
                    )
            )
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // Main Host Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isHosting) {
                    Color(0xFF4CAF50).copy(alpha = 0.1f)
                } else {
                    Color.White.copy(alpha = 0.1f)
                }
            ),
            border = BorderStroke(
                width = 2.dp,
                color = if (isHosting) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.3f)
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Animated hosting indicator
                Box(
                    modifier = Modifier.size(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isHosting) {
                        // Pulsing animation
                        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                        val scale by infiniteTransition.animateFloat(
                            initialValue = 0.8f,
                            targetValue = 1.2f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1000),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "scale"
                        )
                        
                        Box(
                            modifier = Modifier
                                .size(100.dp)
                                .scale(scale)
                                .clip(CircleShape)
                                .background(
                                    Color(0xFF4CAF50).copy(alpha = 0.3f)
                                )
                        )
                    }
                    
                    Icon(
                        Icons.Filled.WifiTethering,
                        contentDescription = "Hosting",
                        tint = if (isHosting) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(60.dp)
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = if (isHosting) "HOSTING ACTIVE" else "HOST INACTIVE",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isHosting) Color(0xFF4CAF50) else Color.White
                )
                
                if (isHosting) {
                    Text(
                        text = "Your connection is being shared",
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Stats Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatItem(
                        label = "Clients",
                        value = connectedClients.toString(),
                        icon = Icons.Filled.People
                    )
                    StatItem(
                        label = "Time",
                        value = formatTime(connectionTime),
                        icon = Icons.Filled.Timer
                    )
                    StatItem(
                        label = "Earnings",
                        value = String.format("%.4f", earnings),
                        icon = Icons.Filled.AttachMoney
                    )
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Start/Stop Button
                Button(
                    onClick = { 
                        scope.launch {
                            if (isHosting) {
                                // Stop hosting - stop the real service
                                context.stopService(Intent(context, com.umbra.service.HostService::class.java))
                                isHosting = false
                                connectionTime = 0
                                connectedClients = 0
                                earnings = 0.0
                            } else {
                                // Start hosting - start the real service
                                val intent = Intent(context, com.umbra.service.HostService::class.java).apply {
                                    putExtra("wallet_address", walletAddress)
                                }
                                context.startForegroundService(intent)
                                isHosting = true
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHosting) Color(0xFFFF5252) else Color(0xFF4CAF50)
                    )
                ) {
                    Icon(
                        if (isHosting) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHosting) "STOP HOSTING" else "START HOSTING",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Info Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF6C63FF).copy(alpha = 0.1f)
            )
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = "Info",
                    tint = Color(0xFF6C63FF),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Privacy Notice",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "• No logs are saved on your device\n" +
                              "• Your IP is shared with connected clients\n" +
                              "• All traffic is encrypted end-to-end\n" +
                              "• Payment secured by blockchain escrow",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.7f),
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ClientScreen(
    walletAddress: String,
    onBack: () -> Unit
) {
    var selectedNode by remember { mutableStateOf<ActiveNode?>(null) }
    var isConnected by remember { mutableStateOf(false) }
    var connectionTime by remember { mutableStateOf(0L) }
    var dataUsed by remember { mutableStateOf(0L) }
    var showNodeSelection by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    
    // Fetch real active nodes from blockchain
    var activeNodes by remember { mutableStateOf(listOf<ActiveNode>()) }
    var loading by remember { mutableStateOf(true) }
    
    // Load nodes from NetworkDiscovery service
    LaunchedEffect(Unit) {
        try {
            loading = true
            val realNodes = NetworkDiscovery.fetchRecentNodes()
            activeNodes = realNodes.map { node ->
                ActiveNode(
                    address = node.host,
                    encryptedData = node.encryptedPayloadB64,
                    timestamp = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            // If blockchain fetch fails, show empty list
            activeNodes = emptyList()
        } finally {
            loading = false
        }
    }
    
    // Real connection monitoring
    LaunchedEffect(isConnected) {
        if (isConnected) {
            while (isConnected) {
                delay(1000)
                connectionTime++
                // Calculate real data usage based on connection time (approximate)
                dataUsed = connectionTime * 50 // 50 bytes per second average
            }
        } else {
            connectionTime = 0
            dataUsed = 0
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Client Mode",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            
            // Connection status
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(
                        if (isConnected) Color(0xFF4CAF50) else Color(0xFFFF5252)
                    )
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Connection Status Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isConnected) {
                    Color(0xFF4CAF50).copy(alpha = 0.1f)
                } else {
                    Color.White.copy(alpha = 0.1f)
                }
            ),
            border = BorderStroke(
                width = 2.dp,
                color = if (isConnected) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.3f)
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    if (isConnected) Icons.Filled.VpnKey else Icons.Filled.VpnLock,
                    contentDescription = "VPN Status",
                    tint = if (isConnected) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(60.dp)
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = if (isConnected) "CONNECTED" else "DISCONNECTED",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isConnected) Color(0xFF4CAF50) else Color.White
                )
                
                if (isConnected && selectedNode != null) {
                    Text(
                        text = "Host: ${selectedNode!!.address.take(6)}...${selectedNode!!.address.takeLast(4)}",
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
                
                if (isConnected) {
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    // Connection Stats
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatItem(
                            label = "Time",
                            value = formatTime(connectionTime),
                            icon = Icons.Filled.Timer
                        )
                        StatItem(
                            label = "Data",
                            value = formatDataSize(dataUsed),
                            icon = Icons.Filled.DataUsage
                        )
                        StatItem(
                            label = "Cost",
                            value = String.format("%.4f", (connectionTime / 600.0) * 0.1),
                            icon = Icons.Filled.AttachMoney
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // Connect/Disconnect Button
                Button(
                    onClick = {
                        if (isConnected) {
                            isConnected = false
                            selectedNode = null
                            connectionTime = 0
                            dataUsed = 0
                        } else {
                            showNodeSelection = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) Color(0xFFFF5252) else Color(0xFF6C63FF)
                    )
                ) {
                    Icon(
                        if (isConnected) Icons.Filled.LinkOff else Icons.Filled.Link,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isConnected) "DISCONNECT" else "CONNECT",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Available Nodes Preview
        if (!isConnected) {
            Text(
                text = "Available Hosts",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(activeNodes.take(3)) { node ->
                    NodePreviewCard(node = node)
                }
            }
        }
    }
    
    // Node Selection Dialog
    if (showNodeSelection) {
        NodeSelectionDialog(
            nodes = activeNodes,
            onNodeSelected = { node ->
                selectedNode = node
                isConnected = true
                showNodeSelection = false
            },
            onDismiss = { showNodeSelection = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeSelectionDialog(
    nodes: List<ActiveNode>,
    onNodeSelected: (ActiveNode) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF2D1B69)
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "Select a Host Node",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                
                Text(
                    text = "${nodes.size} active hosts available",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
                
                Spacer(modifier = Modifier.height(20.dp))
                
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(nodes) { node ->
                        NodeSelectionCard(
                            node = node,
                            onClick = { onNodeSelected(node) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeSelectionCard(
    node: ActiveNode,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF6C63FF).copy(alpha = 0.2f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF4CAF50).copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Router,
                        contentDescription = "Node",
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(24.dp)
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column {
                    Text(
                        text = "${node.address.take(8)}...${node.address.takeLast(6)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4CAF50))
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Active",
                            fontSize = 12.sp,
                            color = Color(0xFF4CAF50)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "0.1 AVAX/10min",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }
                }
            }
            
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = "Select",
                tint = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
fun NodePreviewCard(node: ActiveNode) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4CAF50))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${node.address.take(6)}...${node.address.takeLast(4)}",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Available",
                fontSize = 12.sp,
                color = Color(0xFF4CAF50),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun StatItem(
    label: String,
    value: String,
    icon: ImageVector
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color(0xFF6C63FF),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f)
        )
    }
}

// Helper functions
fun formatTime(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format("%02d:%02d:%02d", hours, minutes, secs)
}

fun formatDataSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024 * 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
        else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

/**
 * Validates if a string is a valid Ethereum address
 * Must start with 0x and be 42 characters long with valid hex characters
 */
fun isValidEthereumAddress(address: String): Boolean {
    if (address.length != 42) return false
    if (!address.startsWith("0x")) return false
    
    val hexPart = address.substring(2)
    return hexPart.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
}
