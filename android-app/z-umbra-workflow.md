# Z-Umbra Project Workflow

## System Architecture and Flow

```mermaid
graph TB
    subgraph "App Initialization"
        Start([App Launch]) --> MainActivity
        MainActivity --> EnhancedUI[EnhancedZUmbraApp]
        EnhancedUI --> WalletInput[Wallet Input Screen]
    end

    subgraph "Wallet Connection"
        WalletInput --> |Enter Wallet| WalletConnect[WalletConnectManager]
        WalletConnect --> |Connect| MetaMask[MetaMask/Wallet]
        MetaMask --> |Approve| WalletSession[Active Session]
        WalletSession --> HomeScreen[Home Screen]
    end

    subgraph "Role Selection"
        HomeScreen --> RoleSelect[Role Selection Screen]
        RoleSelect --> |Choose Host| HostPath[Host Path]
        RoleSelect --> |Choose Client| ClientPath[Client Path]
    end

    subgraph "Host Flow"
        HostPath --> HostScreen[Enhanced Host Screen]
        HostScreen --> |Start| HostService[Host Service]
        
        HostService --> Permissions1[Check Permissions]
        Permissions1 --> |Location/WiFi| HotspotManager
        
        HotspotManager --> CreateHotspot[Create WiFi Hotspot]
        CreateHotspot --> |SSID/Password| HotspotInfo[Hotspot Info]
        
        HotspotInfo --> ProxyServer[Start Proxy Server]
        ProxyServer --> |Port 1080| ProxyRunning[Proxy Running]
        
        HotspotInfo --> Encrypt[Encrypt Connection Details]
        Encrypt --> |AES-256| EncryptedPayload[Encrypted Payload]
        
        EncryptedPayload --> BlockchainReg[Register on Blockchain]
        BlockchainReg --> |Web3j| BlockchainTx[BlockchainTransactionManager]
        BlockchainTx --> |Sign & Send| AvalancheFuji[Avalanche Fuji Testnet]
        AvalancheFuji --> |Transaction Hash| Snowtrace[View on Snowtrace]
        
        ProxyRunning --> Monitor[Monitor Connections]
        Monitor --> |Stats| UpdateUI1[Update Host UI]
    end

    subgraph "Client Flow"
        ClientPath --> ClientScreen[Enhanced Client Screen]
        ClientScreen --> Discovery[Network Discovery]
        
        Discovery --> ScanHosts[Scan Available Hosts]
        ScanHosts --> |Blockchain Query| QueryNodes[Query Registered Nodes]
        QueryNodes --> |Found Hosts| HostList[Display Host List]
        
        HostList --> |Select Host| ClientService[Client Service]
        ClientService --> Permissions2[Check Permissions]
        
        Permissions2 --> DecryptDetails[Decrypt Connection Info]
        DecryptDetails --> |AES-256| ConnectionDetails[SSID/Password/Proxy]
        
        ConnectionDetails --> WiFiConnect[Connect to WiFi]
        WiFiConnect --> |WifiManager| Connected[Connected to Hotspot]
        
        Connected --> ProxyConfig[Configure Proxy]
        ProxyConfig --> |SOCKS5| TrafficRouting[Route Traffic]
        
        Connected --> PaymentEscrow[Send Payment Escrow]
        PaymentEscrow --> BlockchainTx2[BlockchainTransactionManager]
        BlockchainTx2 --> |AVAX Payment| AvalancheFuji2[Avalanche Fuji]
        
        TrafficRouting --> IPCheck[Check IP Address]
        IPCheck --> |Public IP| SharedIP[Share Host's IP]
        
        SharedIP --> Streaming[Payment Streaming]
        Streaming --> |Every Minute| MicroPayments[Send Micro-payments]
        MicroPayments --> UpdateUI2[Update Client UI]
    end

    subgraph "Blockchain Integration"
        AvalancheFuji --> SmartContract[Z-Umbra Smart Contract]
        AvalancheFuji2 --> SmartContract
        
        SmartContract --> RegisterNode[registerNode()]
        SmartContract --> RequestConn[requestConnection()]
        SmartContract --> ProcessPay[processPayment()]
        
        RegisterNode --> NodeRegistry[Node Registry]
        RequestConn --> EscrowLock[Lock Escrow]
        ProcessPay --> PaymentDistribution[Distribute Payments]
    end

    subgraph "Background Services"
        HostService --> WakeLock1[Partial Wake Lock]
        ClientService --> WakeLock2[Partial Wake Lock]
        
        WakeLock1 --> Persistent1[24hr Persistence]
        WakeLock2 --> Persistent2[4hr Persistence]
        
        HostService --> ForegroundNotif1[Foreground Notification]
        ClientService --> ForegroundNotif2[Foreground Notification]
    end

    subgraph "Error Handling"
        HostService --> |Error| ErrorState1[Handle Host Errors]
        ClientService --> |Error| ErrorState2[Handle Client Errors]
        
        ErrorState1 --> Retry1[Retry/Restart Proxy]
        ErrorState2 --> Retry2[Reconnect WiFi]
        
        Retry1 --> |Failed| StopService1[Stop Host Service]
        Retry2 --> |Failed| StopService2[Stop Client Service]
    end

    style Start fill:#4CAF50
    style HostPath fill:#2196F3
    style ClientPath fill:#FF9800
    style AvalancheFuji fill:#E84142
    style AvalancheFuji2 fill:#E84142
    style SmartContract fill:#9C27B0
    style Snowtrace fill:#00BCD4
```

## Component Interaction Flow

```mermaid
sequenceDiagram
    participant User
    participant UI as Enhanced UI
    participant WCM as WalletConnectManager
    participant HS as HostService
    participant CS as ClientService
    participant BTM as BlockchainTxManager
    participant BC as Avalanche Fuji
    participant HM as HotspotManager
    participant Proxy as Local Proxy

    rect rgb(200, 230, 200)
        Note over User, UI: Initialization Phase
        User->>UI: Launch App
        UI->>User: Request Wallet Address
        User->>UI: Enter Wallet
        UI->>WCM: Connect Wallet
        WCM->>UI: Session Active
    end

    alt Host Mode
        rect rgb(200, 200, 230)
            Note over User, Proxy: Host Service Flow
            User->>UI: Select Host Mode
            UI->>HS: Start Host Service
            HS->>HM: Create Hotspot
            HM->>HS: Return SSID/Password
            HS->>Proxy: Start Proxy Server
            Proxy->>HS: Proxy Running
            HS->>BTM: Register Node
            BTM->>BC: Send Transaction
            BC->>BTM: Tx Hash
            BTM->>HS: Registration Complete
            HS->>UI: Update Status
        end
    else Client Mode
        rect rgb(230, 200, 200)
            Note over User, Proxy: Client Service Flow
            User->>UI: Select Client Mode
            UI->>CS: Start Client Service
            CS->>BC: Query Available Nodes
            BC->>CS: Return Node List
            CS->>UI: Display Hosts
            User->>UI: Select Host
            UI->>CS: Connect to Host
            CS->>BTM: Send Payment Escrow
            BTM->>BC: Send Transaction
            BC->>BTM: Tx Hash
            CS->>HM: Connect to WiFi
            HM->>CS: Connected
            CS->>Proxy: Configure Proxy
            CS->>UI: Connection Active
            
            loop Every Minute
                CS->>BTM: Stream Payment
                BTM->>BC: Micro-transaction
            end
        end
    end
```

## State Management Flow

```mermaid
stateDiagram-v2
    [*] --> WalletInput: App Start
    
    WalletInput --> Home: Wallet Entered
    
    Home --> RoleSelection: Start Service
    
    RoleSelection --> HostMode: Select Host
    RoleSelection --> ClientMode: Select Client
    
    state HostMode {
        [*] --> Initializing
        Initializing --> CreatingHotspot: Permissions OK
        CreatingHotspot --> StartingProxy: Hotspot Created
        StartingProxy --> RegisteringNode: Proxy Started
        RegisteringNode --> HostActive: Blockchain Registered
        HostActive --> Monitoring: Running
        
        Monitoring --> HostActive: Update Stats
        HostActive --> [*]: Stop Service
    }
    
    state ClientMode {
        [*] --> Scanning
        Scanning --> HostList: Hosts Found
        HostList --> Connecting: Host Selected
        Connecting --> SendingEscrow: WiFi Connected
        SendingEscrow --> ClientActive: Payment Sent
        ClientActive --> Streaming: Connected
        
        Streaming --> ClientActive: Payment Stream
        ClientActive --> [*]: Disconnect
    }
    
    HostMode --> Home: Back
    ClientMode --> Home: Back
    Home --> Settings: Open Settings
    Settings --> Home: Close Settings
```

## Data Flow Architecture

```mermaid
graph LR
    subgraph "Frontend Layer"
        UI[Compose UI]
        VM[ViewModels]
        State[UI State]
    end
    
    subgraph "Service Layer"
        HS[Host Service]
        CS[Client Service]
        MS[Monitor Service]
    end
    
    subgraph "Network Layer"
        WiFi[WiFi Manager]
        Hotspot[Hotspot Manager]
        Proxy[SOCKS5 Proxy]
        IP[IP Checker]
    end
    
    subgraph "Blockchain Layer"
        Web3j[Web3j Client]
        BTM[Blockchain Tx Manager]
        WCM[WalletConnect Manager]
        Contract[Smart Contract]
    end
    
    subgraph "Security Layer"
        Crypto[AES-256 Encryption]
        Keys[Key Management]
        Auth[Authentication]
    end
    
    subgraph "Storage"
        Prefs[SharedPreferences]
        Memory[In-Memory State]
    end
    
    UI <--> VM
    VM <--> State
    State <--> HS
    State <--> CS
    
    HS <--> Hotspot
    HS <--> Proxy
    HS <--> BTM
    
    CS <--> WiFi
    CS <--> IP
    CS <--> BTM
    
    BTM <--> Web3j
    BTM <--> WCM
    Web3j <--> Contract
    
    HS <--> Crypto
    CS <--> Crypto
    
    VM <--> Prefs
    State <--> Memory
    
    style UI fill:#4CAF50
    style Contract fill:#E84142
    style Crypto fill:#FF9800
```

## Key Issues Identified

### UI Issues
1. **Navigation State Management**: The app uses multiple state variables that may not sync properly
2. **Service Binding**: UI doesn't properly bind to services for real-time updates
3. **Permission Handling**: Permissions requested but not properly validated before service start

### Backend Issues
1. **Service Lifecycle**: Services use START_STICKY but don't handle restart properly
2. **Blockchain Integration**: Demo private key placeholder needs actual key
3. **WiFi Connection**: Android Q+ restrictions may prevent automatic connection
4. **Proxy Configuration**: Proxy server starts but may not route traffic correctly

### Integration Issues
1. **State Synchronization**: Service state not properly reflected in UI
2. **Error Propagation**: Errors in services not properly surfaced to UI
3. **Payment Flow**: Blockchain transactions created but not properly tracked

## Recommended Fixes

### Immediate Fixes Needed:
1. **Add actual private key** to BlockchainTransactionManager
2. **Implement proper service binding** between UI and services
3. **Add state persistence** across app restarts
4. **Fix WiFi connection** for Android 10+ devices
5. **Implement proper error handling** and user feedback

### Architecture Improvements:
1. **Use Repository pattern** for data management
2. **Implement proper ViewModel** for each screen
3. **Add dependency injection** (Hilt/Dagger)
4. **Create unified state management** system
5. **Add proper logging and analytics**

### Testing Requirements:
1. **Two physical devices** (Host and Client)
2. **Test AVAX** in wallet for transactions
3. **Location and WiFi permissions** granted
4. **Android 8.0+** for both devices
5. **Same network** for initial testing
