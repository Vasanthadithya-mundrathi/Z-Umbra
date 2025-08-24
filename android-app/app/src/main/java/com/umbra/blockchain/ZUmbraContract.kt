package com.umbra.blockchain

import android.util.Log
import com.umbra.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.FunctionReturnDecoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.*
import org.web3j.abi.datatypes.generated.Uint256
import org.web3j.crypto.Credentials
import org.web3j.crypto.RawTransaction
import org.web3j.crypto.TransactionEncoder
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.request.Transaction
import org.web3j.protocol.core.methods.response.EthGetTransactionCount
import org.web3j.protocol.core.methods.response.EthSendTransaction
import org.web3j.protocol.http.HttpService
import org.web3j.utils.Numeric
import java.math.BigInteger
import java.util.concurrent.TimeUnit

/**
 * ZUmbra Smart Contract Interface
 * Handles host registration, client connections, and payments on Avalanche Fuji testnet
 */
class ZUmbraContract {
    companion object {
        private const val TAG = "ZUmbraContract"
        
        // Deployed contract address on Avalanche Fuji (REAL ADDRESS)
        const val CONTRACT_ADDRESS = "0x64131Fc580C4200Ca09a791c3480553BeAF1f705"
        
        // Contract ABI functions (matching UmbraProtocol.sol)
        private const val FUNC_REGISTER_NODE = "registerNode"
        private const val FUNC_UNREGISTER_NODE = "unregisterNode"
        private const val FUNC_REQUEST_CONNECTION = "requestConnection"
        private const val FUNC_FULFILL_CONNECTION = "fulfillConnection"
        private const val FUNC_REFUND = "refund"
        private const val FUNC_GET_CONNECTION_DETAILS = "getConnectionDetails"
        
        // Demo: 0.001 AVAX per minute (for testing)
        val PAYMENT_PER_MINUTE = BigInteger.valueOf(1000000000000000L) // 0.001 AVAX in wei
        
        private val web3j = Web3j.build(HttpService("https://api.avax-test.network/ext/bc/C/rpc"))
    }
    
    data class HostInfo(
        val address: String,
        val ipAddress: String,
        val port: Int,
        val ssid: String,
        val encryptedDetails: String,
        val isActive: Boolean,
        val totalEarnings: BigInteger
    )
    
    data class ConnectionInfo(
        val hostAddress: String,
        val clientAddress: String,
        val startTime: Long,
        val totalPaid: BigInteger,
        val isActive: Boolean
    )
    
    /**
     * Register a new host on the blockchain
     */
    suspend fun registerNode(
        credentials: Credentials,
        encryptedDetails: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Registering node with encrypted details")
            
            // Create function call - registerNode only takes connectionDetails
            val function = Function(
                FUNC_REGISTER_NODE,
                listOf(
                    Utf8String(encryptedDetails)
                ),
                emptyList()
            )
            
            val encodedFunction = FunctionEncoder.encode(function)
            
            // Get nonce
            val ethGetTransactionCount: EthGetTransactionCount = web3j.ethGetTransactionCount(
                credentials.address,
                DefaultBlockParameterName.LATEST
            ).send()
            val nonce = ethGetTransactionCount.transactionCount
            
            // Create transaction
            val gasPrice = web3j.ethGasPrice().send().gasPrice
            val gasLimit = BigInteger.valueOf(300000)
            
            val rawTransaction = RawTransaction.createTransaction(
                nonce,
                gasPrice,
                gasLimit,
                CONTRACT_ADDRESS,
                BigInteger.ZERO,
                encodedFunction
            )
            
            // Sign and send transaction
            val signedMessage = TransactionEncoder.signMessage(rawTransaction, credentials)
            val hexValue = Numeric.toHexString(signedMessage)
            
            val ethSendTransaction: EthSendTransaction = web3j.ethSendRawTransaction(hexValue).send()
            
            if (ethSendTransaction.hasError()) {
                Log.e(TAG, "Transaction failed: ${ethSendTransaction.error.message}")
                return@withContext null
            }
            
            val txHash = ethSendTransaction.transactionHash
            Log.d(TAG, "Host registered with tx: $txHash")
            
            // Wait for confirmation (simplified for demo)
            Thread.sleep(5000)
            
            return@withContext txHash
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register host", e)
            null
        }
    }
    
    /**
     * Unregister a host from the blockchain
     */
    suspend fun unregisterNode(credentials: Credentials): String? = withContext(Dispatchers.IO) {
        try {
            val function = Function(FUNC_UNREGISTER_NODE, emptyList(), emptyList())
            return@withContext sendTransaction(credentials, function)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unregister node", e)
            null
        }
    }
    
    /**
     * Request connection to host (client escrows AVAX)
     */
    suspend fun requestConnection(
        credentials: Credentials,
        hostAddress: String,
        escrowAmount: BigInteger = PAYMENT_PER_MINUTE
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Requesting connection to host: $hostAddress with escrow: $escrowAmount wei")
            
            val function = Function(
                FUNC_REQUEST_CONNECTION,
                listOf(Address(hostAddress)),
                emptyList()
            )
            
            return@withContext sendTransaction(credentials, function, escrowAmount)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request connection", e)
            null
        }
    }
    
    /**
     * Host claims escrow after successful connection
     */
    suspend fun fulfillConnection(
        credentials: Credentials,
        clientAddress: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Fulfilling connection from client: $clientAddress")
            
            val function = Function(
                FUNC_FULFILL_CONNECTION,
                listOf(Address(clientAddress)),
                emptyList()
            )
            
            return@withContext sendTransaction(credentials, function)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fulfill connection", e)
            null
        }
    }
    
    /**
     * Client can refund their escrowed AVAX
     */
    suspend fun refund(
        credentials: Credentials,
        hostAddress: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Requesting refund from host: $hostAddress")
            
            val function = Function(
                FUNC_REFUND,
                listOf(Address(hostAddress)),
                emptyList()
            )
            
            return@withContext sendTransaction(credentials, function)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refund", e)
            null
        }
    }
    
    /**
     * Get connection details for a host
     */
    suspend fun getConnectionDetails(
        hostAddress: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Getting connection details for host: $hostAddress")
            
            val function = Function(
                FUNC_GET_CONNECTION_DETAILS,
                listOf(Address(hostAddress)),
                listOf(object : TypeReference<Utf8String>() {})
            )
            
            val encodedFunction = FunctionEncoder.encode(function)
            
            val transaction = Transaction.createEthCallTransaction(
                null,
                CONTRACT_ADDRESS,
                encodedFunction
            )
            
            val response = web3j.ethCall(transaction, DefaultBlockParameterName.LATEST).send()
            
            if (response.hasError()) {
                Log.e(TAG, "Call failed: ${response.error.message}")
                return@withContext null
            }
            
            val result = FunctionReturnDecoder.decode(
                response.value,
                function.outputParameters
            )
            
            if (result.isNotEmpty()) {
                val connectionDetails = result[0].value as String
                Log.d(TAG, "Got connection details: $connectionDetails")
                return@withContext connectionDetails
            }
            
            return@withContext null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get connection details", e)
            null
        }
    }
    
    
    /**
     * Helper function to send transaction
     */
    private suspend fun sendTransaction(
        credentials: Credentials,
        function: org.web3j.abi.datatypes.Function,
        value: BigInteger = BigInteger.ZERO
    ): String? = withContext(Dispatchers.IO) {
        try {
            val encodedFunction = FunctionEncoder.encode(function)
            
            val ethGetTransactionCount = web3j.ethGetTransactionCount(
                credentials.address,
                DefaultBlockParameterName.LATEST
            ).send()
            val nonce = ethGetTransactionCount.transactionCount
            
            val gasPrice = web3j.ethGasPrice().send().gasPrice
            val gasLimit = BigInteger.valueOf(300000)
            
            val rawTransaction = RawTransaction.createTransaction(
                nonce,
                gasPrice,
                gasLimit,
                CONTRACT_ADDRESS,
                value,
                encodedFunction
            )
            
            val signedMessage = TransactionEncoder.signMessage(rawTransaction, credentials)
            val hexValue = Numeric.toHexString(signedMessage)
            
            val ethSendTransaction = web3j.ethSendRawTransaction(hexValue).send()
            
            if (ethSendTransaction.hasError()) {
                Log.e(TAG, "Transaction failed: ${ethSendTransaction.error.message}")
                return@withContext null
            }
            
            val txHash = ethSendTransaction.transactionHash
            Log.d(TAG, "Transaction sent: $txHash")
            return@withContext txHash
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send transaction", e)
            null
        }
    }
    
    /**
     * Get detailed host information
     */
    private suspend fun getHostInfo(hostAddress: String): HostInfo? = withContext(Dispatchers.IO) {
        try {
            // This would call a view function to get host details
            // For demo, returning mock data
            HostInfo(
                address = hostAddress,
                ipAddress = "192.168.43.1",
                port = 1080,
                ssid = "UMBRA_${hostAddress.takeLast(6)}",
                encryptedDetails = "encrypted_payload",
                isActive = true,
                totalEarnings = BigInteger.ZERO
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get host info", e)
            null
        }
    }
}
