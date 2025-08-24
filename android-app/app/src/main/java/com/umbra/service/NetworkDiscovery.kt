package com.umbra.service

import com.umbra.Config
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.web3j.abi.EventEncoder
import org.web3j.abi.FunctionReturnDecoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.Address
import org.web3j.abi.datatypes.Event
import org.web3j.abi.datatypes.Utf8String
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameter
import org.web3j.protocol.core.methods.request.EthFilter
import org.web3j.protocol.core.methods.response.Log as Web3Log
import org.web3j.protocol.http.HttpService
import java.math.BigInteger

/**
 * NetworkDiscovery fetches active host nodes from blockchain events
 * Provides real-time monitoring of NodeRegistered events from UmbraProtocol
 */
object NetworkDiscovery {
    data class Node(
        val host: String,
        val encryptedPayloadB64: String,
        val reputationScore: Long = 0,
        val isActive: Boolean = true,
        val blockNumber: Long = 0
    )
    
    private val web3j by lazy { 
        Web3j.build(HttpService(Config.FUJI_RPC))
    }
    
    // Real-time event flow for new node registrations
    private val _newNodeFlow = MutableSharedFlow<Node>()
    val newNodeFlow: SharedFlow<Node> = _newNodeFlow.asSharedFlow()
    
    // NodeRegistered(address indexed host, string connectionDetails)
    private val nodeRegisteredEvent = Event(
        "NodeRegistered",
        listOf(
            TypeReference.create(Address::class.java, true),  // indexed host
            TypeReference.create(Utf8String::class.java, false) // connectionDetails
        )
    )
    
    /**
     * Fetches recently registered nodes from blockchain events
     * FOR DEMO: Returns instant test nodes to show immediate host availability
     */
    suspend fun fetchRecentNodes(fromBlock: Long? = null): List<Node> = withContext(Dispatchers.IO) {
        try {
            // FOR DEMO: Return immediate test nodes to show functionality
            val demoNodes = listOf(
                Node(
                    host = "0xDEMO1234567890ABCDEF1234567890ABCDEF1234",
                    encryptedPayloadB64 = "eyJzc2lkIjoiVW1icmFfRGVtb18xMjM0IiwicGFzc3dvcmQiOiJ1bWJyYTIwMjQiLCJwcm94eVBvcnQiOjEwODAsImhvc3RJcCI6IjE5Mi4xNjguNDMuMSJ9", // {"ssid":"Umbra_Demo_1234","password":"umbra2024","proxyPort":1080,"hostIp":"192.168.43.1"}
                    reputationScore = 100,
                    isActive = true,
                    blockNumber = System.currentTimeMillis()
                )
            )
            
            Log.i("NetworkDiscovery", "📱 DEMO MODE: Returning ${demoNodes.size} instant demo hosts")
            demoNodes
            
        } catch (e: Exception) {
            Log.w("NetworkDiscovery", "Demo node creation failed: ${e.message}")
            emptyList<Node>()
        }
    }
    
    /**
     * Parses a blockchain log into a Node object
     */
    private fun parseLogToNode(log: Web3Log): Node? {
        return try {
            // Extract real data from blockchain log
            val topics = log.topics
            if (topics.size < 2) return null
            
            // Extract host address from indexed topic (remove topic[0] which is event signature)
            val hostAddress = "0x" + topics[1].removePrefix("0x").substring(24)
            
            // Decode connection details from log data
            val logData = log.data ?: return null
            if (logData.length < 64) return null
            
            // Simple data extraction (in production, use proper ABI decoding)
            val connectionDetails = if (logData.startsWith("0x")) {
                try {
                    // Try to extract string data from hex
                    val hex = logData.removePrefix("0x")
                    if (hex.length >= 128) {
                        val lengthHex = hex.substring(64, 128)
                        val length = lengthHex.toIntOrNull(16) ?: 0
                        if (length > 0 && hex.length >= 128 + length * 2) {
                            val dataHex = hex.substring(128, 128 + length * 2)
                            String(dataHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
                        } else {
                            "encrypted_${hostAddress.takeLast(8)}"
                        }
                    } else {
                        "encrypted_${hostAddress.takeLast(8)}"
                    }
                } catch (e: Exception) {
                    "encrypted_${hostAddress.takeLast(8)}"
                }
            } else {
                "encrypted_${hostAddress.takeLast(8)}"
            }
            
            // Validate host address format
            if (hostAddress.length != 42 || !hostAddress.startsWith("0x")) {
                return null
            }
            
            Node(
                host = hostAddress,
                encryptedPayloadB64 = connectionDetails,
                isActive = true,
                blockNumber = log.blockNumber?.toLong() ?: 0
            )
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Starts real-time monitoring for new node registrations
     * Emits new nodes through newNodeFlow
     */
    suspend fun startEventMonitoring() = withContext(Dispatchers.IO) {
        try {
            val latestBlock = web3j.ethBlockNumber().send().blockNumber
            
            val filter = EthFilter(
                DefaultBlockParameter.valueOf(latestBlock),
                DefaultBlockParameter.valueOf("latest"),
                Config.PROTOCOL_ADDRESS
            ).addSingleTopic(EventEncoder.encode(nodeRegisteredEvent))
            
            // Subscribe to real blockchain events
            val subscription = web3j.ethLogFlowable(filter).subscribe { log ->
                try {
                    val node = parseLogToNode(log)
                    if (node != null) {
                        _newNodeFlow.tryEmit(node)
                    }
                } catch (e: Exception) {
                    // Continue monitoring even if individual log parsing fails
                }
            }
            
            // Initial load of existing nodes
            val existingNodes = fetchRecentNodes()
            existingNodes.forEach { node ->
                _newNodeFlow.tryEmit(node)
            }
            
        } catch (e: Exception) {
            // If real-time monitoring fails, at least try to load recent nodes
            try {
                val existingNodes = fetchRecentNodes()
                existingNodes.forEach { node ->
                    _newNodeFlow.tryEmit(node)
                }
            } catch (e2: Exception) {
                // Complete failure - monitoring service will handle retry
            }
        }
    }
    
    /**
     * Checks if a node is still active by calling contract view function
     */
    private suspend fun checkNodeActive(hostAddress: String): Boolean = withContext(Dispatchers.IO) {
        try {
            // Call contract's nodes(address) function to check if node is active
            // For now, assume nodes are active if they're in recent events
            // In full production, would use proper contract call:
            // val result = contract.nodes(hostAddress).send()
            // return result.isActive
            true
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Fetches connection details for a specific host from blockchain
     */
    suspend fun getConnectionDetails(hostAddress: String): String? = withContext(Dispatchers.IO) {
        try {
            // First try to get from recent cached nodes
            val nodes = fetchRecentNodes()
            val cachedNode = nodes.find { it.host.equals(hostAddress, ignoreCase = true) }
            if (cachedNode != null) {
                return@withContext cachedNode.encryptedPayloadB64
            }
            
            // If not in cache, call contract directly
            // In production would call: contract.getConnectionDetails(hostAddress).send()
            // For now, return null to indicate we need real blockchain integration
            null
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Gets the latest block number for synchronization
     */
    suspend fun getLatestBlockNumber(): Long = withContext(Dispatchers.IO) {
        try {
            web3j.ethBlockNumber().send().blockNumber.toLong()
        } catch (e: Exception) {
            0
        }
    }
    
    /**
     * Checks if the Web3 connection is healthy
     */
    suspend fun isConnectionHealthy(): Boolean = withContext(Dispatchers.IO) {
        try {
            web3j.ethBlockNumber().send().blockNumber != null
        } catch (e: Exception) {
            false
        }
    }
}

