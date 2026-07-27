package com.dudal.minecraftchat.protocol;

import com.dudal.minecraftchat.auth.ConnectionIdentity;
import com.dudal.minecraftchat.data.SavedServer;

public final class Mc26_2ProtocolAdapter implements ProtocolAdapter {
    private final ProtocolSpec spec;

    public Mc26_2ProtocolAdapter(ProtocolSpec spec) {
        this.spec = spec;
    }

    @Override
    public ProtocolSpec spec() {
        return spec;
    }

    @Override
    public ProtocolConnection create(SavedServer server, ConnectionIdentity identity,
                                     ConnectionListener listener) {
        return new Mc26_2Connection(server, identity, listener, spec);
    }
}
