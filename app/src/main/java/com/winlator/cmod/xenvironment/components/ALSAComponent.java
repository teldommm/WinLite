package com.winlator.cmod.xenvironment.components;

import android.content.Context;
import android.util.Log;

import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.core.Sha256Util;
import com.winlator.cmod.core.TarCompressorUtils;
import com.winlator.cmod.xenvironment.EnvironmentComponent;

import java.io.File;
import java.io.IOException;

public final class ALSAComponent extends EnvironmentComponent {
    private static final String ASSET = "alsa.tzst";
    private static final String[] FILES = {
            "usr/lib/alsa-lib/libasound_module_pcm_android_alsa.so",
            "usr/lib/libOpenSLES.so",
            "usr/lib/libtermux-platform-ns.so",
            "usr/share/alsa/alsa.conf",
            "usr/etc/alsa/conf.d/android_alsa.conf"
    };
    private static final String[] OLD_SERVER_FILES = {
            "usr/lib/alsa-lib/libasound_module_pcm_android_aserver.so",
            "usr/lib/libasound_module_pcm_android_aserver.so",
            "usr/etc/alsa/conf.d/android_aserver.conf",
            "usr/share/alsa/android_aserver.conf",
            "usr/lib/libpulseaudio.so",
            "usr/lib/libpulsecore-13.0.so",
            "usr/etc/pulse/daemon.conf",
            "usr/etc/pulse/default.pa",
            "usr/etc/pulse/system.pa"
    };

    private static boolean installed(File root) {
        for (String path : FILES) {
            File file = new File(root, path);
            if (!file.isFile() || file.length() == 0) return false;
        }
        return true;
    }

    public static synchronized boolean install(Context context, File root) {
        try {
            byte[] digest = Sha256Util.calculate(context, ASSET);
            File marker = new File(root, "usr/lib/alsa-lib/.alsa-oboe.sha256sum");
            if (!installed(root) || !Sha256Util.matches(marker, digest)) {
                if (!TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, context, ASSET, root)
                        || !installed(root)) {
                    throw new IOException("Incomplete ALSA–Oboe installation");
                }
                Sha256Util.write(marker, digest);
            }
            for (String path : OLD_SERVER_FILES) {
                File file = new File(root, path);
                if ((file.exists() || FileUtils.isSymlink(file)) && !FileUtils.delete(file)) {
                    throw new IOException("Could not remove " + path);
                }
            }
            return true;
        } catch (IOException error) {
            Log.e("ALSAComponent", "Could not update ImageFS audio files", error);
            return false;
        }
    }

    @Override
    public void start() {
        if (!install(environment.getContext(), environment.getImageFs().getRootDir())) {
            throw new IllegalStateException("Unable to install ALSA–Oboe");
        }
    }

    @Override
    public void stop() {
        // The guest owns the Oboe streams.
    }
}
