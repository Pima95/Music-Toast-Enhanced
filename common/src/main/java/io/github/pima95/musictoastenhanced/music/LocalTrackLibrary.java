// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.IOException;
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

    public record Pack(String id, String title, boolean folder, List<Path> tracks) {
        public Pack { tracks = List.copyOf(tracks); }
    }

    private LocalTrackLibrary() {}

    public static Path directory(Path gameDirectory) throws IOException {
        Path root = gameDirectory.toAbsolutePath().normalize().resolve("tracks");
        Files.createDirectories(root);
        if (!Files.isDirectory(root, NO_LINKS)) throw new IOException("tracks is not a normal directory");
        return root;
    }

    /** Direct children are single tracks or packs; nested directories and symlinks are ignored. */
    public static List<Pack> scan(Path gameDirectory) throws IOException {
        Path root = directory(gameDirectory);
        List<Pack> packs = new ArrayList<>();
        for (Path child : children(root)) {
            String name = child.getFileName().toString();
            if (Files.isDirectory(child, NO_LINKS)) {
                List<Path> tracks = children(child).stream().filter(LocalTrackLibrary::isTrack).toList();
                if (!tracks.isEmpty()) packs.add(new Pack("folder:" + name, name, true, tracks));
            } else if (isTrack(child)) {
                packs.add(new Pack("file:" + name, name.substring(0, name.length() - 4), false, List.of(child)));
            }
        }
        return List.copyOf(packs);
    }

    private static List<Path> children(Path root) throws IOException {
        try (var stream = Files.list(root)) {
            return stream.sorted(PATH_ORDER).toList();
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private static boolean isTrack(Path p) {
        return Files.isRegularFile(p, NO_LINKS) && Files.isReadable(p)
                && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ogg");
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
        int prefix = id.startsWith("file:") ? 5 : id.startsWith("folder:") ? 7 : -1;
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
