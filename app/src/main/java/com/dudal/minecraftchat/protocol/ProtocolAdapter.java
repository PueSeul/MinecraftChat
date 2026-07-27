package com.dudal.minecraftchat.protocol;

import com.dudal.minecraftchat.auth.ConnectionIdentity;
import com.dudal.minecraftchat.data.SavedServer;

public interface ProtocolAdapter {
    ProtocolSpec spec();
    ProtocolConnection create(SavedServer server, ConnectionIdentity identity,
                              ConnectionListener listener);
}
