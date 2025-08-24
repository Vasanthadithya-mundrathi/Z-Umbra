package com.umbra.blockchain

import android.util.Log
import com.umbra.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.web3j.crypto.Credentials
import org.web3j.crypto.RawTransaction
import org.web3j.crypto.TransactionEncoder
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.DefaultBlockParameterName
import org.web3j.protocol.core.methods.response.TransactionReceipt
import org.web3j.protocol.http.HttpService
import org.web3j.utils.Numeric
import java.math.BigInteger

/**
 * Manages real blockchain transactions for Z-Umbra
 * Sends actual transactions to Avalanche Fuji that will appear on Snowtrace
 */
object BlockchainTransactionManager {
    private const val TAG = "BlockchainTx"
    
    // Web3j instance for Avalanche Fuji
    private val web3j = Web3j.build(HttpService("https://api.avax-test.network/ext/bc/C/rpc"))
    
    // Demo private key for hackathon (NEVER use real private keys in production code!)
    // This wallet has test AVAX for demo purposes
    // Address: 0x742d35Cc6634C0532925a3b844Bc9e7595f0bEb4
    private const val DEMO_PRIVATE_KEY = "0xf170107a957df2a65158f1047bbd9030b47cdc5b87711208109f98639097e59a"
    
    /**
     * Send a real transaction to Avalanche Fuji
     * This will appear on Snowtrace explorer
     */
    suspend fun sendRealTransaction(
        to: String,
        data: String,
        value: BigInteger = BigInteger.ZERO,
        gasLimit: BigInteger = BigInteger.valueOf(200000)
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "=== SENDING REAL BLOCKCHAIN TRANSACTION ===")
            Log.i(TAG, "To: $to")
            Log.i(TAG, "Value: ${value} wei (${value.divide(BigInteger.TEN.pow(18))} AVAX)")
            
            // Create credentials from private key
            val credentials = Credentials.create(DEMO_PRIVATE_KEY)
            Log.i(TAG, "From wallet: ${credentials.address}")
            
            // Get current nonce
            val nonce = web3j.ethGetTransactionCount(
                credentials.address,
                DefaultBlockParameterName.LATEST
            ).send().transactionCount
            Log.i(TAG, "Nonce: $nonce")
            
            // Get current gas price (Avalanche C-Chain typically uses 25 nAVAX)
            val gasPrice = BigInteger.valueOf(25_000_000_000L) // 25 nAVAX
            Log.i(TAG, "Gas Price: $gasPrice wei")
            
            // Create raw transaction
            val rawTransaction = RawTransaction.createTransaction(
                nonce,
                gasPrice,
                gasLimit,
                to,
                value,
                data
            )
            
            // Sign transaction
            val signedMessage = TransactionEncoder.signMessage(rawTransaction, 43113L, credentials)
            val hexValue = Numeric.toHexString(signedMessage)
            
            Log.i(TAG, "Signed transaction hex: ${hexValue.take(100)}...")
            
            // Send transaction
            val ethSendTransaction = web3j.ethSendRawTransaction(hexValue).send()
            
            if (ethSendTransaction.hasError()) {
                Log.e(TAG, "Transaction failed: ${ethSendTransaction.error.message}")
                Log.e(TAG, "Error code: ${ethSendTransaction.error.code}")
                Log.e(TAG, "Error data: ${ethSendTransaction.error.data}")
                return@withContext null
            }
            
            val txHash = ethSendTransaction.transactionHash
            Log.i(TAG, "✅ TRANSACTION SENT SUCCESSFULLY!")
            Log.i(TAG, "Transaction Hash: $txHash")
            Log.i(TAG, "🔗 View on Snowtrace: https://testnet.snowtrace.io/tx/$txHash")
            
            // Wait for confirmation (optional)
            withContext(Dispatchers.IO) {
                Thread.sleep(3000) // Wait 3 seconds for block confirmation
                try {
                    val receipt = web3j.ethGetTransactionReceipt(txHash).send()
                    receipt.transactionReceipt.ifPresent { txReceipt ->
                        Log.i(TAG, "✅ Transaction confirmed in block: ${txReceipt.blockNumber}")
                        Log.i(TAG, "Gas used: ${txReceipt.gasUsed}")
                        val statusText = if (txReceipt.status == "0x1") "SUCCESS" else "FAILED"
                        Log.i(TAG, "Status: $statusText")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not get receipt immediately: ${e.message}")
                }
            }
            
            return@withContext txHash
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send transaction", e)
            null
        }
    }
    
    /**
     * Register a node on the blockchain with real transaction
     */
    suspend fun registerNodeOnChain(
        encryptedDetails: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "Registering node on blockchain with encrypted details")
            
            // Build transaction data for registerNode function
            val txData = com.umbra.UmbraTxBuilder.buildRegisterNodeData(encryptedDetails)
            
            // Send real transaction
            val txHash = sendRealTransaction(
                to = Config.PROTOCOL_ADDRESS,
                data = txData,
                value = BigInteger.ZERO,
                gasLimit = BigInteger.valueOf(150000)
            )
            
            if (txHash != null) {
                Log.i(TAG, "✅ Node registered on blockchain!")
                Log.i(TAG, "Transaction will be visible on Snowtrace in a few seconds")
            }
            
            return@withContext txHash
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register node", e)
            null
        }
    }
    
    /**
     * Send payment escrow for client connection
     */
    suspend fun sendPaymentEscrow(
        hostAddress: String,
        amount: BigInteger
    ): String? = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "Sending payment escrow to host: $hostAddress")
            Log.i(TAG, "Amount: ${amount} wei (${amount.toDouble() / 1e18} AVAX)")
            
            // Build transaction data for requestConnection
            val txData = com.umbra.UmbraTxBuilder.buildRequestConnectionData(hostAddress)
            
            // Send real transaction with value
            val txHash = sendRealTransaction(
                to = Config.PROTOCOL_ADDRESS,
                data = txData,
                value = amount,
                gasLimit = BigInteger.valueOf(200000)
            )
            
            if (txHash != null) {
                Log.i(TAG, "✅ Payment escrow sent!")
                Log.i(TAG, "View on Snowtrace: https://testnet.snowtrace.io/tx/$txHash")
            }
            
            return@withContext txHash
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send payment escrow", e)
            null
        }
    }
    
    /**
     * Get wallet balance
     */
    suspend fun getBalance(address: String): BigInteger = withContext(Dispatchers.IO) {
        try {
            val balance = web3j.ethGetBalance(address, DefaultBlockParameterName.LATEST).send()
            val balanceWei = balance.balance
            val balanceAvax = balanceWei.toDouble() / 1e18
            Log.i(TAG, "Wallet $address balance: $balanceAvax AVAX")
            balanceWei
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get balance", e)
            BigInteger.ZERO
        }
    }
    
    /**
     * Check if transaction is confirmed
     */
    suspend fun isTransactionConfirmed(txHash: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val receipt = web3j.ethGetTransactionReceipt(txHash).send()
            if (receipt.transactionReceipt.isPresent) {
                val txReceipt = receipt.transactionReceipt.get()
                return@withContext txReceipt.status == "0x1"
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check transaction", e)
            false
        }
    }
}
