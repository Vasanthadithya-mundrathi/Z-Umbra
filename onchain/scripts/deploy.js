const { ethers } = require("hardhat");
const fs = require("fs");
const path = require("path");

async function main() {
  const [deployer] = await ethers.getSigners();
  console.log("Deploying with:", deployer.address);
  console.log("Account balance:", (await deployer.provider.getBalance(deployer.address)).toString());

  // Deploy UmbraProtocol (native AVAX escrow)
  const UmbraProtocol = await ethers.getContractFactory("UmbraProtocol");
  const protocol = await UmbraProtocol.deploy();
  await protocol.waitForDeployment();
  
  const contractAddress = await protocol.getAddress();
  console.log("UmbraProtocol:", contractAddress);

  // Write deployment artifact for dapp consumption
  const outDir = path.join(__dirname, "..", "deployments");
  fs.mkdirSync(outDir, { recursive: true });
  const chainId = network.config.chainId || 0;
  const outfile = path.join(outDir, `${chainId}.json`);
  const data = {
    chainId,
    protocol: contractAddress,
  };
  fs.writeFileSync(outfile, JSON.stringify(data, null, 2));
  console.log("Saved deployments ->", outfile);

  console.log("Done");
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});

