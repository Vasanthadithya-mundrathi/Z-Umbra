# Z-Umbra Root README

This repo contains the hackathon prototype for Project Z-Umbra using Avalanche Fuji and Core wallet.

Structure
- onchain/: Hardhat project with UmbraProtocol contract (native AVAX escrow), configured for Fuji.
- research_findings.md, Project Z-Umbra_ A Deep Technical Guide.md, pasted_content.txt: design and pitch materials.

Quick start
1) Deploy contracts on Fuji
- cd onchain
- cp .env.example .env
- Set FUJI_RPC_URL and DEPLOYER_PRIVATE_KEY (from a Core test wallet) in .env
- npm install
- npm run build
- npx hardhat run scripts/deploy.js --network fuji
- Note the address for UmbraProtocol (also written to onchain/deployments/43113.json)

2) Demo flow (using scripts or mobile app)
- Client: Request Connection to a Host address by escrowing AVAX (value).
- Host: Register Node (stores encrypted hotspot details), and after session, Fulfill Connection to claim escrow.
- Client: If needed, Refund to reclaim escrow.

Notes
- For mobile, we will integrate Core via WalletConnect v2 and implement ephemeral hotspot + proxy natively. This repo focuses on the on-chain and a desktop web demo to validate flows.
- Do not commit secrets. Use .env for private keys and RPC URLs.

