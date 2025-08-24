package com.umbra.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import com.umbra.service.HostService
import com.umbra.service.ClientService
import com.umbra.service.NetworkDiscovery
import com.umbra.service.EnhancedClientService
import com.umbra.service.DemoHostDiscovery
import com.umbra.net.IPChecker
import com.umbra.blockchain.BlockchainTransactionManager
import java.math.BigInteger
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

// Navigation states
enum class Screen {
    WALLET_INPUT,
    HOME,
    ROLE_SELECTION,
    HOST_SCREEN,
    CLIENT_SCREEN,
    TRANSACTION_HISTORY,
    SETTINGS,
    ABOUT
}

// Data classes
data class Transaction(
    val id: String = UUID.randomUUID().toString(),
    val type: TransactionType,
    val amount: Double,
    val address: String,
    val timestamp: Long = System.currentTimeMillis(),
    val txHash: String? = null, // Real blockchain transaction hash when available
    val status: TransactionStatus = TransactionStatus.PENDING
)

enum class TransactionType { EARNED, PAID, REFUND }
enum class TransactionStatus { PENDING, CONFIRMED, FAILED }

data class Settings(
    var autoConnect: Boolean = false,
    var notifications: Boolean = true,
    var darkMode: Boolean = true,
    var debugMode: Boolean = false,
    var maxConnections: Int = 5,
    var connectionTimeout: Int = 30,
    var vpnMode: Boolean = true,
    var autoReconnect: Boolean = true,
    var saveLogs: Boolean = false,
    var proxyPort: Int = 1080
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedZUmbraApp() {
    var currentScreen by remember { mutableStateOf(Screen.WALLET_INPUT) }
    var walletAddress by remember { mutableStateOf("") }
    var userRole by remember { mutableStateOf<String?>(null) }
    var transactions by remember { mutableStateOf(listOf<Transaction>()) }
    var settings by remember { mutableStateOf(Settings()) }
    var ipInfo by remember { mutableStateOf<IPChecker.IPInfo?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    
    // Permission handling
    val context = LocalContext.current
    var hasPermissions by remember { mutableStateOf(false) }
    
    LaunchedEffect(Unit) {
        hasPermissions = checkPermissions(context)
        
        // Load IP information
        try {
            ipInfo = IPChecker.getIPInfo(context)
        } catch (e: Exception) {
            // Handle IP info loading error silently
        }
    }
    
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            if (currentScreen != Screen.WALLET_INPUT) {
                NavigationDrawerContent(
                    currentScreen = currentScreen,
                    walletAddress = walletAddress,
                    onNavigate = { screen ->
                        currentScreen = screen
                        scope.launch { drawerState.close() }
                    }
                )
            }
        },
        gesturesEnabled = currentScreen != Screen.WALLET_INPUT
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A1B3A),
                            Color(0xFF2D1B69),
                            Color(0xFF0F3460)
                        )
                    )
                )
        ) {
            when (currentScreen) {
                Screen.WALLET_INPUT -> {
                    WalletInputScreen(
                        onWalletSubmit = { wallet ->
                            walletAddress = wallet
                            currentScreen = Screen.HOME
                        }
                    )
                }
                Screen.HOME -> {
                    HomeScreen(
                        walletAddress = walletAddress,
                        transactions = transactions,
                        ipInfo = ipInfo,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onRoleSelect = { currentScreen = Screen.ROLE_SELECTION },
                        onRefreshIP = {
                            scope.launch {
                                try {
                                    ipInfo = IPChecker.getIPInfo(context)
                                } catch (e: Exception) {
                                    // Handle refresh error
                                }
                            }
                        }
                    )
                }
                Screen.ROLE_SELECTION -> {
                    RoleSelectionScreen(
                        walletAddress = walletAddress,
                        onRoleSelected = { role ->
                            userRole = role
                            if (!hasPermissions) {
                                // Request permissions first
                                currentScreen = if (role == "host") {
                                    Screen.HOST_SCREEN
                                } else {
                                    Screen.CLIENT_SCREEN
                                }
                            } else {
                                currentScreen = if (role == "host") {
                                    Screen.HOST_SCREEN
                                } else {
                                    Screen.CLIENT_SCREEN
                                }
                            }
                        },
                        onBack = { currentScreen = Screen.HOME }
                    )
                }
                Screen.HOST_SCREEN -> {
                    EnhancedHostScreen(
                        walletAddress = walletAddress,
                        onBack = { currentScreen = Screen.HOME },
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onTransactionCreated = { tx ->
                            transactions = transactions + tx
                        },
                        settings = settings,
                        context = context
                    )
                }
                Screen.CLIENT_SCREEN -> {
                    EnhancedClientScreen(
                        walletAddress = walletAddress,
                        onBack = { currentScreen = Screen.HOME },
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onTransactionCreated = { tx ->
                            transactions = transactions + tx
                        },
                        settings = settings,
                        context = context
                    )
                }
                Screen.TRANSACTION_HISTORY -> {
                    TransactionHistoryScreen(
                        transactions = transactions,
                        onBack = { currentScreen = Screen.HOME },
                        onMenuClick = { scope.launch { drawerState.open() } }
                    )
                }
                Screen.SETTINGS -> {
                    SettingsScreen(
                        settings = settings,
                        onSettingsChanged = { settings = it },
                        onBack = { currentScreen = Screen.HOME },
                        onMenuClick = { scope.launch { drawerState.open() } }
                    )
                }
                Screen.ABOUT -> {
                    AboutScreen(
                        onBack = { currentScreen = Screen.HOME },
                        onMenuClick = { scope.launch { drawerState.open() } }
                    )
                }
            }
        }
    }
}

@Composable
fun NavigationDrawerContent(
    currentScreen: Screen,
    walletAddress: String,
    onNavigate: (Screen) -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = Color(0xFF1A1B3A)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF6C63FF), Color(0xFF3F51B5))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = "Logo",
                        modifier = Modifier.size(48.dp),
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Z-UMBRA",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        "${walletAddress.take(6)}...${walletAddress.takeLast(4)}",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Navigation Items
            DrawerItem(
                icon = Icons.Filled.Home,
                label = "Home",
                selected = currentScreen == Screen.HOME,
                onClick = { onNavigate(Screen.HOME) }
            )
            
            DrawerItem(
                icon = Icons.Filled.History,
                label = "Transaction History",
                selected = currentScreen == Screen.TRANSACTION_HISTORY,
                onClick = { onNavigate(Screen.TRANSACTION_HISTORY) }
            )
            
            DrawerItem(
                icon = Icons.Filled.Settings,
                label = "Settings",
                selected = currentScreen == Screen.SETTINGS,
                onClick = { onNavigate(Screen.SETTINGS) }
            )
            
            DrawerItem(
                icon = Icons.Filled.Info,
                label = "About",
                selected = currentScreen == Screen.ABOUT,
                onClick = { onNavigate(Screen.ABOUT) }
            )
            
            Spacer(modifier = Modifier.weight(1f))
            
            // Footer
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF6C63FF).copy(alpha = 0.1f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Security,
                        contentDescription = "Secure",
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Secure & Private",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawerItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                Color(0xFF6C63FF).copy(alpha = 0.2f)
            } else {
                Color.Transparent
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) Color(0xFF6C63FF) else Color.White,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                label,
                fontSize = 16.sp,
                color = Color.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
fun HomeScreen(
    walletAddress: String,
    transactions: List<Transaction>,
    ipInfo: IPChecker.IPInfo?,
    onMenuClick: () -> Unit,
    onRoleSelect: () -> Unit,
    onRefreshIP: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        // Top Bar
        TopBar(
            title = "Z-UMBRA",
            onMenuClick = onMenuClick,
            showBack = false
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Stats Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                title = "Total Earned",
                value = String.format("%.4f AVAX", 
                    transactions.filter { it.type == TransactionType.EARNED }.sumOf { it.amount }),
                icon = Icons.Filled.TrendingUp,
                color = Color(0xFF4CAF50)
            )
            
            StatCard(
                modifier = Modifier.weight(1f),
                title = "Total Spent",
                value = String.format("%.4f AVAX",
                    transactions.filter { it.type == TransactionType.PAID }.sumOf { it.amount }),
                icon = Icons.Filled.TrendingDown,
                color = Color(0xFFFF5252)
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Quick Actions
        QuickActionCard(
            title = "Start Session",
            description = "Choose your role to begin",
            icon = Icons.Filled.PlayArrow,
            onClick = onRoleSelect
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // IP Information Card
        IPInfoCard(
            ipInfo = ipInfo,
            onRefresh = onRefreshIP
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Recent Transactions
        if (transactions.isNotEmpty()) {
            Text(
                "Recent Transactions",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(transactions.take(3)) { tx ->
                    TransactionCard(transaction = tx)
                }
            }
        }
    }
}

@Composable
fun TransactionHistoryScreen(
    transactions: List<Transaction>,
    onBack: () -> Unit,
    onMenuClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        TopBar(
            title = "Transaction History",
            onMenuClick = onMenuClick,
            onBack = onBack
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Summary Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SummaryCard(
                modifier = Modifier.weight(1f),
                title = "Total Transactions",
                value = transactions.size.toString(),
                color = Color(0xFF6C63FF)
            )
            
            SummaryCard(
                modifier = Modifier.weight(1f),
                title = "Net Balance",
                value = String.format("%.4f",
                    transactions.filter { it.type == TransactionType.EARNED }.sumOf { it.amount } -
                    transactions.filter { it.type == TransactionType.PAID }.sumOf { it.amount }),
                color = Color(0xFF4CAF50)
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Filter Chips
        var selectedFilter by remember { mutableStateOf<TransactionType?>(null) }
        
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFilter == null,
                onClick = { selectedFilter = null },
                label = { Text("All") }
            )
            FilterChip(
                selected = selectedFilter == TransactionType.EARNED,
                onClick = { selectedFilter = TransactionType.EARNED },
                label = { Text("Earned") }
            )
            FilterChip(
                selected = selectedFilter == TransactionType.PAID,
                onClick = { selectedFilter = TransactionType.PAID },
                label = { Text("Paid") }
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Transaction List
        val filteredTransactions = if (selectedFilter != null) {
            transactions.filter { it.type == selectedFilter }
        } else {
            transactions
        }
        
        if (filteredTransactions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Outlined.Receipt,
                        contentDescription = "No transactions",
                        modifier = Modifier.size(64.dp),
                        tint = Color.White.copy(alpha = 0.3f)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "No transactions yet",
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredTransactions.sortedByDescending { it.timestamp }) { tx ->
                    DetailedTransactionCard(transaction = tx)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: Settings,
    onSettingsChanged: (Settings) -> Unit,
    onBack: () -> Unit,
    onMenuClick: () -> Unit
) {
    val settingsCopy = remember { mutableStateOf(settings) }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        TopBar(
            title = "Settings",
            onMenuClick = onMenuClick,
            onBack = onBack
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Network Settings
            item {
                SettingsSection(title = "Network")
            }
            
            item {
                SettingSwitch(
                    title = "Auto Connect",
                    description = "Automatically connect to best available host",
                    checked = settingsCopy.value.autoConnect,
                    onCheckedChange = {
                        settingsCopy.value = settingsCopy.value.copy(autoConnect = it)
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            item {
                SettingSwitch(
                    title = "VPN Mode",
                    description = "Route all traffic through proxy",
                    checked = settingsCopy.value.vpnMode,
                    onCheckedChange = {
                        settingsCopy.value = settingsCopy.value.copy(vpnMode = it)
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            item {
                SettingSwitch(
                    title = "Auto Reconnect",
                    description = "Reconnect when connection drops",
                    checked = settingsCopy.value.autoReconnect,
                    onCheckedChange = {
                        settingsCopy.value = settingsCopy.value.copy(autoReconnect = it)
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            item {
                SettingSlider(
                    title = "Max Connections",
                    value = settingsCopy.value.maxConnections,
                    range = 1f..10f,
                    onValueChange = {
                        settingsCopy.value = settingsCopy.value.copy(maxConnections = it.toInt())
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            item {
                SettingSlider(
                    title = "Connection Timeout (seconds)",
                    value = settingsCopy.value.connectionTimeout,
                    range = 10f..120f,
                    onValueChange = {
                        settingsCopy.value = settingsCopy.value.copy(connectionTimeout = it.toInt())
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            // Privacy Settings
            item {
                SettingsSection(title = "Privacy")
            }
            
            item {
                SettingSwitch(
                    title = "Notifications",
                    description = "Show connection and transaction notifications",
                    checked = settingsCopy.value.notifications,
                    onCheckedChange = {
                        settingsCopy.value = settingsCopy.value.copy(notifications = it)
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            item {
                SettingSwitch(
                    title = "Save Logs",
                    description = "Keep connection logs (NOT RECOMMENDED)",
                    checked = settingsCopy.value.saveLogs,
                    onCheckedChange = {
                        settingsCopy.value = settingsCopy.value.copy(saveLogs = it)
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            // Developer Settings
            item {
                SettingsSection(title = "Developer")
            }
            
            item {
                SettingSwitch(
                    title = "Debug Mode",
                    description = "Show debug information",
                    checked = settingsCopy.value.debugMode,
                    onCheckedChange = {
                        settingsCopy.value = settingsCopy.value.copy(debugMode = it)
                        onSettingsChanged(settingsCopy.value)
                    }
                )
            }
            
            item {
                SettingInput(
                    title = "Proxy Port",
                    value = settingsCopy.value.proxyPort.toString(),
                    onValueChange = {
                        val port = it.toIntOrNull() ?: 1080
                        if (port in 1024..65535) {
                            settingsCopy.value = settingsCopy.value.copy(proxyPort = port)
                            onSettingsChanged(settingsCopy.value)
                        }
                    }
                )
            }
            
            // Actions
            item {
                Spacer(modifier = Modifier.height(16.dp))
                
                Button(
                    onClick = { /* Clear cache */ },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF5252)
                    )
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear Cache")
                }
            }
            
            item {
                Button(
                    onClick = { /* Reset settings */ },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF757575)
                    )
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset to Defaults")
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onMenuClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        TopBar(
            title = "About",
            onMenuClick = onMenuClick,
            onBack = onBack
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // Logo
        Box(
            modifier = Modifier
                .size(120.dp)
                .align(Alignment.CenterHorizontally)
                .clip(CircleShape)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF6C63FF), Color(0xFF3F51B5))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Shield,
                contentDescription = "Logo",
                modifier = Modifier.size(60.dp),
                tint = Color.White
            )
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Text(
            "Z-UMBRA",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        
        Text(
            "Version 1.0.0",
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // Info Cards
        InfoCard(
            title = "Mission",
            content = "Providing decentralized, ephemeral anonymity through peer-to-peer connections with zero logs and blockchain-secured payments."
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        InfoCard(
            title = "Technology",
            content = "Built with Android Jetpack Compose, WalletConnect v2, Web3j, LocalOnlyHotspot API, SOCKS5 proxy, and AES-256-GCM encryption."
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        InfoCard(
            title = "Privacy Promise",
            content = "Zero logs on host devices. No tracking. No analytics. Your privacy is our priority."
        )
        
        Spacer(modifier = Modifier.weight(1f))
        
        // Footer
        Text(
            "© 2025 Z-Umbra Project",
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.4f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        
        Text(
            "Built for Avalanche Hackathon",
            fontSize = 12.sp,
            color = Color(0xFF6C63FF),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
fun EnhancedHostScreen(
    walletAddress: String,
    onBack: () -> Unit,
    onMenuClick: () -> Unit,
    onTransactionCreated: (Transaction) -> Unit,
    settings: Settings,
    context: Context
) {
    var isHosting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var showWithdrawDialog by remember { mutableStateOf(false) }
    var pendingEarnings by remember { mutableStateOf(0.0) }
    
    // Get real-time state from HostService by monitoring service status
    var hostServiceRunning by remember { mutableStateOf(false) }
    var connectionTime by remember { mutableStateOf(0L) }
    var connectedClients by remember { mutableStateOf(0) }
    var serviceError by remember { mutableStateOf<String?>(null) }
    
    // Monitor service state by checking if HostService is running
    LaunchedEffect(isHosting) {
        if (isHosting) {
            // Monitor the service status and logs
            while (isHosting) {
                delay(2000) // Check every 2 seconds
                
                // Check if service is actually running by looking for the notification
                // In a real implementation, we'd bind to the service properly
                // For now, we'll assume the service state based on our isHosting flag
                hostServiceRunning = isHosting
                
                if (hostServiceRunning) {
                    connectionTime += 2
                    // Note: connectedClients would come from real service stats in production
                }
            }
        } else {
            hostServiceRunning = false
            connectionTime = 0
            connectedClients = 0
            serviceError = null
        }
    }
    
    // Monitor host service state and create earnings transactions
    LaunchedEffect(connectedClients, connectionTime) {
        // Create earnings transaction when session completes (simplified for demo)
        if (!isHosting && connectionTime > 30) { // Only if host ran for more than 30 seconds
            val earnings = calculateEarnings(connectionTime, if (connectedClients > 0) 1 else 0)
            if (earnings > 0) {
                pendingEarnings += earnings
                onTransactionCreated(
                    Transaction(
                        type = TransactionType.EARNED,
                        amount = earnings,
                        address = walletAddress // Host's own address
                    )
                )
            }
        }
    }
    
    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.all { it.value }) {
            // All permissions granted, start hosting
            scope.launch {
                startHostService(context, walletAddress)
                isHosting = true
            }
        }
    }
    
    // Check and request permissions with better error handling
    fun startHosting() {
        val requiredPermissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_WIFI_STATE,
            Manifest.permission.CHANGE_WIFI_STATE
        )
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requiredPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        
        val needsPermission = requiredPermissions.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (needsPermission) {
            serviceError = "Requesting permissions..."
            permissionLauncher.launch(requiredPermissions.toTypedArray())
        } else {
            scope.launch {
                try {
                    serviceError = "Starting host service..."
                    startHostService(context, walletAddress)
                    isHosting = true
                    serviceError = null
                } catch (e: Exception) {
                    serviceError = "Failed to start host: ${e.message}"
                    isHosting = false
                }
            }
        }
    }
    
    // Remove fake timer - earnings calculated based on actual connections
    // Timer for connection duration
    LaunchedEffect(isHosting) {
        if (isHosting) {
            while (isHosting) {
                delay(1000)
                // Removed fake earnings calculation
                // Real earnings only when clients are actually connected
                
                // Create transaction only when clients disconnect (real usage)
                // This will be handled by the service layer
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        TopBar(
            title = "Host Mode",
            onMenuClick = onMenuClick,
            onBack = onBack
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        // Main Host Card with real service state
        HostStatusCard(
            isHosting = hostServiceRunning,
            connectionTime = connectionTime,
            connectedClients = connectedClients,
            earnings = pendingEarnings,
            onToggleHost = {
                if (isHosting) {
                    scope.launch {
                        try {
                            stopHostService(context)
                            isHosting = false
                        } catch (e: Exception) {
                            serviceError = "Failed to stop host: ${e.message}"
                        }
                    }
                } else {
                    startHosting()
                }
            }
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Debug Info (if enabled) with error display
        if (settings.debugMode) {
            DebugInfoCard(
                proxyPort = settings.proxyPort,
                isHosting = hostServiceRunning
            )
        }
        
        // IP Status Card for Demo
        if (hostServiceRunning) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF4CAF50).copy(alpha = 0.1f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.NetworkCheck,
                            contentDescription = "IP Status",
                            tint = Color(0xFF4CAF50)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "IP Status (Check Logcat)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Host IP: 192.168.43.1",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                    Text(
                        "Status: Broadcasting hotspot for clients",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                    Text(
                        "Check logcat for public IP verification",
                        color = Color(0xFF4CAF50),
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic
                    )
                }
            }
        }
        
        // Error display
        serviceError?.let { error ->
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFFF5252).copy(alpha = 0.1f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = "Error",
                        tint = Color(0xFFFF5252)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        error,
                        color = Color.White,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun EnhancedClientScreen(
    walletAddress: String,
    onBack: () -> Unit,
    onMenuClick: () -> Unit,
    onTransactionCreated: (Transaction) -> Unit,
    settings: Settings,
    context: Context
) {
    var selectedHost by remember { mutableStateOf<DemoHostDiscovery.DemoHost?>(null) }
    var isConnected by remember { mutableStateOf(false) }
    var showNodeSelection by remember { mutableStateOf(false) }
    var availableHosts by remember { mutableStateOf(listOf<DemoHostDiscovery.DemoHost>()) }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var connectionTime by remember { mutableStateOf(0L) }
    var connectionStatus by remember { mutableStateOf("Disconnected") }
    var showPayoutButton by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val discovery = remember { DemoHostDiscovery(context) }
    
    // Get real-time state from ClientService by monitoring connection status
    
    // Monitor connection time
    LaunchedEffect(isConnected) {
        if (isConnected) {
            connectionStatus = "Connected"
            while (isConnected) {
                delay(1000)
                connectionTime += 1
            }
        } else {
            connectionStatus = "Disconnected"
            connectionTime = 0
        }
    }
    
    // Scan for real hosts
    LaunchedEffect(Unit) {
        connectionStatus = "Scanning for hosts..."
        try {
            availableHosts = discovery.scanForHosts()
            if (availableHosts.isNotEmpty()) {
                connectionStatus = "${availableHosts.size} hosts found"
                connectionError = null
            } else {
                connectionStatus = "No hosts found - check if host is broadcasting"
            }
        } catch (e: Exception) {
            connectionError = "Scan failed: ${e.message}"
            connectionStatus = "Scan failed"
        }
    }
    
    // Permission launcher for client connections with better error handling
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.all { it.value }) {
            // All permissions granted, start client connection
            selectedHost?.let { host ->
                scope.launch {
                    try {
                        connectionStatus = "Connecting to ${host.ssid}..."
                        // Create a demo node for the client service
                        val demoNode = NetworkDiscovery.Node(
                            host = host.hostAddress,
                            encryptedPayloadB64 = discovery.createConnectionPayload(host),
                            reputationScore = 100,
                            isActive = true,
                            blockNumber = System.currentTimeMillis()
                        )
                        startClientService(context, demoNode, walletAddress)
                        isConnected = true
                        connectionError = null
                        connectionStatus = "Connected to ${host.ssid}"
                    } catch (e: Exception) {
                        connectionError = "Connection failed: ${e.message}"
                        connectionStatus = "Connection failed"
                        isConnected = false
                    }
                }
            }
        } else {
            connectionError = "Network permissions required for connection"
            connectionStatus = "Permission denied"
        }
    }
    
    // 30-second demo timer
    LaunchedEffect(isConnected, connectionTime) {
        // Demo: After 30 seconds, show payout option
        if (isConnected && connectionTime >= 30) {
            showPayoutButton = true
        }
        
        // Create payment transaction when disconnecting
        if (!isConnected && connectionTime > 10 && selectedHost != null) {
            val cost = (connectionTime / 600.0) * 0.1 // 0.1 AVAX per 10 minutes
            if (cost > 0) {
                onTransactionCreated(
                    Transaction(
                        type = TransactionType.PAID,
                        amount = cost,
                        address = selectedHost.hostAddress
                    )
                )
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        TopBar(
            title = "Client Mode",
            onMenuClick = onMenuClick,
            onBack = onBack
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Connection Status Card with real service state
        DemoClientStatusCard(
            isConnected = isConnected,
            selectedHost = selectedHost,
            connectionTime = connectionTime,
            dataUsed = calculateDataUsed(connectionTime),
            showPayoutButton = showPayoutButton,
            onToggleConnection = {
                if (isConnected) {
                    scope.launch {
                        try {
                            connectionStatus = "Disconnecting..."
                            stopClientService(context)
                            isConnected = false
                            selectedHost = null
                            connectionStatus = "Disconnected"
                        } catch (e: Exception) {
                            connectionError = "Failed to disconnect: ${e.message}"
                        }
                    }
                } else {
                    showNodeSelection = true
                    connectionStatus = "Select a host to connect"
                }
            }
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Available Hosts
        if (!isConnected && availableHosts.isNotEmpty()) {
            Text(
                "Available Hosts",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(availableHosts.take(3)) { host ->
                    DemoHostCard(
                        host = host,
                        onClick = {
                            selectedHost = host
                            showNodeSelection = false
                            
                            // Check permissions and connect
                            val requiredPermissions = mutableListOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_WIFI_STATE,
                                Manifest.permission.CHANGE_WIFI_STATE
                            )
                            
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                requiredPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            
                            val needsPermission = requiredPermissions.any {
                                ContextCompat.checkSelfPermission(context, it) != 
                                    PackageManager.PERMISSION_GRANTED
                            }
                            
                            if (needsPermission) {
                                connectionStatus = "Requesting permissions..."
                                permissionLauncher.launch(requiredPermissions.toTypedArray())
                            } else {
                                scope.launch {
                                    try {
                                        connectionStatus = "Connecting to ${host.ssid}..."
                                        // Create a demo node for the client service
                                        val demoNode = NetworkDiscovery.Node(
                                            host = host.hostAddress,
                                            encryptedPayloadB64 = discovery.createConnectionPayload(host),
                                            reputationScore = 100,
                                            isActive = true,
                                            blockNumber = System.currentTimeMillis()
                                        )
                                        startClientService(context, demoNode, walletAddress)
                                        isConnected = true
                                        connectionError = null
                                        connectionStatus = "Connected to ${host.ssid}"
                                    } catch (e: Exception) {
                                        connectionError = "Connection failed: ${e.message}"
                                        connectionStatus = "Connection failed"
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
        
        // IP Status Card for Demo
        if (isConnected) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF2196F3).copy(alpha = 0.1f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.NetworkCheck,
                            contentDescription = "IP Status",
                            tint = Color(0xFF2196F3)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "IP Verification (Check Logcat)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Local IP: 192.168.43.x (on host's hotspot)",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                    Text(
                        "Public IP: Same as host (shared)",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp
                    )
                    Text(
                        "Traffic: Routing through host's connection",
                        color = Color(0xFF4CAF50),
                        fontSize = 12.sp
                    )
                    Text(
                        "Check logcat for IP verification details",
                        color = Color(0xFF2196F3),
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic
                    )
                }
            }
        }
    }
}

// UI Components
@Composable
fun TopBar(
    title: String,
    onMenuClick: () -> Unit,
    showBack: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenuClick) {
                Icon(
                    Icons.Filled.Menu,
                    contentDescription = "Menu",
                    tint = Color.White
                )
            }
            if (showBack && onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
            }
            Text(
                title,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        
        // Network Status Indicator
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(0xFF4CAF50))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    icon: ImageVector,
    color: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.1f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    title,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionCard(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF6C63FF).copy(alpha = 0.2f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF6C63FF).copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    description,
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            Icon(
                Icons.Default.ArrowForward,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionCard(transaction: Transaction) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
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
                        .background(
                            when (transaction.type) {
                                TransactionType.EARNED -> Color(0xFF4CAF50).copy(alpha = 0.2f)
                                TransactionType.PAID -> Color(0xFFFF5252).copy(alpha = 0.2f)
                                TransactionType.REFUND -> Color(0xFFFFA726).copy(alpha = 0.2f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        when (transaction.type) {
                            TransactionType.EARNED -> Icons.Filled.ArrowDownward
                            TransactionType.PAID -> Icons.Filled.ArrowUpward
                            TransactionType.REFUND -> Icons.Filled.Refresh
                        },
                        contentDescription = null,
                        tint = when (transaction.type) {
                            TransactionType.EARNED -> Color(0xFF4CAF50)
                            TransactionType.PAID -> Color(0xFFFF5252)
                            TransactionType.REFUND -> Color(0xFFFFA726)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        when (transaction.type) {
                            TransactionType.EARNED -> "Earned"
                            TransactionType.PAID -> "Paid"
                            TransactionType.REFUND -> "Refund"
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                    Text(
                        "${transaction.address.take(6)}...${transaction.address.takeLast(4)}",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${if (transaction.type == TransactionType.EARNED) "+" else "-"}${
                        String.format("%.4f", transaction.amount)
                    } AVAX",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (transaction.type) {
                        TransactionType.EARNED -> Color(0xFF4CAF50)
                        TransactionType.PAID -> Color(0xFFFF5252)
                        TransactionType.REFUND -> Color(0xFFFFA726)
                    }
                )
                Text(
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(transaction.timestamp)),
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailedTransactionCard(transaction: Transaction) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (transaction.type) {
                            TransactionType.EARNED -> Icons.Filled.ArrowDownward
                            TransactionType.PAID -> Icons.Filled.ArrowUpward
                            TransactionType.REFUND -> Icons.Filled.Refresh
                        },
                        contentDescription = null,
                        tint = when (transaction.type) {
                            TransactionType.EARNED -> Color(0xFF4CAF50)
                            TransactionType.PAID -> Color(0xFFFF5252)
                            TransactionType.REFUND -> Color(0xFFFFA726)
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when (transaction.type) {
                            TransactionType.EARNED -> "Earned from hosting"
                            TransactionType.PAID -> "Paid for connection"
                            TransactionType.REFUND -> "Refund received"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Text(
                    "${if (transaction.type == TransactionType.EARNED) "+" else "-"}${
                        String.format("%.4f", transaction.amount)
                    } AVAX",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (transaction.type) {
                        TransactionType.EARNED -> Color(0xFF4CAF50)
                        TransactionType.PAID -> Color(0xFFFF5252)
                        TransactionType.REFUND -> Color(0xFFFFA726)
                    }
                )
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // Transaction details
            DetailRow("Address", "${transaction.address.take(10)}...${transaction.address.takeLast(8)}")
            DetailRow("TX Hash", transaction.txHash?.let { "${it.take(10)}...${it.takeLast(8)}" } ?: "Pending")
            DetailRow("Time", SimpleDateFormat("MMM dd, yyyy HH:mm:ss", Locale.getDefault())
                .format(Date(transaction.timestamp)))
            DetailRow("Status", transaction.status.name, 
                color = when(transaction.status) {
                    TransactionStatus.CONFIRMED -> Color(0xFF4CAF50)
                    TransactionStatus.PENDING -> Color(0xFFFFA726)
                    TransactionStatus.FAILED -> Color(0xFFFF5252)
                }
            )
        }
    }
}

@Composable
fun DetailRow(label: String, value: String, color: Color = Color.White.copy(alpha = 0.7f)) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.5f)
        )
        Text(
            value,
            fontSize = 12.sp,
            color = color
        )
    }
}

@Composable
fun SummaryCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    color: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.1f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                title,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
fun SettingsSection(title: String) {
    Text(
        title,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF6C63FF)
    )
}

@Composable
fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    description,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF6C63FF),
                    checkedTrackColor = Color(0xFF6C63FF).copy(alpha = 0.5f)
                )
            )
        }
    }
}

@Composable
fun SettingSlider(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                Text(
                    value.toString(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF6C63FF)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Slider(
                value = value.toFloat(),
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF6C63FF),
                    activeTrackColor = Color(0xFF6C63FF)
                )
            )
        }
    }
}

@Composable
fun SettingInput(
    title: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF6C63FF),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                ),
                singleLine = true
            )
        }
    }
}

@Composable
fun InfoCard(
    title: String,
    content: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF6C63FF)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                content,
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.8f),
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
fun HostStatusCard(
    isHosting: Boolean,
    connectionTime: Long,
    connectedClients: Int,
    earnings: Double,
    onToggleHost: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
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
                            .background(Color(0xFF4CAF50).copy(alpha = 0.3f))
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
                EnhancedStatItem(
                    label = "Clients",
                    value = connectedClients.toString(),
                    icon = Icons.Filled.People
                )
                EnhancedStatItem(
                    label = "Time",
                    value = enhancedFormatTime(connectionTime),
                    icon = Icons.Filled.Timer
                )
                EnhancedStatItem(
                    label = "Earnings",
                    value = String.format("%.4f", earnings),
                    icon = Icons.Filled.AttachMoney
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Button(
                onClick = onToggleHost,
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
}

@Composable
fun DemoClientStatusCard(
    isConnected: Boolean,
    selectedHost: DemoHostDiscovery.DemoHost?,
    connectionTime: Long,
    dataUsed: Long,
    showPayoutButton: Boolean,
    onToggleConnection: () -> Unit
) {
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
            
            if (isConnected && selectedHost != null) {
                Text(
                    text = "Host: ${selectedHost.ssid}",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            
            if (isConnected) {
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    EnhancedStatItem(
                        label = "Time",
                        value = enhancedFormatTime(connectionTime),
                        icon = Icons.Filled.Timer
                    )
                    EnhancedStatItem(
                        label = "Data",
                        value = enhancedFormatDataSize(dataUsed),
                        icon = Icons.Filled.DataUsage
                    )
                    EnhancedStatItem(
                        label = "Cost",
                        value = String.format("%.4f", (connectionTime / 600.0) * 0.1),
                        icon = Icons.Filled.AttachMoney
                    )
                }
                
                if (showPayoutButton) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "30-second demo complete! Payment will be sent on disconnect.",
                        fontSize = 12.sp,
                        color = Color(0xFF4CAF50),
                        textAlign = TextAlign.Center
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Button(
                onClick = onToggleConnection,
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
}

@Composable
fun ClientStatusCard(
    isConnected: Boolean,
    selectedNode: NetworkDiscovery.Node?,
    connectionTime: Long,
    dataUsed: Long,
    onToggleConnection: () -> Unit
) {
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
                    text = "Host: ${selectedNode.host.take(6)}...${selectedNode.host.takeLast(4)}",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            
            if (isConnected) {
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    EnhancedStatItem(
                        label = "Time",
                        value = enhancedFormatTime(connectionTime),
                        icon = Icons.Filled.Timer
                    )
                    EnhancedStatItem(
                        label = "Data",
                        value = enhancedFormatDataSize(dataUsed),
                        icon = Icons.Filled.DataUsage
                    )
                    EnhancedStatItem(
                        label = "Cost",
                        value = String.format("%.4f", (connectionTime / 600.0) * 0.1),
                        icon = Icons.Filled.AttachMoney
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Button(
                onClick = onToggleConnection,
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
}

@Composable
fun DemoHostCard(
    host: DemoHostDiscovery.DemoHost,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.WifiTethering,
                contentDescription = "Host",
                tint = Color(0xFF4CAF50),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = host.ssid,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Signal: ${host.signalStrength}%",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Available",
                    fontSize = 12.sp,
                    color = Color(0xFF4CAF50),
                    fontWeight = FontWeight.Medium
                )
                if (host.isDemo) {
                    Text(
                        text = "Demo",
                        fontSize = 10.sp,
                        color = Color(0xFFFFA726)
                    )
                }
            }
        }
    }
}

@Composable
fun NodePreviewCard(
    nodeAddress: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        ),
        onClick = onClick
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
                text = "${nodeAddress.take(6)}...${nodeAddress.takeLast(4)}",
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
fun DebugInfoCard(
    proxyPort: Int,
    isHosting: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFA726).copy(alpha = 0.1f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                "Debug Information",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFA726)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Proxy Port: $proxyPort",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.7f)
            )
            Text(
                "Hotspot Status: ${if (isHosting) "Active" else "Inactive"}",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.7f)
            )
            Text(
                "IP Address: ${if (isHosting) "192.168.43.1" else "N/A"}",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun EnhancedStatItem(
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
fun checkPermissions(context: Context): Boolean {
    val permissions = listOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_WIFI_STATE,
        Manifest.permission.CHANGE_WIFI_STATE
    )
    
    return permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

suspend fun startHostService(context: Context, walletAddress: String) {
    val intent = Intent(context, HostService::class.java).apply {
        putExtra("wallet_address", walletAddress)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

suspend fun stopHostService(context: Context) {
    context.stopService(Intent(context, HostService::class.java))
}

suspend fun stopClientService(context: Context) {
    context.stopService(Intent(context, ClientService::class.java))
}

suspend fun startClientService(context: Context, node: NetworkDiscovery.Node, walletAddress: String) {
    try {
        // Use the real encrypted connection data from blockchain
        // The host has already registered real hotspot details on blockchain
        // We need to decrypt the actual SSID and password to connect
        
        val intent = Intent(context, ClientService::class.java).apply {
            // Pass the encrypted payload directly - ClientService will handle decryption
            putExtra(ClientService.EXTRA_PAYLOAD_B64, node.encryptedPayloadB64)
            putExtra("wallet_address", walletAddress)
            putExtra("host_address", node.host)
            putExtra("use_blockchain_data", true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    } catch (e: Exception) {
        throw Exception("Failed to start client connection: ${e.message}")
    }
}

suspend fun startEnhancedClientService(context: Context, node: NetworkDiscovery.Node, walletAddress: String) {
    try {
        // CRITICAL: In production, the decryption key must be obtained through a secure channel
        // (e.g., QR code scan, direct message, or side-band communication)
        // The blockchain only stores the encrypted payload for security reasons
        
        // For now, generate a consistent key based on the wallet address and host
        // In production, this should be replaced with proper key exchange mechanism
        val secureKey = generateClientKey(walletAddress, node.host)
        val encryptedData = node.encryptedPayloadB64
        
        val intent = Intent(context, EnhancedClientService::class.java).apply {
            putExtra(EnhancedClientService.EXTRA_KEY_B64, secureKey)
            putExtra(EnhancedClientService.EXTRA_PAYLOAD_B64, encryptedData)
            putExtra("wallet_address", walletAddress)
            putExtra("host_address", node.host)
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    } catch (e: Exception) {
        throw Exception("Failed to start enhanced client service: ${e.message}")
    }
}

suspend fun stopEnhancedClientService(context: Context) {
    context.stopService(Intent(context, EnhancedClientService::class.java))
}

fun enhancedFormatTime(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format("%02d:%02d:%02d", hours, minutes, secs)
}

fun enhancedFormatDataSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024 * 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
        else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IPInfoCard(
    ipInfo: IPChecker.IPInfo?,
    onRefresh: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF3F51B5).copy(alpha = 0.2f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.NetworkCheck,
                        contentDescription = "Network Info",
                        tint = Color(0xFF3F51B5),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Network Information",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            if (ipInfo != null) {
                // Local IP
                DetailRow(
                    "Local IP",
                    ipInfo.localIP ?: "Not available",
                    Color(0xFF4CAF50)
                )
                
                // WiFi IP  
                if (ipInfo.wifiIP != null) {
                    DetailRow(
                        "WiFi IP",
                        ipInfo.wifiIP,
                        Color(0xFF2196F3)
                    )
                }
                
                // Public IP
                DetailRow(
                    "Public IP",
                    ipInfo.publicIP ?: "Checking...",
                    Color(0xFFFF9800)
                )
                
                // Network Type
                DetailRow(
                    "Network",
                    ipInfo.networkType,
                    Color.White.copy(alpha = 0.8f)
                )
                
                // Connection Status
                DetailRow(
                    "Status",
                    if (ipInfo.isConnected) "Connected" else "Disconnected",
                    if (ipInfo.isConnected) Color(0xFF4CAF50) else Color(0xFFFF5252)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color(0xFF3F51B5),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Loading network information...",
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

// Calculate earnings based on real connection time and client count
fun calculateEarnings(uptime: Long, clientCount: Int): Double {
    return if (clientCount > 0) {
        (uptime / 600.0) * 0.1 * clientCount // 0.1 AVAX per 10 minutes per client
    } else {
        0.0 // No earnings without connected clients
    }
}

// Calculate data usage estimation
fun calculateDataUsed(connectionTime: Long): Long {
    return (connectionTime / 60) * 1024 * 1024 // 1 MB per minute
}

/**
 * Generates a client key for decryption based on wallet address and host
 * SECURITY NOTE: In production, this must be replaced with proper key exchange
 * mechanism (QR code scan, secure messaging, or cryptographic key agreement)
 */
fun generateClientKey(walletAddress: String, hostAddress: String): String {
    // For development/demo purposes only - use deterministic key generation
    // In production, the host would generate a random key and share it securely
    val combined = "$walletAddress:$hostAddress:${System.currentTimeMillis() / 86400000}" // Daily rotation
    return java.util.Base64.getEncoder().encodeToString(
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(combined.toByteArray())
            .take(32) // 32 bytes for AES-256
            .toByteArray()
    )
}
