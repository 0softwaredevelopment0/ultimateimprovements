package com.ultimateimprovements.datapack;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Reads the data-driven content that used to be shipped as a datapack from the
 * addon JAR directly (folder {@code nms/}). No pack, no zip, no world datapack.
 * <p>
 * Works both from an exploded build ({@code build/resources/main}) and from the
 * packaged plugin JAR.
 */
final class CodeResources {

    /** Resource root inside the addon JAR. */
    static final String ROOT = "nms/";

    private CodeResources() {
    }

    /** Lists every regular file under {@code nms/}, as paths like {@code nms/data/...}. */
    static List<String> listAll() {
        List<String> out = new ArrayList<>();
        for (Source source : sources()) {
            try {
                out.addAll(source.list());
            } catch (Exception ignored) {
            }
            if (!out.isEmpty()) break;
        }
        out.sort(String::compareTo);
        return out;
    }

    static byte[] readBytes(String path) {
        for (Source source : sources()) {
            try {
                byte[] data = source.read(path);
                if (data != null) return data;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    static String readString(String path) {
        byte[] data = readBytes(path);
        return data == null ? null : new String(data, StandardCharsets.UTF_8);
    }

    // =========================
    // SOURCES
    // =========================

    private static List<Source> cached;

    private static synchronized List<Source> sources() {
        if (cached != null) return cached;
        List<Source> list = new ArrayList<>();
        try {
            var location = UIDatapack.class.getProtectionDomain().getCodeSource().getLocation();
            if (location != null) {
                File file = new File(location.toURI());
                if (file.isFile() && file.getName().endsWith(".jar")) {
                    list.add(new JarSource(file));
                } else {
                    // Exploded classes directory: also look at Gradle's resources output.
                    File dir = file.isDirectory() ? file : file.getParentFile();
                    for (int i = 0; i < 4 && dir != null; i++) {
                        File res = new File(dir, "resources/main");
                        if (new File(res, ROOT).isDirectory()) list.add(new DirSource(res));
                        dir = dir.getParentFile();
                    }
                    if (new File(file, ROOT).isDirectory()) list.add(new DirSource(file));
                }
            }
        } catch (Exception ignored) {
        }
        // Classpath fallback (tests / unusual launchers).
        try {
            Enumeration<URL> urls = CodeResources.class.getClassLoader().getResources(ROOT + "data");
            while (urls.hasMoreElements()) {
                URL url = urls.nextElement();
                if ("file".equals(url.getProtocol())) {
                    File dataDir = new File(new URI(url.toString()));
                    File root = dataDir.getParentFile();
                    if (root != null && root.getName().equals("nms")) {
                        list.add(new DirSource(root.getParentFile()));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        // Last resort: scan plugins/*.jar for the addon.
        File plugins = new File("plugins");
        File[] jars = plugins.listFiles((d, n) -> n.endsWith(".jar"));
        if (jars != null) {
            for (File jar : jars) {
                try (JarFile z = new JarFile(jar)) {
                    if (z.getEntry(ROOT + "data/minecraft/dimension_type/overworld.json") != null
                            || z.getEntry(ROOT + "data/ui/advancement/datapack/start.json") != null) {
                        list.add(new JarSource(jar));
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        cached = list;
        return list;
    }

    private interface Source {
        List<String> list() throws IOException;

        byte[] read(String path) throws IOException;
    }

    private static final class JarSource implements Source {
        private final File file;

        JarSource(File file) {
            this.file = file;
        }

        @Override
        public List<String> list() throws IOException {
            List<String> out = new ArrayList<>();
            try (JarFile zip = new JarFile(file)) {
                Enumeration<JarEntry> e = zip.entries();
                while (e.hasMoreElements()) {
                    JarEntry entry = e.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    if (name.startsWith(ROOT)) out.add(name);
                }
            }
            return out;
        }

        @Override
        public byte[] read(String path) throws IOException {
            try (JarFile zip = new JarFile(file)) {
                JarEntry entry = zip.getJarEntry(path);
                if (entry == null) return null;
                try (InputStream in = zip.getInputStream(entry)) {
                    return in.readAllBytes();
                }
            }
        }
    }

    private static final class DirSource implements Source {
        private final File root;

        DirSource(File root) {
            this.root = root;
        }

        @Override
        public List<String> list() throws IOException {
            List<String> out = new ArrayList<>();
            Path base = root.toPath().resolve(ROOT);
            if (!Files.isDirectory(base)) return out;
            try (Stream<Path> walk = Files.walk(base)) {
                walk.filter(Files::isRegularFile).forEach(p ->
                        out.add(ROOT + base.relativize(p).toString().replace('\\', '/')));
            }
            return out;
        }

        @Override
        public byte[] read(String path) throws IOException {
            Path p = root.toPath().resolve(path);
            return Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
        }
    }
}
