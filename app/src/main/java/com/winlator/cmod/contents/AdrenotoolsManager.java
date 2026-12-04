package com.winlator.cmod.contents;

import android.content.res.AssetManager;
import android.net.Uri;

import android.content.Context;
import android.util.Log;

import com.winlator.cmod.core.AppDefaults;
import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.core.DefaultVersion;
import com.winlator.cmod.core.EnvVars;
import com.winlator.cmod.core.FileUtils;
import com.winlator.cmod.core.GPUInformation;
import com.winlator.cmod.contentdialog.GraphicsDriverConfig;
import com.winlator.cmod.core.OnExtractFileListener;
import com.winlator.cmod.core.TarCompressorUtils;
import com.winlator.cmod.xenvironment.ImageFs;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONException;
import org.json.JSONObject;

public class AdrenotoolsManager {
    
    private File adrenotoolsContentDir;
    private Context mContext;
    
    public AdrenotoolsManager(Context context) {
        this.mContext = context;
        this.adrenotoolsContentDir = new File(mContext.getFilesDir(), "contents/adrenotools");
        if (!adrenotoolsContentDir.exists())
            adrenotoolsContentDir.mkdirs();
    }
    
    public String getAssetPath(String adrenotoolsDriverId) {
        return "graphics_driver/adrenotools-" + adrenotoolsDriverId + ".tzst";
    }
        
    public String getLibraryName(String id) {
        return isDriverId(id) ? libraryIn(new File(adrenotoolsContentDir, id)) : "";
    }

    public String getDriverName(String adrenoToolsDriverId) {
        String driverName = "";
        File driverPath = new File(adrenotoolsContentDir, adrenoToolsDriverId);
        try {
            File metaProfile = new File(driverPath, "meta.json");
            JSONObject jsonObject = new JSONObject(FileUtils.readString(metaProfile));
            driverName = jsonObject.getString("name");
        }
        catch (JSONException e) {
        }
        return driverName;
    }

    public String getDriverVersion(String adrenoToolsDriverId) {
        String driverVersion = "";
        File driverPath = new File(adrenotoolsContentDir, adrenoToolsDriverId);
        try {
            File metaProfile = new File(driverPath, "meta.json");
            JSONObject jsonObject = new JSONObject(FileUtils.readString(metaProfile));
            driverVersion = jsonObject.getString("driverVersion");
        }
        catch (JSONException e) {
        }
        return driverVersion;
    }

    public String getDriverPath(String adrenotoolsDriverId) {
        return adrenotoolsContentDir.getAbsolutePath() + "/" + adrenotoolsDriverId + "/";
    }

    public static boolean isCustomDriver(String id) {
        return id != null && !id.isEmpty() && !"System".equalsIgnoreCase(id);
    }

    private static boolean isDriverId(String id) {
        return isCustomDriver(id) && !id.startsWith(".")
                && id.indexOf('/') < 0 && id.indexOf('\\') < 0 && id.indexOf(0) < 0;
    }

    private static JSONObject readMetadata(File directory) throws IOException, JSONException {
        File manifest = new File(directory, "meta.json");
        if (!manifest.isFile() || manifest.length() > 64 * 1024) {
            throw new IOException("Missing or oversized driver metadata");
        }
        return new JSONObject(FileUtils.readString(manifest));
    }

    private static String validatedLibrary(File directory, JSONObject metadata) throws IOException {
        String libraryName = metadata.optString("libraryName").trim();
        if (libraryName.isEmpty() || libraryName.startsWith("/") || libraryName.indexOf('\\') >= 0
                || libraryName.indexOf(0) >= 0) throw new IOException("Invalid Vulkan library name");
        File library = new File(directory, libraryName).getCanonicalFile();
        if (!library.toPath().startsWith(directory.getCanonicalFile().toPath())
                || !library.isFile() || library.length() == 0) {
            throw new IOException("Vulkan library is missing or outside the driver directory");
        }
        return libraryName;
    }

    private static String libraryIn(File directory) {
        try {
            return validatedLibrary(directory, readMetadata(directory));
        } catch (IOException | JSONException e) {
            return "";
        }
    }

    public String ensureDriverLibrary(String id) {
        return ensureDriverLibrary(id, null);
    }

    private String ensureDriverLibrary(String id, OnExtractFileListener listener) {
        if (!isDriverId(id)) return "";
        synchronized (AdrenotoolsManager.class) {
            File directory = new File(adrenotoolsContentDir, id);
            String library = libraryIn(directory);
            if (!library.isEmpty() || !isFromResources(id)) return library;

            File staging = null;
            try {
                staging = Files.createTempDirectory(adrenotoolsContentDir.toPath(), ".restore-").toFile();
                if (!TarCompressorUtils.extract(TarCompressorUtils.Type.ZSTD, mContext,
                        getAssetPath(id), staging, listener)) return "";
                library = libraryIn(staging);
                if (library.isEmpty()) return "";
                if (directory.exists() && !FileUtils.delete(directory)) return "";
                return staging.renameTo(directory) ? library : "";
            } catch (IOException e) {
                Log.w("AdrenotoolsManager", "Could not restore driver " + id, e);
                return "";
            } finally {
                if (staging != null && staging.exists()) FileUtils.delete(staging);
            }
        }
    }

    private void reloadContainers(String id) {
        ContainerManager manager = new ContainerManager(mContext);
        for (Container container : manager.getContainers()) {
            HashMap<String, String> config = GraphicsDriverConfig.parseGraphicsDriverConfig(container.getGraphicsDriverConfig());
            boolean guestMatch = id.equals(config.get("version"));
            boolean rendererMatch = id.equals(container.getRendererDriverId());
            if (guestMatch) {
                config.put("version", DefaultVersion.WRAPPER);
                container.setGraphicsDriverConfig(GraphicsDriverConfig.toGraphicsDriverConfig(config));
            }
            if (rendererMatch) container.setRendererDriverId("system");
            if (guestMatch || rendererMatch) container.saveData();
        }

        for (Shortcut shortcut : manager.loadShortcuts()) {
            String ownConfig = shortcut.getExtra("graphicsDriverConfig", null);
            boolean guestMatch = false;
            if (ownConfig != null) {
                HashMap<String, String> config = GraphicsDriverConfig.parseGraphicsDriverConfig(ownConfig);
                guestMatch = id.equals(config.get("version"));
                if (guestMatch) {
                    config.put("version", DefaultVersion.WRAPPER);
                    shortcut.putExtra("graphicsDriverConfig", GraphicsDriverConfig.toGraphicsDriverConfig(config));
                }
            }
            boolean rendererMatch = id.equals(shortcut.getExtra("rendererDriverId", null));
            if (rendererMatch) shortcut.setRendererDriverId("system");
            if (guestMatch || rendererMatch) shortcut.saveData();
        }
    }

    public void removeDriver(String id) {
        if (!isDriverId(id)) return;
        synchronized (AdrenotoolsManager.class) {
            File directory = new File(adrenotoolsContentDir, id);
            if (directory.exists() && !FileUtils.delete(directory)) {
                Log.w("AdrenotoolsManager", "Could not remove driver " + id);
                return;
            }
            if (!isFromResources(id)) reloadContainers(id);
        }
    }

    public ArrayList<String> enumarateInstalledDrivers() {
        ArrayList<String> driversList = new ArrayList<>();
        
        File[] files = adrenotoolsContentDir.listFiles();
        if (files == null) return driversList;
        for (File f : files) {
            if (isDriverId(f.getName()) && !isFromResources(f.getName()) && !libraryIn(f).isEmpty())
                driversList.add(f.getName());
        }
        return driversList;
    }

    public ArrayList<String> enumerateRendererDrivers() {
        ArrayList<String> driversList = new ArrayList<>();
        String[] bundledDrivers = mContext.getResources().getStringArray(
                com.winlator.cmod.R.array.wrapper_graphics_driver_version_entries);

        for (String id : bundledDrivers) {
            if (!id.equalsIgnoreCase("System") && isFromResources(id) && !driversList.contains(id))
                driversList.add(id);
        }
        // The folder listing has no defined order, so sort the installed drivers the same way the
        // Components screen does: newest first (R10 before R9), ties by id.
        ArrayList<String> installed = enumarateInstalledDrivers();
        final java.util.HashMap<String, String> labels = new java.util.HashMap<>();
        for (String id : installed) labels.put(id, (getDriverName(id) + " " + getDriverVersion(id)).trim());
        java.util.Collections.sort(installed, (left, right) -> {
            int byLabel = com.winlator.cmod.core.VersionOrder.compareNatural(labels.get(right), labels.get(left));
            return byLabel != 0 ? byLabel : left.compareTo(right);
        });
        for (String id : installed) {
            if (!driversList.contains(id)) driversList.add(id);
        }
        return driversList;
    }
    
    public boolean isFromResources(String adrenotoolsDriverId) {
        String driver = "graphics_driver/adrenotools-" + adrenotoolsDriverId + ".tzst";
        AssetManager am = mContext.getResources().getAssets();
        InputStream is = null;
        boolean isFromResources = true;
        
        try {
            is = am.open(driver);
            is.close();
        }
        catch (IOException e) {
            isFromResources = false;
        }
        
        return isFromResources;
    }
        
    public boolean extractDriverFromResources(String id, OnExtractFileListener listener) {
        return !ensureDriverLibrary(id, listener).isEmpty();
    }

    public String installDriver(Uri driverUri) {
        File staging = null;
        try {
            staging = Files.createTempDirectory(adrenotoolsContentDir.toPath(), ".import-").toFile().getCanonicalFile();
            unpackDriver(driverUri, staging);
            File base = staging;
            if (!new File(base, "meta.json").isFile()) {
                File[] children = staging.listFiles();
                if (children != null && children.length == 1 && children[0].isDirectory()) base = children[0];
            }
            JSONObject metadata = readMetadata(base);
            String id = metadata.optString("name").trim();
            if (!isDriverId(id)) throw new IOException("Invalid driver ID");
            String library = validatedLibrary(base, metadata);
            try (InputStream input = Files.newInputStream(new File(base, library).toPath())) {
                byte[] header = new byte[20];
                new java.io.DataInputStream(input).readFully(header);
                if (header[0] != 0x7f || header[1] != 'E'
                        || header[2] != 'L' || header[3] != 'F' || header[4] != 2 || header[5] != 1
                        || header[16] != 3 || header[17] != 0 || (header[18] & 0xff) != 183
                        || header[19] != 0) throw new IOException("Driver is not an ARM64 shared library");
            }

            synchronized (AdrenotoolsManager.class) {
                File destination = new File(adrenotoolsContentDir, id);
                if (destination.exists() || isFromResources(id)) throw new IOException("Driver already exists");
                if (!base.renameTo(destination)) throw new IOException("Could not finalize driver installation");
            }
            return id;
        } catch (IOException | JSONException | SecurityException e) {
            Log.w("AdrenotoolsManager", "Could not install driver", e);
            return "";
        } finally {
            if (staging != null && staging.exists()) FileUtils.delete(staging);
        }
    }

    private void unpackDriver(Uri uri, File staging) throws IOException {
        final long maxEntryBytes = 512L * 1024 * 1024;
        final long maxArchiveBytes = 2 * maxEntryBytes;
        byte[] buffer = new byte[32 * 1024];
        long unpacked = 0;
        int entries = 0;
        try (InputStream input = mContext.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Cannot open driver ZIP");
            try (ZipInputStream zip = new ZipInputStream(input)) {
                for (ZipEntry entry; (entry = zip.getNextEntry()) != null; zip.closeEntry()) {
                    String name = entry.getName();
                    if (++entries > 4096 || name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0) {
                        throw new IOException("Invalid driver ZIP entry");
                    }
                    File target = new File(staging, name).getCanonicalFile();
                    if (target.equals(staging) || !target.toPath().startsWith(staging.toPath())) {
                        throw new IOException("Driver ZIP entry is outside staging");
                    }
                    if (entry.isDirectory()) {
                        Files.createDirectories(target.toPath());
                    } else {
                        Files.createDirectories(target.getParentFile().toPath());
                        long entryBytes = 0;
                        try (OutputStream output = Files.newOutputStream(target.toPath(),
                                java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
                            for (int count; (count = zip.read(buffer)) != -1;) {
                                unpacked += count;
                                entryBytes += count;
                                if (unpacked > maxArchiveBytes || entryBytes > maxEntryBytes) {
                                    throw new IOException("Driver ZIP exceeds extraction limits");
                                }
                                output.write(buffer, 0, count);
                            }
                        }
                    }
                }
            }
        }
    }

    public boolean setDriverById(EnvVars envVars, ImageFs imagefs, String id) {
        String library = ensureDriverLibrary(id);
        if (library.isEmpty()) return false;
        envVars.put("ADRENOTOOLS_DRIVER_PATH", getDriverPath(id));
        envVars.put("ADRENOTOOLS_HOOKS_PATH", imagefs.getLibDir());
        envVars.put("ADRENOTOOLS_DRIVER_NAME", library);
        File winlatorDir = new File(AppDefaults.DEFAULT_WINLATOR_PATH);
        if (new File(winlatorDir, "qgl_config.txt").exists()) {
            envVars.put("ADRENOTOOLS_REDIRECT_DIR", winlatorDir.getAbsolutePath() + "/");
        }
        return true;
    }

    public static void clearDriverEnvironment(EnvVars envVars) {
        envVars.remove("ADRENOTOOLS_DRIVER_PATH");
        envVars.remove("ADRENOTOOLS_HOOKS_PATH");
        envVars.remove("ADRENOTOOLS_DRIVER_NAME");
        envVars.remove("ADRENOTOOLS_REDIRECT_DIR");
        envVars.remove("ADRENOTOOLS_DRIVER_FILE_REDIRECT");
    }
}
