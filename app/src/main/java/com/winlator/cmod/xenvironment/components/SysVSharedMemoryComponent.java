package com.winlator.cmod.xenvironment.components;

import com.winlator.cmod.sysvshm.SysVSHMConnectionHandler;
import com.winlator.cmod.sysvshm.SysVSHMRequestHandler;
import com.winlator.cmod.sysvshm.SysVSharedMemory;
import com.winlator.cmod.xconnector.UnixSocketConfig;
import com.winlator.cmod.xconnector.XConnectorEpoll;
import com.winlator.cmod.xenvironment.EnvironmentComponent;

public final class SysVSharedMemoryComponent extends EnvironmentComponent {
    public final UnixSocketConfig socketConfig;
    private final SysVSharedMemory segments = new SysVSharedMemory();
    private XConnectorEpoll connector;

    public SysVSharedMemoryComponent(UnixSocketConfig socketConfig) {
        this.socketConfig = socketConfig;
    }

    @Override
    public synchronized void start() {
        if (connector != null) return;
        XConnectorEpoll server = new XConnectorEpoll(socketConfig,
                new SysVSHMConnectionHandler(segments), new SysVSHMRequestHandler());
        try {
            server.start();
            connector = server;
        } finally {
            if (connector == null) server.destroy();
        }
    }

    @Override
    public synchronized void stop() {
        if (connector == null) return;
        connector.destroy();
        connector = null;
        segments.deleteAll();
    }
}
