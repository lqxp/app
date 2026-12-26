package com.getqxchat.desktop

import com.getqxchat.core.Network

// Plain TCP to a local server, for soak runs only: never in a release.
internal val soakNetwork: Network? = Network.Direct
