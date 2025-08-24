# Setup Guide for Z-Umbra

## 1. Get WalletConnect Project ID

1. Go to https://cloud.walletconnect.com
2. Sign up or sign in
3. Create a new project:
   - Click "New Project"
   - Name it "Z-Umbra" 
   - Select "App" type
4. Copy the Project ID from the dashboard
5. Paste it in `android-app/app/src/main/java/com/umbra/Config.kt`:
   ```kotlin
   const val WC_PROJECT_ID: String = "YOUR_PROJECT_ID_HERE"
   ```

## 2. Deploy UmbraProtocol to Fuji and get address

### Option A: Deploy yourself
1. Get Fuji test AVAX:
   - Go to https://core.app/tools/testnet-faucet/
   - Or https://faucet.avax.network/
   - Connect Core wallet and request test AVAX

2. Deploy the contract:
   ```bash
   cd onchain
   cp .env.example .env
   ```
   
3. Edit `.env`:
   ```
   FUJI_RPC_URL=https://api.avax-test.network/ext/bc/C/rpc
   DEPLOYER_PRIVATE_KEY=YOUR_CORE_WALLET_PRIVATE_KEY
   ```
   
4. Deploy:
   ```bash
   npm install
   npx hardhat run scripts/deploy.js --network fuji
   ```
   
5. After deployment, you'll see:
   ```
   UmbraProtocol: 0x... (THIS IS YOUR PROTOCOL_ADDRESS)
   ```

6. Paste it in `android-app/app/src/main/java/com/umbra/Config.kt`:
   ```kotlin
   const val PROTOCOL_ADDRESS: String = "0x..."
   ```

### Option B: Use our deployed contract (if available)
Check `onchain/deployments/43113.json` after deployment:
```json
{
  "chainId": 43113,
  "protocol": "0x..." // This is your PROTOCOL_ADDRESS
}
```

## 3. Verify everything works

1. Check contract on Snowtrace:
   https://testnet.snowtrace.io/address/YOUR_PROTOCOL_ADDRESS

2. Test with Core wallet:
   - Make sure Core is on Fuji Testnet
   - Have some test AVAX for gas

## Important URLs

- WalletConnect Cloud: https://cloud.walletconnect.com
- Fuji Faucet: https://core.app/tools/testnet-faucet/
- Snowtrace Testnet: https://testnet.snowtrace.io
- Core Wallet: https://core.app or mobile app
