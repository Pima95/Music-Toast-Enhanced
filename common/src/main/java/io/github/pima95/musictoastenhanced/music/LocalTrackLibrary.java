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
    public static final long MAX_MEDIA_BYTES = 256L * 1024 * 1024;
    private static final int MAX_ARCHIVE_ENTRIES = 4096;
    public static boolean supportsExtension(String extension) { return AUDIO.contains(extension); }

    /** Reject linked paths and filesystem redirection; recheck on opening. */
    public static void verifyFile(Path path) throws IOException {
        Path normalized = path.toAbsolutePath().normalize();
        if (!Files.isRegularFile(normalized, NO_LINKS) || !normalized.toRealPath().equals(normalized)
                || Files.size(normalized) > MAX_MEDIA_BYTES)
            throw new IOException("Missing, linked or oversized media file");
    }
    private static final int MAX_ICON_BYTES = 4 * 1024 * 1024;
    private static final Comparator<String> NAME_ORDER = String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());

    /** A normal file or an exact entry inside a ZIP; no paths are extracted to disk. */
    public record Source(Path path, String entry) {
        public String name() { return entry == null ? path.getFileName().toString() : entry.substring(entry.lastIndexOf('/') + 1); }
        public String extension() { return LocalTrackLibrary.extension(name()); }
        public InputStream open() throws IOException {
            verifyFile(path);
            if (entry == null) {
                long size = Files.size(path);
                if (size > MAX_MEDIA_BYTES) throw new IOException("Media exceeds size limit");
                return checkedStream(Files.newInputStream(path, NO_LINKS), size, -1);
            }
            if (!safeEntry(entry)) throw new IOException("Unsafe ZIP entry");
            ZipFile zip = new ZipFile(path.toFile());
            try {
                ZipEntry member = zip.getEntry(entry);
                if (zip.size() > MAX_ARCHIVE_ENTRIES || member == null || member.isDirectory()
                        || member.getSize() < 0 || member.getSize() > MAX_MEDIA_BYTES)
                    throw new IOException("Missing or oversized ZIP member");
                if (zip.stream().filter(e -> e.getName().equals(entry)).limit(2).count() != 1)
                    throw new IOException("Ambiguous ZIP member");
                InputStream stream = zip.getInputStream(member);
                return checkedStream(new FilterInputStream(stream) {
                    @Override public void close() throws IOException {
                        try { super.close(); } finally { zip.close(); }
                    }
                }, member.getSize(), member.getCrc());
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

    /** Enforce the observed size on actual reads, not only the filesystem/ZIP header.
     * Full ZIP reads also verify CRC32 (corruption detection, not authenticity).
     * InputStream's default skip/transferTo use these bounded reads. */
    private static InputStream checkedStream(InputStream input, long size, long expectedCrc) {
        return new InputStream() {
            private long remaining = size;
            private final java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            private int end() throws IOException {
                if (input.read() != -1) throw new IOException("Media grew or exceeds declared size");
                if (expectedCrc >= 0 && crc.getValue() != expectedCrc)
                    throw new IOException("ZIP member checksum mismatch");
                return -1;
            }
            @Override public int read() throws IOException {
                if (remaining == 0) return end();
                int value = input.read();
                if (value < 0) throw new IOException("Truncated media");
                remaining--;
                if (expectedCrc >= 0) crc.update(value);
                return value;
            }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                java.util.Objects.checkFromIndexSize(off, len, b.length);
                if (len == 0) return 0;
                if (remaining == 0) return end();
                int count = input.read(b, off, (int)Math.min(len, remaining));
                if (count < 0) throw new IOException("Truncated media");
                remaining -= count;
                if (expectedCrc >= 0) crc.update(b, off, count);
                return count;
            }
            @Override public void close() throws IOException { input.close(); }
        };
    }

    public record Pack(String id, String title, boolean folder, List<Source> tracks, Source icon) {
        public Pack { tracks = List.copyOf(tracks); }
        public boolean archive() { return id.startsWith("zip:"); }
    }

    private LocalTrackLibrary() {}

    public static Path directory(Path gameDirectory) throws IOException {
        Path base = gameDirectory.toAbsolutePath().normalize();
        Files.createDirectories(base);
        Path root = base.toRealPath().resolve("tracks");
        Files.createDirectories(root);
        if (!Files.isDirectory(root, NO_LINKS) || !root.toRealPath().equals(root))
            throw new IOException("tracks is not a normal directory");
        return root;
    }

    /** Direct files, ordinary folder packs and ZIP packs. Archive members are read in place. */
    public static List<Pack> scan(Path gameDirectory) throws IOException {
        Path root = directory(gameDirectory);
        List<Pack> packs = new ArrayList<>();
        for (Path child : children(root)) {
            String name = child.getFileName().toString();
            if (name.startsWith(".mte-import-")) continue;
            if (Files.isDirectory(child, NO_LINKS)) {
                if (!child.toRealPath().equals(child.toAbsolutePath().normalize())) continue;
                List<Path> files;
                try {
                    // Ignore unrelated files before doing filesystem validation.
                    files = children(child).stream().filter(p -> {
                        String leaf = p.getFileName().toString();
                        return audio(leaf) || iconName(leaf);
                    }).filter(LocalTrackLibrary::regular).toList();
                }
                catch (IOException | SecurityException ignored) { continue; }
                var tracks = files.stream().filter(p -> audio(p.getFileName().toString()))
                        .map(p -> new Source(p, null)).toList();
                var icon = files.stream().filter(p -> iconName(p.getFileName().toString()))
                        .map(p -> new Source(p, null)).findFirst().orElse(null);
                if (!tracks.isEmpty()) packs.add(new Pack("folder:" + name, name, true, tracks, icon));
            } else if (audio(name) && regular(child)) {
                packs.add(new Pack("file:" + name, stem(name), false, List.of(new Source(child, null)), null));
            } else if (extension(name).equals("zip") && regular(child)) {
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
            if (zip.stream().map(ZipEntry::getName).distinct().count() != zip.size())
                throw new IOException("Ambiguous duplicate archive entries");
            var entries = zip.stream().filter(e -> !e.isDirectory() && safeEntry(e.getName())
                            && e.getSize() >= 0 && e.getSize() <= MAX_MEDIA_BYTES)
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
        if (name.length() > 1024 || name.isBlank() || name.startsWith("/") || name.contains("\\") || name.contains(":")
                || name.indexOf(0) >= 0) return false;
        for (String part : name.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.equals("__MACOSX")
                    || part.startsWith("._")) return false;
        return true;
    }

    private static List<Path> children(Path root) throws IOException {
        try (var stream = Files.list(root)) {
            var entries = stream.limit(MAX_ARCHIVE_ENTRIES + 1L).toList();
            if (entries.size() > MAX_ARCHIVE_ENTRIES) throw new IOException("Too many directory entries");
            return entries.stream().sorted(PATH_ORDER).toList();
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private static boolean regular(Path p) {
        try { verifyFile(p); return Files.isReadable(p); }
        catch (IOException | SecurityException e) { return false; }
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
            if (unique.size() >= 512) break;
            if (MINECRAFT.equals(id) || validLocalId(id)) unique.add(id);
        }
        return List.copyOf(unique);
    }

    private static boolean validLocalId(String id) {
        if (id == null || id.length() > 512) return false;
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
