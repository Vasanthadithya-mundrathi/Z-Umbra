package com.umbra

import org.web3j.abi.FunctionEncoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.*
import org.web3j.abi.datatypes.generated.Uint256
import java.math.BigDecimal
import java.math.BigInteger

object UmbraTxBuilder {
    fun buildTx(to: String, data: String, valueWei: String): Map<String, String> = mapOf(
        "to" to to,
        "data" to data,
        "value" to valueWei
    )

    fun toWeiHex(avaxAmount: String): String {
        val wei = BigDecimal(avaxAmount).multiply(BigDecimal.TEN.pow(18)).toBigInteger()
        return "0x" + wei.toString(16)
    }

    fun buildRegisterNodeData(encryptedDetails: String): String {
        val function = org.web3j.abi.datatypes.Function(
            "registerNode",
            listOf(Utf8String(encryptedDetails)),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }
    
    fun buildUnregisterNodeData(): String {
        val function = org.web3j.abi.datatypes.Function(
            "unregisterNode",
            listOf(),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }

    fun buildConnectToHostData(hostAddress: String): String {
        val function = org.web3j.abi.datatypes.Function(
            "connectToHost",
            listOf(Address(hostAddress)),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }
    
    fun buildDisconnectFromHostData(): String {
        val function = org.web3j.abi.datatypes.Function(
            "disconnectFromHost",
            listOf(),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }
    
    fun buildProcessPaymentData(hostAddress: String, amountWei: BigInteger): String {
        val function = org.web3j.abi.datatypes.Function(
            "processPayment",
            listOf(
                Address(hostAddress),
                Uint256(amountWei)
            ),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }
    
    fun buildWithdrawEarningsData(): String {
        val function = org.web3j.abi.datatypes.Function(
            "withdrawEarnings",
            listOf(),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }

    // Legacy function names for backward compatibility
    fun buildRequestConnectionData(host: String): String = buildConnectToHostData(host)

    fun buildFulfillConnectionData(client: String): String {
        val function = org.web3j.abi.datatypes.Function(
            "fulfillConnection",
            listOf(Address(client)),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }

    fun buildRefundData(host: String): String {
        val function = org.web3j.abi.datatypes.Function(
            "refund",
            listOf(Address(host)),
            emptyList<TypeReference<*>>()
        )
        return FunctionEncoder.encode(function)
    }
}

