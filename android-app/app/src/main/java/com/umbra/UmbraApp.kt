package com.umbra

import android.app.Application
import com.walletconnect.android.Core
import com.walletconnect.android.CoreClient
import com.walletconnect.android.relay.ConnectionType
import com.walletconnect.sign.client.Sign
import com.walletconnect.sign.client.SignClient

class UmbraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        
        // Initialize WalletConnect Core
        val serverUrl = "wss://relay.walletconnect.com?projectId=${Config.WC_PROJECT_ID}"
        val appMetaData = Core.Model.AppMetaData(
            name = "Z-Umbra",
            description = "Decentralized P2P Anonymity Network",
            url = "https://z-umbra.io",
            icons = listOf("https://z-umbra.io/icon.png"),
            redirect = "kotlin-app://request"
        )
        
        CoreClient.initialize(
            relayServerUrl = serverUrl,
            connectionType = ConnectionType.AUTOMATIC,
            application = this,
            metaData = appMetaData
        ) { error ->
            // Handle initialization error silently
        }
        
        // Initialize Sign Client
        val signInitParams = Sign.Params.Init(core = CoreClient)
        SignClient.initialize(signInitParams) { error ->
            // Handle initialization error silently
        }
    }
}

