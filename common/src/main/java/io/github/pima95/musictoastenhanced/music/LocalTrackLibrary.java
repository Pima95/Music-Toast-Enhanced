// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.IOException;
import java.io.InputStream;
import java.io.FilterInputStream;
import java.util.Set;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

/** Read-only catalog of local music, independent of Minecraft's resource pack repository. */
public final class LocalTrackLibrary {
    public static final String MINECRAFT = "minecraft";
    private static final LinkOption NO_LINKS = LinkOption.NOFOLLOW_LINKS;
    private static final Comparator<Path> PATH_ORDER = Comparator
            .comparing((Path p) -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(p -> p.getFileName().toString());

    private static final Set<String> AUDIO = Set.of("ogg", "oga", "opus", "wav", "mp3", "mp4", "mov",
            "m4a", "aac", "flac", "aiff", "aif", "wma", "webm", "mka");
    private static final Set<String> IMAGES = Set.of("png", "jpg", "jpeg", "bmp", "gif");
    private static final int MAX_ARCHIVE_ENTRIES = 10000;
    private static final int MAX_ICON_BYTES = 4 * 1024 * 1024;
    private static final Comparator<String> NAME_ORDER = String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    /** A normal file or an exact entry inside a ZIP; no paths are extracted to disk. */
    public record Source(Path path, String entry) {
        public String name() { return entry == null ? path.getFileName().toString() : entry.substring(entry.lastIndexOf('/') + 1); }
        public String extension() { return LocalTrackLibrary.extension(name()); }
        public InputStream open() throws IOException {
            if (!Files.isRegularFile(path, NO_LINKS)) throw new IOException("Missing or linked file: " + path);
            if (entry == null) return Files.newInputStream(path, NO_LINKS);
            if (!safeEntry(entry)) throw new IOException("Unsafe ZIP entry");
            ZipFile zip = new ZipFile(path.toFile());
            try {
                ZipEntry member = zip.getEntry(entry);
                if (member == null || member.isDirectory()) throw new IOException("Missing ZIP member");
                InputStream stream = zip.getInputStream(member);
                return new FilterInputStream(stream) {
                    @Override public void close() throws IOException {
                        try { super.close(); } finally { zip.close(); }
                    }
                };
            } catch (IOException | RuntimeException e) {
                zip.close();
                throw e;
            }
        }
        public byte[] readIcon() throws IOException {
            try (InputStream in = open()) {
                byte[] bytes = in.readNBytes(MAX_ICON_BYTES + 1);
                if (bytes.length > MAX_ICON_BYTES) throw new IOException("Icon exceeds 4 MiB");
                return bytes;
            }
        }
    }

    public record Pack(String id, String title, boolean folder, List<Source> tracks, Source icon) {
        public Pack { tracks = List.copyOf(tracks); }
        public boolean archive() { return id.startsWith("zip:"); }
    }

    private LocalTrackLibrary() {}

    public static Path directory(Path gameDirectory) throws IOException {
        Path root = gameDirectory.toAbsolutePath().normalize().resolve("tracks");
        Files.createDirectories(root);
        if (!Files.isDirectory(root, NO_LINKS)) throw new IOException("tracks is not a normal directory");
        return root;
    }

    /** Direct files, ordinary folder packs and ZIP packs. Archive members are read in place. */
    public static List<Pack> scan(Path gameDirectory) throws IOException {
        Path root = directory(gameDirectory);
        List<Pack> packs = new ArrayList<>();
        for (Path child : children(root)) {
            String name = child.getFileName().toString();
            if (Files.isDirectory(child, NO_LINKS)) {
                var files = children(child).stream().filter(LocalTrackLibrary::regular).toList();
                var tracks = files.stream().filter(p -> audio(p.getFileName().toString()))
                        .map(p -> new Source(p, null)).toList();
                var icon = files.stream().filter(p -> iconName(p.getFileName().toString()))
                        .map(p -> new Source(p, null)).findFirst().orElse(null);
                if (!tracks.isEmpty()) packs.add(new Pack("folder:" + name, name, true, tracks, icon));
            } else if (regular(child) && audio(name)) {
                packs.add(new Pack("file:" + name, stem(name), false, List.of(new Source(child, null)), null));
            } else if (regular(child) && extension(name).equals("zip")) {
                try {
                    Pack pack = scanArchive(child);
                    if (pack != null) packs.add(pack);
                } catch (IOException | IllegalArgumentException ignored) {
                    // One damaged archive must not hide otherwise valid local packs.
                }
            }
        }
        return List.copyOf(packs);
    }

    private static Pack scanArchive(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            if (zip.size() > MAX_ARCHIVE_ENTRIES) throw new IOException("Too many archive entries");
            var entries = zip.stream().filter(e -> !e.isDirectory() && safeEntry(e.getName()))
                    .map(ZipEntry::getName).distinct().sorted(NAME_ORDER).toList();
            var tracks = entries.stream().filter(LocalTrackLibrary::audio)
                    .map(e -> new Source(archive, e)).toList();
            if (tracks.isEmpty()) return null;
            // Prefer a root icon; otherwise the first matching image in a nested directory.
            var icon = entries.stream().filter(LocalTrackLibrary::iconName)
                    .sorted(Comparator.comparingInt((String e) -> e.split("/").length).thenComparing(NAME_ORDER))
                    .map(e -> new Source(archive, e)).findFirst().orElse(null);
            String name = archive.getFileName().toString();
            return new Pack("zip:" + name, stem(name), true, tracks, icon);
        }
    }

    private static boolean safeEntry(String name) {
        if (name.isBlank() || name.startsWith("/") || name.contains("\\") || name.contains(":")
                || name.indexOf(0) >= 0) return false;
        for (String part : name.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.equals("__MACOSX")
                    || part.startsWith("._")) return false;
        return true;
    }

    private static List<Path> children(Path root) throws IOException {
        try (var stream = Files.list(root)) {
            return stream.sorted(PATH_ORDER).toList();
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private static boolean regular(Path p) {
        return Files.isRegularFile(p, NO_LINKS) && Files.isReadable(p);
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String stem(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static boolean audio(String name) { return AUDIO.contains(extension(name)); }
    private static boolean iconName(String name) {
        String leaf = name.substring(name.lastIndexOf('/') + 1);
        return IMAGES.contains(extension(leaf)) && stem(leaf).toLowerCase(Locale.ROOT).contains("item");
    }

    /** Every selected entry is a source pack, including a root-level single file. */
    public static List<Pack> selectedPacks(List<Pack> catalog, List<String> selected) {
        var byId = new java.util.HashMap<String, Pack>();
        for (Pack pack : catalog) byId.put(pack.id(), pack);
        var result = new ArrayList<Pack>();
        for (String id : normalizeSelection(selected)) {
            Pack pack = byId.get(id);
            if (pack != null) result.add(pack);
        }
        return List.copyOf(result);
    }

    public static List<String> normalizeSelection(List<String> ids) {
        var unique = new LinkedHashSet<String>();
        if (ids != null) for (String id : ids) {
            if (MINECRAFT.equals(id) || validLocalId(id)) unique.add(id);
        }
        return List.copyOf(unique);
    }

    private static boolean validLocalId(String id) {
        if (id == null) return false;
        int prefix = id.startsWith("file:") ? 5 : id.startsWith("folder:") ? 7 : id.startsWith("zip:") ? 4 : -1;
        if (prefix < 0 || id.length() <= prefix) return false;
        String name = id.substring(prefix);
        return !name.equals(".") && !name.equals("..") && !name.contains("/") && !name.contains("\\")
                && name.indexOf(0) < 0;
    }

    /** Base64 per identifier avoids delimiter collisions, preserves Unicode and order. */
    public static String serializeSelection(List<String> ids) {
        return normalizeSelection(ids).stream().map(id -> Base64.getUrlEncoder().withoutPadding()
                .encodeToString(id.getBytes(StandardCharsets.UTF_8))).collect(java.util.stream.Collectors.joining(","));
    }

    public static List<String> parseSelection(String encoded) {
        List<String> ids = new ArrayList<>();
        if (encoded != null && !encoded.isBlank()) for (String token : encoded.split(",")) {
            try { ids.add(new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8)); }
            catch (IllegalArgumentException ignored) { }
        }
        return normalizeSelection(ids);
    }
}
