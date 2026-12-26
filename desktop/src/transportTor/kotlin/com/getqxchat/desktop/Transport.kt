package com.getqxchat.desktop

import com.getqxchat.core.Network

// Release builds have no plain-TCP transport: soak runs need -PqxpFfiFeatures=direct.
internal val soakNetwork: Network? = null
