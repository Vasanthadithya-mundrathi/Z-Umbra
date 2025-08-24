# Umbra Android app - zero analytics, zero logs

This app connects to Core wallet via WalletConnect v2 on Avalanche Fuji (43113) and calls UmbraProtocol:
- registerNode(connectionDetailsEncrypted)
- requestConnection(host) with AVAX value escrow
- fulfillConnection(client)
- refund(host)

Configuration
- Set your WalletConnect projectId and protocol contract address in app/src/main/java/com/umbra/Config.kt
- Ensure the on-chain protocol is deployed and you have Fuji AVAX in Core

Privacy
- No analytics SDKs
- No persistent logs (Logcat disabled in release; we avoid writing files)
- Sensitive connection details must be encrypted off-device and passed as ciphertext only
