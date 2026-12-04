package com.winlator.cmod.sysvshm;

import android.util.SparseIntArray;

import com.winlator.cmod.xconnector.XConnectorEpoll;

import java.nio.ByteBuffer;

/** Owns the SysV socket service's descriptors. Ludashi maps its copies through MIT-SHM. */
public final class SysVSharedMemory {
    private final SparseIntArray descriptors = new SparseIntArray();
    private int lastId;

    static {
        System.loadLibrary("winlator");
    }

    // The SysV connector processes requests on one epoll thread.
    public int get(long size) {
        if (size <= 0 || size > 0xffffffffL) return 0;
        int fd = createMemoryFd("sysvshm", size);
        if (fd < 0) fd = ashmemCreateRegion(lastId, size);
        if (fd < 0) return 0;
        do {
            lastId = lastId == Integer.MAX_VALUE ? 1 : lastId + 1;
        } while (descriptors.indexOfKey(lastId) >= 0);
        descriptors.put(lastId, fd);
        return lastId;
    }

    public int getFd(int id) {
        return descriptors.get(id, -1);
    }

    public void delete(int id) {
        int fd = getFd(id);
        if (fd >= 0) {
            descriptors.delete(id);
            XConnectorEpoll.closeFd(fd);
        }
    }

    public void deleteAll() {
        for (int i = 0; i < descriptors.size(); i++) XConnectorEpoll.closeFd(descriptors.valueAt(i));
        descriptors.clear();
    }

    public static native int createMemoryFd(String name, long size);
    private static native int ashmemCreateRegion(int index, long size);
    public static native ByteBuffer mapSHMSegment(int fd, long size, int offset, boolean readOnly);
    public static native void unmapSHMSegment(ByteBuffer buffer, long size);
}
