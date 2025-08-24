# Z-Umbra On-Chain (Avalanche Fuji)

This directory contains the smart contracts and deployment scripts for the Z-Umbra hackathon prototype on Avalanche Fuji (chainId 43113).

What you get:
- UmbraProtocol.sol: node registry + native AVAX escrow + simple reputation counter
- Hardhat config targeting Fuji, with Snowtrace verification support

Prerequisites
- Node.js and npm
- A Fuji test wallet in Core (Avalanche) with some test AVAX for gas

Setup
1. Copy env template and fill values

   cp .env.example .env
   # Edit .env to add DEPLOYER_PRIVATE_KEY from a Fuji test wallet in Core

2. Install deps

   npm install

3. Compile

   npx hardhat compile

4. Deploy to Fuji

   npx hardhat run scripts/deploy.js --network fuji

   # After deploy, addresses are saved to deployments/43113.json

5. Fund your Fuji test wallet with AVAX via a faucet (for gas and escrows).

Notes
- Never commit your real private keys.
- Client escrows AVAX by calling requestConnection(host) with a value; Host calls fulfillConnection(client) to receive the payout.
- We will integrate the mobile app using WalletConnect with Core wallet on Fuji (eip155:43113).
