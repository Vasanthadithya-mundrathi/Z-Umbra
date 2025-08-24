// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

import {ReentrancyGuard} from "@openzeppelin/contracts/utils/ReentrancyGuard.sol";

/// @title UmbraProtocol - minimal AVAX escrow and node registry for Z-Umbra
/// @notice Hackathon prototype: stores encrypted connectionDetails on-chain and brokers native AVAX escrow
contract UmbraProtocol is ReentrancyGuard {
    struct Node {
        bool isActive;
        string connectionDetails; // encrypted SSID+password
        uint256 reputationScore; // reserved for future use
    }

    // node registry
    mapping(address => Node) public nodes; // host => Node

    // escrow: client => host => amount (in wei)
    mapping(address => mapping(address => uint256)) public escrows;

    event NodeRegistered(address indexed host, string connectionDetails);
    event NodeUnregistered(address indexed host);
    event ConnectionRequested(address indexed client, address indexed host, uint256 amount);
    event ConnectionFulfilled(address indexed host, address indexed client, uint256 amount);
    event Refunded(address indexed client, address indexed host, uint256 amount);

    /// @notice Host registers availability, providing encrypted connection details
    function registerNode(string calldata connectionDetails) external {
        nodes[msg.sender] = Node({
            isActive: true,
            connectionDetails: connectionDetails,
            reputationScore: nodes[msg.sender].reputationScore
        });
        emit NodeRegistered(msg.sender, connectionDetails);
    }

    /// @notice Host can deactivate/unregister
    function unregisterNode() external {
        nodes[msg.sender].isActive = false;
        emit NodeUnregistered(msg.sender);
    }

    /// @notice Client escrows native AVAX to request a connection with a specific host
    function requestConnection(address host) external payable nonReentrant {
        require(nodes[host].isActive, "host inactive");
        require(msg.value > 0, "zero value");
        escrows[msg.sender][host] += msg.value;
        emit ConnectionRequested(msg.sender, host, msg.value);
    }

    /// @notice Host claims escrow after successful session; moves funds to host
    function fulfillConnection(address client) external nonReentrant {
        uint256 amount = escrows[client][msg.sender];
        require(amount > 0, "no escrow");
        escrows[client][msg.sender] = 0;
        (bool ok, ) = payable(msg.sender).call{value: amount}("");
        require(ok, "transfer failed");
        // naive reputation increment
        nodes[msg.sender].reputationScore += 1;
        emit ConnectionFulfilled(msg.sender, client, amount);
    }

    /// @notice Client can refund their escrowed AVAX (prototype policy handled off-chain)
    function refund(address host) external nonReentrant {
        uint256 amount = escrows[msg.sender][host];
        require(amount > 0, "no escrow");
        escrows[msg.sender][host] = 0;
        (bool ok, ) = payable(msg.sender).call{value: amount}("");
        require(ok, "transfer failed");
        emit Refunded(msg.sender, host, amount);
    }

    /// @notice Helper to get connection details for a host
    function getConnectionDetails(address host) external view returns (string memory) {
        require(nodes[host].isActive, "host inactive");
        return nodes[host].connectionDetails;
    }
}

