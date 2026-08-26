package com.remotemedia.app.discovery

data class DiscoveredPc(
    val hostname: String,
    val ip: String,
    val wsPort: Int,
    val machineId: String,
)
