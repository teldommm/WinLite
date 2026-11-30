package com.winlator.cmod.core;

import com.winlator.cmod.container.Container;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Stages an optional second program for the WinHandler in the current Wine session. */
public final class ShortcutCompanionProgram {
    public static final String EXTRA_PATH = "companionExecutable";
    private static final String BATCH_NAME = "winlite-companion.bat";

    private ShortcutCompanionProgram() {}

    public static File resolveFile(File driveC, String path) {
        return path.startsWith("C:\\") ? new File(driveC, path.substring(3).replace('\\', '/')) : new File(path);
    }

    public static String stage(Container container, File driveC, String path, EnvVars envVars) throws IOException {
        File executable = resolveFile(driveC, path);
        if (!executable.isFile() || !executable.canRead()) throw new IOException("Executable unavailable: " + path);
        Path target = executable.getCanonicalFile().toPath();
        Path root = driveC.getCanonicalFile().toPath();
        String drive = "C";

        if (!target.startsWith(root)) {
            root = null;
            for (String[] mapping : container.drivesIterator()) {
                String letter = mapping[0].toUpperCase(Locale.ROOT);
                if (!letter.matches("[D-Y]")) continue;
                Path candidate = new File(mapping[1]).getCanonicalFile().toPath();
                if (target.startsWith(candidate) && (root == null || candidate.getNameCount() > root.getNameCount())) {
                    root = candidate;
                    drive = letter;
                }
            }
            if (root == null) throw new IOException("Executable is outside the container's mapped drives: " + path);
        }

        String relative = root.relativize(target).toString();
        if (relative.matches("(?s).*[\\\\:\"<>|?*\\p{Cntrl}].*") || !relative.toLowerCase(Locale.ROOT).endsWith(".exe")) {
            throw new IOException("Unsupported Windows executable path: " + path);
        }
        String windowsPath = drive + ":\\" + relative.replace('/', '\\');
        int separator = windowsPath.lastIndexOf('\\');
        String directory = windowsPath.substring(0, Math.max(3, separator));
        // Wine imports the Unicode paths from the guest environment; cmd reads batch files in its OEM code page.
        String script = "@echo off\r\nsetlocal DisableDelayedExpansion\r\n"
                + "cd /d \"%WINLITE_COMPANION_DIR%\" || exit /b\r\n"
                + "start \"\" \"%WINLITE_COMPANION_EXE%\"\r\n";
        Files.write(new File(driveC, "windows/" + BATCH_NAME).toPath(), script.getBytes(StandardCharsets.US_ASCII));
        envVars.put("WINLITE_COMPANION_DIR", directory);
        envVars.put("WINLITE_COMPANION_EXE", windowsPath);
        return "C:\\windows\\" + BATCH_NAME;
    }
}
