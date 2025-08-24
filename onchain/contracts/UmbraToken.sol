// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ERC20} from "@openzeppelin/contracts/token/ERC20/ERC20.sol";
import {Ownable} from "@openzeppelin/contracts/access/Ownable.sol";

/// @title UMBRA Token - utility token for Z-Umbra network (testnet)
contract UmbraToken is ERC20, Ownable {
    constructor(address initialOwner) ERC20("Umbra Token", "UMBRA") Ownable(initialOwner) {
        // mint initial supply to owner for testing (1 million tokens)
        _mint(initialOwner, 1_000_000 ether);
    }

    function mint(address to, uint256 amount) external onlyOwner {
        _mint(to, amount);
    }
}

