package com.dudal.minecraftchat.service;

import com.dudal.minecraftchat.protocol.ConnectionState;

final class ConnectionLifecyclePolicy {
    private ConnectionLifecyclePolicy() {
    }

    static boolean shouldStopService(ConnectionState state) {
        return state == ConnectionState.DISCONNECTED || state == ConnectionState.ERROR;
    }
}
