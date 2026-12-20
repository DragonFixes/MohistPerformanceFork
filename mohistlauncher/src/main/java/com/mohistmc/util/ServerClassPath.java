package com.mohistmc.util;

import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Puts the server jar's manifest {@code Class-Path} on the class path from the server folder.
 *
 * <p>The JVM resolves {@code Class-Path} entries against the folder that holds the jar, while
 * the launcher installs {@code libraries/} into the working directory. The two agree when the
 * jar sits in the server folder. When it runs from elsewhere, such as the ForgeFastPaper loader's
 * {@code cache/forgefastpaper/}, the entries point at nothing and classes like
 * {@code cpw.mods.bootstraplauncher.BootstrapLauncher} cannot load. This appends the working
 * directory's copy of every entry the JVM could not find.
 */
public final class ServerClassPath {

    private ServerClassPath() {
    }

    public static void addFromWorkingDirectory() {
        File jar = serverJar();
        if (jar == null || !jar.isFile()) return;
        File jarDir = jar.getAbsoluteFile().getParentFile();
        File workDir = new File("").getAbsoluteFile();
        if (sameFolder(jarDir, workDir)) return;

        String classPath;
        try (JarFile file = new JarFile(jar)) {
            Manifest manifest = file.getManifest();
            if (manifest == null) return;
            classPath = manifest.getMainAttributes().getValue(Attributes.Name.CLASS_PATH);
        } catch (IOException e) {
            System.err.println("[ForgeFastPaper] Could not read the manifest of " + jar + ": " + e.getMessage());
            return;
        }
        if (classPath == null) return;

        for (String entry : classPath.trim().split("\\s+")) {
            if (entry.isEmpty()) continue;
            String path = URLDecoder.decode(entry, StandardCharsets.UTF_8);
            if (new File(jarDir, path).isFile()) continue;
            File local = new File(workDir, path);
            if (local.isFile()) JarLoader.loadJar(local.toPath());
        }
    }

    private static File serverJar() {
        try {
            String location = ServerClassPath.class.getProtectionDomain().getCodeSource().getLocation().toURI().getPath();
            return new File(URLDecoder.decode(location, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean sameFolder(File a, File b) {
        try {
            return a.getCanonicalFile().equals(b.getCanonicalFile());
        } catch (IOException e) {
            return a.equals(b);
        }
    }
}
