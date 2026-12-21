// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.List;

/** Dependency-free regression checks, run by the musicHistoryTest Gradle task. */
public final class MusicControllerTest {
    private static final MusicTrack A = new MusicTrack("minecraft:music.game", "minecraft:music/a", "minecraft:sounds/music/a.ogg");
    private static final MusicTrack B = new MusicTrack("minecraft:music.game", "minecraft:music/b", "minecraft:sounds/music/b.ogg");

    private static void testTransportDeadline() {
        // Loopback fixture only: never bypass the production public-address policy.
        try (var listener = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress());
             var client = new java.net.Socket(listener.getInetAddress(), listener.getLocalPort());
             var peer = listener.accept()) {
            client.setSoTimeout(3000);
            var watchdog = SafeMediaUrl.armDeadline(client, System.nanoTime() + 100_000_000L);
            try {
                client.getInputStream().read();
                throw new AssertionError("Blocked read did not fail");
            } catch (java.net.SocketException expected) {
                check(client.isClosed(), "deadline closed blocked socket");
            } finally { watchdog.cancel(false); }
            try (var unused = new java.net.Socket()) {
                var canceled = SafeMediaUrl.armDeadline(unused, System.nanoTime() + 60_000_000_000L);
                check(canceled.cancel(false), "deadline cancellation");
                check(!unused.isClosed(), "cancel leaves socket alone");
            }
        } catch (java.io.IOException e) { throw new AssertionError("deadline fixture", e); }
        try {
            var uri = SafeMediaUrl.parse("https://media.example.org/track.ogg");
            String prefix = "HTTP/1.1 200 OK\r\nContent-Type: audio/ogg\r\nTransfer-Encoding: chunked\r\n\r\n";
            byte[] chunks = (prefix + "1\r\nx\r\n".repeat(65537) + "0\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            try {
                SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream(chunks), java.io.OutputStream.nullOutputStream(),
                        128 * 1024, System.nanoTime() + 30_000_000_000L);
                throw new AssertionError("Excessive chunk count accepted");
            } catch (java.io.IOException expected) {
                check(expected.getMessage().contains("Too many HTTP chunks"), "chunk count limit");
            }
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        System.out.println("Transport deadline and chunk-count checks passed");
    }
    private static void testTransportFramingLimits() {
        try {
            var uri = SafeMediaUrl.parse("https://media.example.org/track.ogg");
            long now = 123456789L;
            long seconds = java.util.concurrent.TimeUnit.SECONDS.toNanos(1);
            check(SafeMediaUrl.transferDeadline(now, now + 3 * seconds) == now + 3 * seconds,
                    "transfer shares remaining import deadline");
            check(SafeMediaUrl.transferDeadline(now, now + 120 * seconds) == now + 60 * seconds,
                    "per-transfer deadline remains sixty seconds");
            check(SafeMediaUrl.transferDeadline(now, now - 1) == now, "expired import cannot start transfer");
            String prefix = "HTTP/1.1 200 OK\r\nContent-Type: audio/ogg\r\nTransfer-Encoding: chunked\r\n\r\n";
            String fragments = prefix + "1\r\nx\r\n".repeat(65536) + "0\r\n\r\n";
            var out = new java.io.ByteArrayOutputStream();
            long count = SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream(
                    fragments.getBytes(java.nio.charset.StandardCharsets.US_ASCII)), out, 65536,
                    System.nanoTime() + 30 * seconds);
            check(count == 65536 && out.size() == 65536, "valid maximum chunk count");
            for (String invalid : List.of(
                    prefix.replace("HTTP/1.1", "HTTP/1.0") + "1\r\nx\r\n0\r\n\r\n",
                    prefix + "1\r\nx\r\n0\r\nContent-Length: 1\r\n\r\n",
                    prefix + "1\r\nx\r\n0\r\ninvalid trailer\r\n\r\n")) {
                try {
                    SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream(
                            invalid.getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
                            java.io.OutputStream.nullOutputStream(), 16, System.nanoTime() + 5 * seconds);
                    throw new AssertionError("Invalid response framing accepted");
                } catch (java.io.IOException expected) {}
            }
            String overhead = prefix + ("1;x=" + "a".repeat(1000) + "\r\nx\r\n").repeat(8500) + "0\r\n\r\n";
            try {
                SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream(
                        overhead.getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
                        java.io.OutputStream.nullOutputStream(), 16384, System.nanoTime() + 30 * seconds);
                throw new AssertionError("Excessive framing accepted");
            } catch (java.io.IOException expected) {
                check(expected.getMessage().contains("chunk framing too large"), "aggregate chunk framing cap");
            }
            byte[] malformed = (uri + "\n#bad").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            malformed[malformed.length - 1] = (byte)0xff;
            try {
                SafeMediaUrl.parsePlaylist(uri, malformed);
                throw new AssertionError("Invalid UTF-8 accepted");
            } catch (java.nio.charset.CharacterCodingException expected) {}
            // Already-expired deadline: no DNS or connection should be attempted.
            try {
                SafeMediaUrl.download(uri, java.io.OutputStream.nullOutputStream(), 16, System.nanoTime() - 1);
                throw new AssertionError("Expired import started a download");
            } catch (java.net.SocketTimeoutException expected) {}
            System.out.println("Shared import deadline and HTTP framing budget checks passed");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void testCompactPlacement() {
        var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS
                .withCorner(io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.TOP_RIGHT);
        var title = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.compactPlacement(prefs, true, 0, List.of(), 480, 250);
        check(title.x() == 0 && title.y() == 0 && title.height() == 30, "title fixed upper left");
        var game = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.compactPlacement(prefs, false, 51, List.of(), 480, 250);
        check(game.x() == 360 && game.y() == 51 && game.height() == 30, "compact immediately below potion rows");
        var bounds = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(game.x(), game.y(), game.width(), game.height());
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.compactStackOffset(bounds, 480, 160, true) == 81, "native stack touches compact bottom");
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.compactStackOffset(null, 480, 160, true) == 0, "no visible panel no offset");
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.compactPlacement(prefs, false, 51, List.of(), 480, 200) == null, "short screen preserves native stack");
    }
    private static void testCompactPreferencesAndAnimation() {
        var p = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        check(p.titleToast() && !p.gameplayToast(), "default compact toast switches");
        var changed = p.withTitleToast(false).withGameplayToast(true).withShuffle(false)
                .withCorner(io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.BOTTOM_RIGHT);
        check(!changed.titleToast() && changed.gameplayToast(), "other options preserve compact switches");
        check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(
                io.github.pima95.musictoastenhanced.gui.ToastPreferences.serialize(changed)).equals(changed), "compact preferences round trip");
        var slide = new io.github.pima95.musictoastenhanced.gui.CompactToastAnimation();
        check(slide.update(true, 0) == 0, "starts hidden");
        check(slide.update(true, 600) == 1, "fully shown");
        check(slide.update(false, 900) > 0, "slides out");
        check(slide.update(false, 1200) == 0, "hidden between tracks");
        check(slide.update(true, 1800) == 1, "shows again");
    }
    private static void testToastFold() {
        var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        for (var corner : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.values())
            for (var size : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.values()) {
                var layout = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(
                        prefs.withCorner(corner).withSize(size), 500, 300);
                var fold = new io.github.pima95.musictoastenhanced.gui.MusicToastFold();
                var tab = fold.update(layout, 500, false, 0);
                int expected = switch (size) { case SMALL -> 10; case MEDIUM -> 12; case LARGE -> 14; };
                check(tab.collapsed() && tab.visible().width() == expected, "size-specific idle tab");
                check(tab.toggleAt(tab.visible().x(), tab.visible().y()), "whole tab reopens");
                check(!tab.toggleAt(layout.x() - 1, layout.y()), "no invisible hitbox");
                check(tab.pointsLeft() == corner.right(), "idle arrow points inward");
                fold.update(layout, 500, true, 0);
                var opened = fold.update(layout, 500, true, 240);
                check(opened.expanded() && opened.visible().width() == size.width(), "opens on new music");
                check(opened.pointsLeft() != corner.right(), "open arrow points toward edge");
                fold.toggle();
                var partial = fold.update(layout, 500, true, 360);
                check(partial.visible().width() > expected && partial.visible().width() < size.width(), "animated close");
                check(partial.visible().x() >= layout.x()
                        && partial.visible().x() + partial.visible().width() <= layout.x() + layout.width(),
                        "animation stays within safe anchor");
                fold.toggle();
                check(fold.update(layout, 500, true, 480).expanded(), "reversible animation");
                fold.update(layout, 500, false, 480);
                check(fold.update(layout, 500, false, 720).collapsed(), "song end leaves tab");
                fold.toggle();
                check(fold.update(layout, 500, false, 960).expanded(), "idle manual reopen");
                fold.toggle();
                check(fold.update(layout, 500, false, 1200).collapsed(), "manual collapse");
                check(fold.update(layout, 500, true, 1440).collapsed(), "manual choice survives new track");
            }
        System.out.println("Toast fold geometry, idle tab, directions and reversible animation passed");
    }
    private static void testToastPeek() {
        var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        for (var corner : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.values())
            for (var size : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.values()) {
                var layout = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(
                        prefs.withCorner(corner).withSize(size), 500, 300);
                var fold = new io.github.pima95.musictoastenhanced.gui.MusicToastFold();
                var rest = fold.update(layout, 500, false, 0);
                int base = rest.visible().width();
                check(!rest.arrowFits(), "resting tab has no crowded arrow");
                int x = rest.visible().x() + base / 2, y = rest.visible().y() + 5;
                var mid = fold.update(layout, 500, false, 70, x, y);
                check(mid.visible().width() > base && mid.visible().width() < base + 12, "animated peek");
                var peek = fold.update(layout, 500, false, 140, x, y);
                check(peek.collapsed() && peek.visible().width() == base + 12 && peek.arrowFits(), "hover only reveals tab");
                var a = peek.arrow();
                check(a.x() - peek.visible().x() >= 5
                        && peek.visible().x() + peek.visible().width() - a.x() - a.width() >= 5,
                        "peek arrow has lateral margin");
                check(a.y() - layout.y() >= 5, "peek arrow has top margin");
                int ax = a.x() + a.width() / 2, ay = a.y() + a.height() / 2;
                check(peek.toggleAt(ax, ay), "revealed arrow clickable");
                check(fold.update(layout, 500, false, 160, ax, ay).visible().width() == base + 12,
                        "moving onto revealed arrow retains peek");
                fold.update(layout, 500, false, 300, -1, -1);
                check(fold.update(layout, 500, false, 301).visible().width() == base, "mouse exit retracts tab");
                peek = fold.update(layout, 500, false, 441, x, y);
                check(peek.arrowFits(), "peek can reopen");
                fold.toggle();
                var first = fold.update(layout, 500, false, 451, x, y);
                check(first.visible().width() >= peek.visible().width(), "click never retracts first");
                var full = fold.update(layout, 500, false, 691, x, y);
                check(full.expanded() && full.arrowFits(), "click fully opens");
                check(full.arrow().x() - layout.x() >= 5
                        && layout.x() + layout.width() - full.arrow().x() - full.arrow().width() >= 5,
                        "open arrow has lateral margin");
                check(full.visible().x() >= layout.x()
                        && full.visible().x() + full.visible().width() <= layout.x() + layout.width(),
                        "peek and open stay inside safe anchor");
            }
        System.out.println("Toast hover peek and inset arrow checks passed");
    }
    private static void testDuckEnvelope() {
        var envelope = new MusicDuckState();
        check(envelope.gain() == 1F, "initial full gain");
        for (int i = 0; i < 10; i++) envelope.tick(false, true);
        check(Math.abs(envelope.gain() - .2F) < .001F, "record duck");
        for (int i = 0; i < 20; i++) envelope.tick(false, false);
        check(envelope.gain() == 1F, "record release");
        envelope.tick(true, false);
        for (int i = 0; i < 20; i++) envelope.tick(false, false);
        check(Math.abs(envelope.gain() - .2F) < .001F, "note hold");
        for (int i = 0; i < 40; i++) envelope.tick(false, false);
        check(envelope.gain() == 1F, "note release");
        envelope.tick(true, true);
        envelope.reset();
        check(envelope.gain() == 1F, "world reset");
    }

    private static void testHistoryLimit() {
        check(MusicController.HISTORY_CAPACITY == 16, "production history limit");
        var controller = new MusicController(MusicController.HISTORY_CAPACITY);
        var tracks = new java.util.ArrayList<MusicTrack>();
        for (int i = 0; i < 20; i++) {
            var track = new MusicTrack(A.eventId(), "test:track/" + i, "test:sounds/" + i + ".ogg");
            tracks.add(track);
            controller.observe(new Object(), track);
        }
        check(controller.history().equals(tracks.subList(4, 20)), "last sixteen actual plays retained");
        for (int i = 18; i >= 4; i--) {
            var target = controller.previousTarget(A.eventId());
            check(target != null && target.track().equals(tracks.get(i)), "bounded previous order");
            var instance = new Object();
            controller.expectReplay(instance, target);
            controller.observe(instance, target.track());
        }
        check(controller.previousTarget(A.eventId()) == null, "previous cannot exceed sixteen entries");
        check(controller.forwardTarget(A.eventId()).track().equals(tracks.get(5)), "forward after eviction");
        check(controller.history().size() == 16, "replays do not exceed cap");
        // Preserve distinct play events, not duplicate ticks, as before.
        controller.observe(new Object(), tracks.get(4));
        check(controller.history().getLast().equals(tracks.get(4)), "actual repeat recorded");
    }

    private static void testImportStaging() {
        java.nio.file.Path root = null;
        try {
            root = java.nio.file.Files.createTempDirectory("mte-stage-test").toRealPath();
            var clean = new ImportStage(root);
            try (clean) {
                try (var out = clean.create(clean.directory.resolve("input.ogg"))) { out.write(1); }
                try (var out = clean.create(clean.result.resolve("track.ogg"))) { out.write(2); }
            }
            check(!java.nio.file.Files.exists(clean.directory), "ordinary staging cleanup");
            var preserve = new ImportStage(root);
            var unknown = preserve.result.resolve("personal.txt");
            var nested = preserve.result.resolve("unexpected");
            var own = preserve.result.resolve("own.ogg");
            try (preserve) {
                try (var out = preserve.create(own)) { out.write(1); }
                java.nio.file.Files.writeString(unknown, "keep");
                java.nio.file.Files.createDirectory(nested);
                java.nio.file.Files.writeString(nested.resolve("personal.txt"), "keep");
                try (var out = preserve.create(unknown)) { throw new AssertionError("existing file opened"); }
                catch (java.nio.file.FileAlreadyExistsException expected) {}
            }
            check(!java.nio.file.Files.exists(own), "only owned stage output removed");
            check(java.nio.file.Files.readString(unknown).equals("keep")
                    && java.nio.file.Files.readString(nested.resolve("personal.txt")).equals("keep"), "unexpected staging data preserved");
            check(DirectMediaImport.addWithinLimit(9, 1, 10) == 10, "quota exact boundary");
            for (long bytes : new long[]{2, Long.MAX_VALUE, -1}) {
                try { DirectMediaImport.addWithinLimit(9, bytes, 10); throw new AssertionError("quota exceeded"); }
                catch (java.io.IOException expected) {}
            }
            var published = new ImportStage(root);
            var destination = root.resolve("published");
            try (published) {
                try (var out = published.create(published.result.resolve("track.ogg"))) { out.write(3); }
                java.nio.file.Files.move(published.result, destination);
            }
            check(java.nio.file.Files.isRegularFile(destination.resolve("track.ogg"))
                    && !java.nio.file.Files.exists(published.directory), "publication remains intact");
            System.out.println("Import staging ownership and quota checks passed");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        finally {
            if (root != null) try (var files = java.nio.file.Files.walk(root)) {
                for (var file : files.sorted(java.util.Comparator.reverseOrder()).toList())
                    java.nio.file.Files.deleteIfExists(file);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
    }

    private static void testImportedDeletion() {
        java.nio.file.Path game = null;
        try {
            game = java.nio.file.Files.createTempDirectory("mte-delete-test");
            var root = LocalTrackLibrary.directory(game);
            var file = root.resolve("MTE-song-1234abcd.ogg");
            java.nio.file.Files.writeString(file, "fixture");
            check(ImportedMedia.isImported("file:" + file.getFileName()), "legacy imported single");
            check(!ImportedMedia.isImported("file:manual.ogg"), "manual audio");
            check(!ImportedMedia.isImported("folder:../MTE-song-1234abcd"), "no arbitrary path");
            check(!ImportedMedia.isImported("zip:MTE-song-1234abcd.zip"), "no archives");
            String fileId = "file:" + file.getFileName();
            check(!ImportedMedia.registered(game, fileId), "legacy name alone is not provenance");
            try { ImportedMedia.delete(game, fileId); throw new AssertionError("unregistered file deleted"); }
            catch (java.io.IOException expected) {}
            check(java.nio.file.Files.exists(file), "legacy protected");
            ImportedMedia.register(root, fileId, file);
            check(ImportedMedia.registered(game, fileId), "registered import");
            java.nio.file.Files.writeString(file, "changed");
            try { ImportedMedia.delete(game, fileId); throw new AssertionError("changed file deleted"); }
            catch (java.io.IOException expected) {}
            check(java.nio.file.Files.exists(file), "modified file protected");
            java.nio.file.Files.writeString(file, "fixture");
            ImportedMedia.delete(game, fileId);
            check(!java.nio.file.Files.exists(file), "remove imported single");
            var folder = java.nio.file.Files.createDirectory(root.resolve("MTE-album-abcd1234"));
            var member = java.nio.file.Files.writeString(folder.resolve("01 - song.ogg"), "fixture");
            ImportedMedia.register(root, "folder:" + folder.getFileName(), folder);
            var extra = java.nio.file.Files.writeString(folder.resolve("personal.txt"), "preserve");
            try {
                ImportedMedia.delete(game, "folder:" + folder.getFileName());
                throw new AssertionError("manual content was not protected");
            } catch (java.io.IOException expected) {}
            check(java.nio.file.Files.exists(extra) && java.nio.file.Files.exists(member), "preflight protects entire mixed folder");
            java.nio.file.Files.delete(extra);
            ImportedMedia.delete(game, "folder:" + folder.getFileName());
            check(!java.nio.file.Files.exists(folder), "remove imported playlist");
            var manual = java.nio.file.Files.writeString(root.resolve("manual.ogg"), "preserve");
            try {
                ImportedMedia.delete(game, "file:manual.ogg");
                throw new AssertionError("manual audio deleted");
            } catch (java.io.IOException expected) {}
            check(java.nio.file.Files.exists(manual), "manual track preserved");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        finally {
            if (game != null) try (var files = java.nio.file.Files.walk(game)) {
                for (var file : files.sorted(java.util.Comparator.reverseOrder()).toList())
                    java.nio.file.Files.deleteIfExists(file);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
    }

    /** Small disposable fixtures only. No real library or external endpoints touched. */
    private static void testCheckedMediaReads() {
        java.nio.file.Path game = null;
        try {
            game = java.nio.file.Files.createTempDirectory("mte-media-read-test");
            var root = LocalTrackLibrary.directory(game);
            var file = java.nio.file.Files.writeString(root.resolve("sample.ogg"), "sample");
            var source = new LocalTrackLibrary.Source(file, null);
            try (var in = source.open()) {
                check(in.readAllBytes().length == 6, "ordinary complete read");
            }
            try (var in = source.open()) {
                java.nio.file.Files.writeString(file, "more", java.nio.file.StandardOpenOption.APPEND);
                try { in.readAllBytes(); throw new AssertionError("growing source accepted"); }
                catch (java.io.IOException expected) {}
            }
            try (var in = source.open()) {
                java.nio.file.Files.writeString(file, "x");
                try { in.readAllBytes(); throw new AssertionError("truncated source accepted"); }
                catch (java.io.IOException expected) {}
            }
            var archive = root.resolve("Album.zip");
            byte[] data = "MTE-test-payload".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            var crc = new java.util.zip.CRC32();
            crc.update(data);
            try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(archive))) {
                var member = new java.util.zip.ZipEntry("track.ogg");
                member.setMethod(java.util.zip.ZipEntry.STORED);
                member.setSize(data.length);
                member.setCompressedSize(data.length);
                member.setCrc(crc.getValue());
                zip.putNextEntry(member);
                zip.write(data);
                zip.closeEntry();
            }
            var zipped = new LocalTrackLibrary.Source(archive, "track.ogg");
            try (var in = zipped.open()) {
                check(java.util.Arrays.equals(in.readAllBytes(), data), "complete ZIP member");
            }
            byte[] contents = java.nio.file.Files.readAllBytes(archive);
            int position = new String(contents, java.nio.charset.StandardCharsets.ISO_8859_1)
                    .indexOf("MTE-test-payload");
            check(position >= 0, "stored fixture payload located");
            contents[position] ^= 1;
            java.nio.file.Files.write(archive, contents);
            try (var in = zipped.open()) {
                in.readAllBytes();
                throw new AssertionError("damaged ZIP member accepted");
            } catch (java.io.IOException expected) {}
            var over = root.resolve("oversized-entry-count.zip");
            try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(over))) {
                for (int i = 0; i < 4097; i++) {
                    zip.putNextEntry(new java.util.zip.ZipEntry("song-" + i + ".ogg"));
                    zip.closeEntry();
                }
            }
            check(LocalTrackLibrary.scan(game).stream().noneMatch(p -> p.id().equals("zip:" + over.getFileName())),
                    "over-limit archive skipped");
            try (var in = new LocalTrackLibrary.Source(over, "song-0.ogg").open()) {
                throw new AssertionError("over-limit archive opened");
            } catch (java.io.IOException expected) {}
            System.out.println("Checked media reads: size, CRC and ZIP entry-count regressions passed");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        finally {
            if (game != null) try (var files = java.nio.file.Files.walk(game)) {
                for (var file : files.sorted(java.util.Comparator.reverseOrder()).toList())
                    java.nio.file.Files.deleteIfExists(file);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
    }

    /** Deterministic, offline robustness corpus, not an external network test. */
    private static void testBoundedParserInputs() {
        for (byte[] invalid : List.of(new byte[0], new byte[4 * 1024 * 1024 + 1])) {
            try {
                io.github.pima95.musictoastenhanced.gui.PackIconImage.decode(invalid);
                throw new AssertionError("Invalid icon size accepted");
            } catch (java.io.IOException expected) { }
        }
        var random = new java.util.Random(8026);
        for (int i = 0; i < 2000; i++) {
            byte[] input = new byte[random.nextInt(512)];
            random.nextBytes(input);
            try {
                var uri = SafeMediaUrl.parse(new String(input, java.nio.charset.StandardCharsets.UTF_8));
                check("https".equalsIgnoreCase(uri.getScheme()), "accepted input must be HTTPS");
            } catch (java.io.IOException expected) {}
            try {
                double duration = io.github.pima95.musictoastenhanced.audio.OggVorbisDuration.read(
                        new java.io.ByteArrayInputStream(input));
                check(Double.isNaN(duration) || (Double.isFinite(duration) && duration > 0),
                        "malformed Ogg duration is bounded or rejected");
            } catch (java.io.IOException expected) {}
        }
        System.out.println("Offline parser robustness: 2000 deterministic inputs");
    }

    private static void testHttpFraming() {
        try {
            var uri = SafeMediaUrl.parse("https://media.example.org/track.ogg");
            String prefix = "HTTP/1.1 200 OK\r\nContent-Type: audio/ogg\r\n";
            for (String response : List.of(
                    prefix + "Content-Length: 4\r\n\r\nOggS",
                    prefix + "Connection: close\r\n\r\nOggS",
                    prefix + "Transfer-Encoding: chunked\r\n\r\n4;ext=1\r\nOggS\r\n0\r\nX-Trace: ok\r\n\r\n")) {
                var out = new java.io.ByteArrayOutputStream();
                long n = SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream(
                        response.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)), out, 16,
                        System.nanoTime() + 5_000_000_000L);
                check(n == 4 && out.toString(java.nio.charset.StandardCharsets.US_ASCII).equals("OggS"), "HTTP body framing");
            }
            for (String bad : List.of(prefix + "Content-Length: 20\r\n\r\nOggS",
                    prefix + "Content-Length: 4\r\nTransfer-Encoding: chunked\r\n\r\nOggS",
                    prefix + "Transfer-Encoding: chunked\r\n\r\n0\r\n\r\n",
                    prefix + "\r\n01234567890123456789",
                    "HTTP/1.1 302 Found\r\nLocation: https://other.example.org/track.ogg\r\n\r\n")) {
                try {
                    SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream(bad.getBytes(java.nio.charset.StandardCharsets.US_ASCII)),
                            new java.io.ByteArrayOutputStream(), 16, System.nanoTime() + 5_000_000_000L);
                    throw new AssertionError("Invalid response accepted");
                } catch (java.io.IOException expected) {}
            }
            try {
                SafeMediaUrl.readResponse(uri, new java.io.ByteArrayInputStream("HTTP/1.1 403 Forbidden\r\n\r\n".getBytes()),
                        new java.io.ByteArrayOutputStream(), 16, System.nanoTime() + 5_000_000_000L);
                throw new AssertionError("403 accepted");
            } catch (SafeMediaUrl.HttpStatusException e) { check(e.status() == 403, "safe status diagnostic"); }
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void testImportPolicy() {
        try {
            var good = SafeMediaUrl.parse("https://media.example.org/track.ogg");
            check(SafeMediaUrl.extension(good).equals("ogg"), "direct extension");
            for (String bad : List.of("file:///tmp/song.ogg", "http://example.org/song.ogg",
                    "https://user@example.org/song.ogg", "https://127.0.0.1/song.ogg",
                    "https://host.local/song.ogg", "https://example.org:8080/song.ogg",
                    "https://example.org/song.exe", "https://example.org/song.ogg#x")) {
                try { SafeMediaUrl.parse(bad); throw new AssertionError("accepted invalid URL"); }
                catch (java.io.IOException expected) {}
            }
            for (String ip : List.of("127.0.0.1","10.0.0.1","169.254.169.254","192.168.1.1",
                    "172.16.0.1","100.64.0.1","198.18.0.1","192.0.2.1","224.0.0.1","::1"))
                check(!SafeMediaUrl.publicAddress(java.net.InetAddress.getByName(ip)), "private or reserved blocked");
            check(SafeMediaUrl.publicAddress(java.net.InetAddress.getByName("8.8.8.8")), "public IPv4");
            var list = SafeMediaUrl.parsePlaylist(good, ("#EXTM3U\n" + good + "\n"
                    + "https://media.example.org/other.mp3\n" + good).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            check(list.size() == 2, "static playlist unique ordered items");
            for (String bad : List.of("#EXT-X-VERSION:3\n" + good, "file:///tmp/song.ogg",
                    "https://media.example.org/other.m3u", "../song.ogg")) {
                try { SafeMediaUrl.parsePlaylist(good, bad.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    throw new AssertionError("accepted unsafe playlist"); }
                catch (java.io.IOException expected) {}
            }
            check(io.github.pima95.musictoastenhanced.audio.JavaAudioDecoder.format("mp3").equals("mp3"), "Java MP3 decoder allowed");
            check(io.github.pima95.musictoastenhanced.audio.JavaAudioDecoder.format("flac").equals("flac"), "Java FLAC decoder allowed");
            check(io.github.pima95.musictoastenhanced.audio.JavaAudioDecoder.format("aif").equals("aiff"), "Java AIFF format normalized");
            for (String unsupported : List.of("mov", "mp4", "m4a", "aac", "opus", "m3u")) {
                try { io.github.pima95.musictoastenhanced.audio.JavaAudioDecoder.format(unsupported);
                    throw new AssertionError("unsupported format allowed: " + unsupported); }
                catch (java.io.IOException expected) {}
            }
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void testLocalStartPolicy() {
        check(LocalStartPolicy.wake(true, false, true, true, false, true), "new ready catalog wakes scheduler");
        check(LocalStartPolicy.wake(true, true, true, false, false, true), "unmute wakes idle scheduler");
        check(LocalStartPolicy.wake(true, true, true, true, true, true), "enter world with ready catalog");
        check(!LocalStartPolicy.wake(true, true, true, true, false, true), "normal idle delay preserved");
        check(!LocalStartPolicy.wake(true, false, false, true, false, true), "mute prevents wake");
        check(!LocalStartPolicy.wake(true, false, true, true, true, false), "never interrupts current track");
        check(!LocalStartPolicy.wake(false, false, true, false, true, true), "no playable catalog");
        check(LocalStartPolicy.nativeEligible(true, true, true, true), "native context playable");
        check(!LocalStartPolicy.nativeEligible(true, false, true, true), "silent biome excluded");
        check(!LocalStartPolicy.nativeEligible(true, true, false, true), "zero context gain excluded");
        check(!LocalStartPolicy.nativeEligible(true, true, true, false), "missing native event excluded");
        check(!LocalStartPolicy.nativeEligible(false, true, true, true), "disabled native pack excluded");
    }

    private static void testPlaybackOrder() {
        var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        check(prefs.shuffle(), "legacy config defaults to shuffle");
        var orderedPrefs = prefs.withShuffle(false).withMusicPacks(List.of("folder:album", LocalTrackLibrary.MINECRAFT, "file:solo.ogg"));
        check(!orderedPrefs.shuffle(), "pack update preserves ordered mode");
        check(!orderedPrefs.withAccent(0x123456).withSize(io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.SMALL)
                .withInventory(true).withSavedColors(List.of(0x123456)).withMinecraftPackEnabled(false).shuffle(), "other settings preserve mode");
        check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(
                io.github.pima95.musictoastenhanced.gui.ToastPreferences.serialize(orderedPrefs)).equals(orderedPrefs), "mode persists");
        var tracks = java.util.Map.of("folder:album", List.of("a", "b"), "file:solo.ogg", List.of("c"));
        var sequence = PlaybackSequence.ordered(orderedPrefs.musicPackOrder(), tracks, LocalTrackLibrary.MINECRAFT, "native", true);
        check(sequence.equals(List.of("a", "b", "native", "c")), "ordered packs and native slot");
        check(PlaybackSequence.next(sequence, null).equals("a"), "start at first");
        check(PlaybackSequence.next(sequence, "a").equals("b"), "folder order");
        check(PlaybackSequence.next(sequence, "b").equals("native"), "native slot");
        check(PlaybackSequence.next(sequence, "c").equals("a"), "wrap to beginning");
        var revised = PlaybackSequence.ordered(List.of("file:solo.ogg", "folder:album", LocalTrackLibrary.MINECRAFT), tracks,
                LocalTrackLibrary.MINECRAFT, "native", false);
        check(revised.equals(List.of("c", "a", "b")), "reorder and native disabled");
        check(PlaybackSequence.next(revised, "b").equals("c"), "follow revised order");
        check(PlaybackSequence.next(revised, "missing").equals("c"), "removed previous track");
        check(PlaybackSequence.next(List.<String>of(), "a") == null, "empty sequence");
    }

    private static void testShuffleAndHeaders() {
        var shuffle = new ShuffleCycle<String>(new java.util.Random(42));
        var tracks = List.of("folder/a", "folder/b", "zip/c", "single/d");
        String previous = null;
        boolean changedOrder = false;
        for (int cycle = 0; cycle < 12; cycle++) {
            var order = new java.util.ArrayList<String>();
            for (int i = 0; i < tracks.size(); i++) {
                String choice = shuffle.choose(tracks);
                check(choice != null && !choice.equals(previous), "shuffle avoids immediate repeat");
                check(!order.contains(choice), "each local track once per cycle");
                shuffle.started(choice);
                order.add(choice);
                previous = choice;
            }
            changedOrder |= !order.equals(tracks);
            check(new java.util.HashSet<>(order).equals(new java.util.HashSet<>(tracks)), "all selected local sources played");
        }
        check(changedOrder, "not fixed catalog order");
        check(shuffle.choose(List.of("one")).equals("one"), "one-track library");
        shuffle.started("one");
        check(shuffle.choose(List.of("one")).equals("one"), "single track repeats");
        check(shuffle.choose(List.of()) == null, "empty library");
        var revised = new ShuffleCycle<String>(new java.util.Random(7));
        String first = revised.choose(tracks);
        revised.started(first);
        revised.retain(tracks);
        check(!revised.choose(tracks).equals(first), "unchanged refresh retains shuffle progress");
        check(revised.choose(List.of("new")).equals("new"), "removed tracks cannot be chosen");
        var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        for (var size : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.values()) {
            var layout = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(prefs.withSize(size), 500, 300);
            check(layout.showsHeader(-1, -1), "note and title visible outside hover");
            boolean small = size == io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.SMALL;
            check(layout.showsHeader(layout.x() + 1, layout.y() + 1) != small, "compact header hidden on hover only");
            check(layout.noteX() + 16 <= layout.titleX(), "note clear of title");
            check(layout.titleX() + layout.titleWidth() <= layout.width() - 7, "title clipped inside panel");
            if (!small) check(layout.y() + layout.noteY() + 16 <= layout.buttonY(), "note clear of controls");
        }
    }

    public static void main(String[] args) {
        testTransportDeadline();
        testTransportFramingLimits();
        TlsTransportTest.run();
        io.github.pima95.musictoastenhanced.audio.AudioSessionTest.run();
        testCompactPlacement();
        testCompactPreferencesAndAnimation();
        testToastFold();
        testToastPeek();
        testDuckEnvelope();
        testHistoryLimit();
        testImportStaging();
        testImportedDeletion();
        testCheckedMediaReads();
        testBoundedParserInputs();
        PackMetadataTest.run();
        testImportPolicy();
        testHttpFraming();
        testLocalStartPolicy();
        testPlaybackOrder();
        testShuffleAndHeaders();
        var c = new MusicController(3);
        var first = new Object();
        var second = new Object();
        check(c.state() == PlaybackState.IDLE && c.history().isEmpty(), "initial state");
        check(c.observe(null, null) == MusicController.Transition.NONE, "idle tick");
        check(c.observe(first, A) == MusicController.Transition.STARTED, "first track");
        check(c.state() == PlaybackState.ACTIVE && c.currentTrack().orElseThrow().equals(A), "active track");
        for (int i = 0; i < 100; i++) check(c.observe(first, A) == MusicController.Transition.NONE, "duplicate tick");
        check(c.history().equals(List.of(A)), "deduplicated history");
        check(c.observe(second, B) == MusicController.Transition.CHANGED, "same event, different resolved track");
        check(c.observe(new Object(), B) == MusicController.Transition.CHANGED, "repeat of same resource");
        check(c.history().equals(List.of(A, B, B)), "repeat recorded");
        var snapshot = c.history();
        check(c.observe(null, null) == MusicController.Transition.ENDED, "track ended");
        check(c.currentTrack().isEmpty() && c.state() == PlaybackState.IDLE, "cleared current track");
        check(c.observe(null, null) == MusicController.Transition.NONE, "no duplicate ending");
        check(c.observe(new Object(), A) == MusicController.Transition.STARTED, "restart");
        check(c.history().equals(List.of(B, B, A)), "capacity and eviction");
        check(snapshot.equals(List.of(A, B, B)), "stable snapshot");
        try { snapshot.clear(); throw new AssertionError("mutable snapshot"); }
        catch (UnsupportedOperationException expected) { }
        try { c.observe(null, B); throw new AssertionError("invalid observation accepted"); }
        catch (IllegalArgumentException expected) { }
        var recent = new RecentTrackSelector(3);
        recent.record("event", "a");
        recent.record("event", "b");
        var samples = new java.util.ArrayDeque<>(List.of("b", "c"));
        check(recent.choose("event", "b", samples::poll, x -> x, 2).equals("c"), "unseen first");
        check(recent.choose("event", "b", () -> "a", x -> x, 3).equals("a"), "least recent fallback");
        check(recent.choose("event", "b", () -> "b", x -> x, 32).equals("b"), "one-track pool");
        check(recent.choose("other", "b", () -> { throw new AssertionError("unnecessary sampling"); }, x -> x, 32).equals("b"), "event isolation");
        recent.record("event", "a");
        check(recent.choose("event", "a", () -> "b", x -> x, 1).equals("b"), "recency update");
        recent.record("event", "c");
        recent.record("event", "d");
        check(recent.choose("event", "b", () -> { throw new AssertionError("eviction failed"); }, x -> x, 1).equals("b"), "bounded recency");
        var nav = new MusicController(3);
        var C = new MusicTrack(A.eventId(), "minecraft:music/c", "minecraft:sounds/music/c.ogg");
        var other = new MusicTrack("other:event", "other:track", "other:sounds/track.ogg");
        nav.observe(new Object(), A);
        nav.observe(new Object(), B);
        nav.observe(new Object(), C);
        var back = nav.previousTarget(A.eventId());
        check(back.track().equals(B), "previous selects B");
        var replay = new Object();
        nav.expectReplay(replay, back);
        check(nav.previousTarget(A.eventId()) == null, "pending replay");
        nav.observe(replay, B);
        check(nav.history().equals(List.of(B, C, B)), "replay remains chronological");
        back = nav.previousTarget(A.eventId());
        check(back.track().equals(A), "consecutive previous selects A");
        replay = new Object();
        nav.expectReplay(replay, back);
        nav.observe(replay, A);
        check(nav.previousTarget(A.eventId()) == null, "oldest reached");
        check(nav.forwardTarget(A.eventId()).track().equals(B), "forward restores B");
        back = nav.forwardTarget(A.eventId());
        replay = new Object();
        nav.expectReplay(replay, back);
        check(nav.forwardTarget(A.eventId()) == null, "pending forward guarded");
        nav.observe(replay, B);
        check(nav.forwardTarget(A.eventId()).track().equals(C), "forward restores original C");
        nav.observe(null, null);
        back = nav.forwardTarget(A.eventId());
        check(back.track().equals(C), "natural end retains forward target");
        replay = new Object();
        nav.expectReplay(replay, back);
        nav.observe(replay, C);
        check(nav.forwardTarget(A.eventId()) == null, "end of timeline");
        check(nav.isObserved(replay), "natural end identity");
        nav.audioReset();
        check(!nav.isObserved(replay), "audio reset suppresses automatic continuation");
        nav.observe(new Object(), C);
        check(nav.previousTarget(A.eventId()).track().equals(C), "new selection appends at tip");
        nav.observe(new Object(), other);
        check(nav.previousTarget("other:event") == null, "event isolation");
        check(nav.previousTarget(A.eventId()).track().equals(C), "skip incompatible event");
        nav.observe(null, null);
        check(nav.previousTarget("other:event").track().equals(other), "idle replays last matching entry");
        var pending = nav.previousTarget("other:event");
        nav.expectReplay(new Object(), pending);
        nav.reconcileReplay(null);
        check(nav.previousTarget("other:event") != null, "stale pending cleared");
        var layout = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(10, 10, 160, 32, 320, 240);
        check(layout != null && layout.shift() == 0 && layout.height() == 64, "toast extension");
        var topLeft = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(0, 0, 160, 30, 320, 240);
        check(topLeft != null && topLeft.x() == 0 && topLeft.y() == 0 && topLeft.height() == 62, "vanilla top-left toast");
        check(topLeft.buttonY() == 42 && topLeft.buttonX(1) + 8 == 80, "top-left controls");
        var exactTop = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(0, 4, 160, 30, 320, 64);
        check(exactTop != null && exactTop.y() == 0 && exactTop.shift() == -4, "shift to top boundary");
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(0, 0, 160, 30, 320, 47) == null, "insufficient vertical room");
        check(layout.buttonX(1) + 8 == 90 && layout.buttonY() == 54, "centered control row");
        var bottom = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(10, 200, 160, 32, 320, 240);
        check(bottom != null && bottom.shift() == -26 && bottom.y() + bottom.height() == 238, "bottom clearance");
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(0, 0, 30, 32, 320, 240) == null, "too narrow");
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(10, 0, 160, 32, 320, 40) == null, "too short");
        var title = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds.centeredTitle(0, 40, 400, 9, 60);
        check(title.x() == 170 && title.width() == 61, "title bounds exclude invisible margins");
        var anchored = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(0, 0, 160, 30, 400, 240);
        check(anchored.equals(anchored.avoid(List.of(title), 400, 240)), "full-width pause title must not hide toast");
        var narrowTitle = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds.centeredTitle(0, 40, 320, 9, 60);
        var moved = topLeft.avoid(List.of(narrowTitle), 320, 240);
        check(moved != null && !moved.equals(topLeft), "actual title collision relocates toast");
        check(!new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(moved.x(), moved.y(), moved.width(), moved.height()).overlaps(narrowTitle), "relocated toast does not obscure title");
        var blocked = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 0, 320, 240);
        check(topLeft.avoid(List.of(blocked), 320, 240) == null, "no safe space falls back to vanilla");
        var menuButton = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 40, 100, 20);
        var safe = topLeft.avoid(List.of(menuButton), 320, 240);
        check(safe != null && !new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(safe.x(), safe.y(), safe.width(), safe.height()).overlaps(menuButton), "real buttons remain unobstructed");
        check(safe.buttonX(1) + 8 == safe.x() + safe.width() / 2 && safe.buttonY() == safe.y() + safe.vanillaHeight() + 12, "relocated hitboxes aligned");
        var fixed = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.fit(0, 0, 176, 30, 400, 240);
        check(fixed.width() == 176 && fixed.height() == 62, "fixed toast size");
        check(io.github.pima95.musictoastenhanced.gui.ScrollingTitle.offset(80, 100, 99999) == 0, "short title stationary");
        check(io.github.pima95.musictoastenhanced.gui.ScrollingTitle.offset(160, 100, 1200) == 0, "marquee initial hold");
        check(io.github.pima95.musictoastenhanced.gui.ScrollingTitle.offset(160, 100, 2200) == 20, "marquee integer travel");
        check(io.github.pima95.musictoastenhanced.gui.ScrollingTitle.offset(160, 100, 4200) == 60, "marquee end hold");
        check(io.github.pima95.musictoastenhanced.gui.ScrollingTitle.offset(160, 100, 6400) == 40, "marquee return");
        check(io.github.pima95.musictoastenhanced.gui.ScrollingTitle.offset(160, 100, 8400) == 0, "marquee repeats");
        check(io.github.pima95.musictoastenhanced.gui.SeekMath.fraction(50, 0, 100) == 0.5, "seek midpoint");
        check(io.github.pima95.musictoastenhanced.gui.SeekMath.fraction(-10, 0, 100) == 0, "drag left clamp");
        check(io.github.pima95.musictoastenhanced.gui.SeekMath.fraction(110, 0, 100) == 1, "drag right clamp");
        check(io.github.pima95.musictoastenhanced.gui.SeekMath.pixel(0.5, 10, 110) == 60, "seek thumb");
        check(io.github.pima95.musictoastenhanced.gui.SeekMath.target(0.5, 300) == 150, "seek seconds");
        check(io.github.pima95.musictoastenhanced.gui.SeekMath.target(1, 300) == 299.9, "seek near EOS");
        check(Double.isNaN(io.github.pima95.musictoastenhanced.gui.SeekMath.target(0.5, Double.NaN)), "unknown duration disables seek");
        check(TrackTitle.readable("minecraft", "music/game/aria_math").equals("Aria Math"), "vanilla fallback");
        check(TrackTitle.readable("example", "music/forest-night_2.ogg").equals("Forest Night 2 (example)"), "mod title fallback");
        check(TrackTitle.overrideKey("example", "music/forest/night").equals("musictoastenhanced.track.example.music.forest.night"), "pack title override key");
        testToastPreferences();
        testInventoryAndColor();
        testLocalTrackLibrary();
        testOggDuration();
        System.out.println("MusicController, history, toast layout, marquee and Ogg duration regression checks passed");
    }

    private static void testLocalTrackLibrary() {
        java.nio.file.Path game = null;
        try {
            game = java.nio.file.Files.createTempDirectory("mte-tracks-test");
            var root = LocalTrackLibrary.directory(game);
            check(java.nio.file.Files.isDirectory(root), "tracks directory created");
            java.nio.file.Files.writeString(root.resolve("Single, è.OGG"), "catalog only");
            java.nio.file.Files.writeString(root.resolve("ignore.txt"), "unsupported");
            var pack = java.nio.file.Files.createDirectory(root.resolve("Pack"));
            java.nio.file.Files.writeString(pack.resolve("B.ogg"), "catalog only");
            java.nio.file.Files.writeString(pack.resolve("a.ogg"), "catalog only");
            java.nio.file.Files.createDirectory(root.resolve("Empty"));
            var nested = java.nio.file.Files.createDirectory(pack.resolve("nested"));
            java.nio.file.Files.writeString(nested.resolve("ignored.ogg"), "nested");
            var packs = LocalTrackLibrary.scan(game);
            check(packs.size() == 2, "one folder pack and one single");
            check(packs.getFirst().id().equals("folder:Pack") && packs.getFirst().tracks().size() == 2, "folder contents");
            check(packs.getFirst().tracks().getFirst().name().equals("a.ogg"), "deterministic order");
            var ids = List.of(packs.getLast().id(), LocalTrackLibrary.MINECRAFT, packs.getFirst().id());
            check(LocalTrackLibrary.parseSelection(LocalTrackLibrary.serializeSelection(ids)).equals(ids), "ordered unicode IDs");
            var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS.withMusicPacks(ids);
            check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(
                    io.github.pima95.musictoastenhanced.gui.ToastPreferences.serialize(prefs)).equals(prefs), "selected local packs persist");
            check(prefs.withAccent(0x123456).musicPackOrder().equals(ids), "accent preserves pack order");
            check(!prefs.withMusicPacks(List.of(ids.getFirst())).minecraftPackEnabled(), "vanilla gating preserved");
            check(LocalTrackLibrary.normalizeSelection(List.of("folder:../bad", "file:a/b", ids.getFirst(), ids.getFirst()))
                    .equals(List.of(ids.getFirst())), "unsafe IDs and duplicates excluded");
            // The local catalog must advertise only extensions supported by the Java decoder.
            for (String ext : List.of("wav", "mp3", "flac", "aiff", "aif", "oga"))
                java.nio.file.Files.writeString(root.resolve("demo." + ext), "catalog");
            for (String ext : List.of("mp4", "mov", "m4a", "aac", "opus"))
                java.nio.file.Files.writeString(root.resolve("unsupported." + ext), "not music");
            var img = new java.awt.image.BufferedImage(16, 8, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, 0xFFFF0000);
            var png = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "png", png);
            try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(root.resolve("Album.zip")))) {
                for (String name : List.of("music/a.mp3", "music/b.WAV", "../bad.mp3", "notes.txt", "art/My_ITEM.PNG")) {
                    zip.putNextEntry(new java.util.zip.ZipEntry(name));
                    zip.write(name.endsWith("PNG") ? png.toByteArray() : name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            java.nio.file.Files.writeString(root.resolve("broken.zip"), "not a zip");
            var expanded = LocalTrackLibrary.scan(game);
            check(expanded.size() == 9, "six Java-supported single formats, one ZIP and two existing packs");
            for (String ext : List.of("mp4", "mov", "m4a", "aac", "opus"))
                check(expanded.stream().noneMatch(p -> p.id().equals("file:unsupported." + ext)),
                        "unsupported media must not enter the catalog: " + ext);
            var album = expanded.stream().filter(LocalTrackLibrary.Pack::archive).findFirst().orElseThrow();
            check(album.tracks().size() == 2, "ZIP audio only; unsafe member ignored");
            var single = expanded.stream().filter(p -> p.id().equals("file:demo.flac")).findFirst().orElseThrow();
            var ordered = LocalTrackLibrary.selectedPacks(expanded, List.of(single.id(), album.id(), "file:missing.wav", packs.getFirst().id()));
            check(ordered.equals(List.of(single, album, packs.getFirst())), "selected singles and packs share one ordered queue");
            check(single.tracks().size() == 1 && single.tracks().getFirst().entry() == null, "standalone FLAC source");
            try (var in = single.tracks().getFirst().open()) {
                check(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).equals("catalog"), "standalone source can open");
            }
            check(LocalTrackLibrary.selectedPacks(expanded, List.of(single.id())).equals(List.of(single)), "single-only selection");
            check(LocalTrackLibrary.selectedPacks(expanded, List.of(LocalTrackLibrary.MINECRAFT)).isEmpty(), "no unselected personal tracks");
            check(album.icon().name().equals("My_ITEM.PNG"), "case-insensitive icon detection");
            try (var in = album.tracks().getFirst().open()) {
                check(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).equals("music/a.mp3"), "read ZIP member in place");
            }
            int[] thumb = io.github.pima95.musictoastenhanced.gui.PackIconImage.decode(album.icon().readIcon());
            check(thumb[0] == 0 && thumb[8 * 32] == 0xFFFF0000, "transparent aspect-preserving thumbnail");
            check(LocalTrackLibrary.parseSelection(LocalTrackLibrary.serializeSelection(List.of(album.id()))).equals(List.of(album.id())), "ZIP ID persists");
        } catch (java.io.IOException e) {
            throw new AssertionError("local library test failed", e);
        } finally {
            if (game != null) try (var paths = java.nio.file.Files.walk(game)) {
                for (var file : paths.sorted(java.util.Comparator.reverseOrder()).toList())
                    java.nio.file.Files.deleteIfExists(file);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
    }

    private static void testInventoryAndColor() {
        var prefs = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        var chosen = prefs.withInventory(true).withAccent(0x3498DB);
        check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(
                io.github.pima95.musictoastenhanced.gui.ToastPreferences.serialize(chosen)).equals(chosen), "inventory and accent persistence");
        check(chosen.withSize(io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.SMALL).accent() == 0x3498DB, "size preserves accent");
        var large = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.adaptive(chosen, java.util.List.of(), 400, 240);
        check(large != null && large.size() == prefs.size(), "preferred inventory size");
        var obstacle = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 47, 400, 193);
        var medium = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.adaptive(chosen, java.util.List.of(obstacle), 400, 240);
        check(medium != null && medium.size().name().equals("MEDIUM"), "adaptive medium");
        var smaller = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 31, 400, 209);
        var small = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.adaptive(chosen, java.util.List.of(smaller), 400, 240);
        check(small != null && small.size().name().equals("SMALL"), "adaptive small");
        var covered = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 0, 400, 240);
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.adaptive(chosen, java.util.List.of(covered), 400, 240) == null, "inventory hidden if blocked");
        var almostFull = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 31, 400, 209);
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.inventoryPlacement(chosen, java.util.List.of(almostFull), 400, 240) == null, "inventory hides if only unsafe narrow gap fits");
        var room = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 34, 400, 206);
        var safeSmall = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.inventoryPlacement(chosen, java.util.List.of(room), 400, 240);
        check(safeSmall != null && safeSmall.size().name().equals("SMALL"), "inventory fits small with gutter");
        check(chosen.size() == prefs.size(), "effective size never persists");
        int green = io.github.pima95.musictoastenhanced.gui.AccentPalette.DEFAULT;
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.shade(green, 0xFF55794F) == 0xFF55794F, "default pixel unchanged");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.shade(0x3498DB, 0xFFA9DB96) == 0xFF3498DB, "base accent exact");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.parse("not a color") == green, "invalid accent default");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.validHex("#c03fa9"), "lowercase hex accepted");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.validHex("C03FA9"), "bare hex accepted");
        check(!io.github.pima95.musictoastenhanced.gui.AccentPalette.validHex("#C03FA"), "partial hex rejected for save");
        check(!io.github.pima95.musictoastenhanced.gui.AccentPalette.validHex("#C03FG9"), "nonhex rejected");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.parse("#c03fa9") == 0xC03FA9, "exact typed color");
        var favorites = io.github.pima95.musictoastenhanced.gui.AccentPalette.parsePersonalColors(
                "#A9DB96,#D96565,#C03FA9,invalid,123456,c03fa9");
        check(favorites.equals(java.util.List.of(0xC03FA9, 0x123456)), "personal colors exclude defaults, duplicates and invalid tokens");
        var updated = chosen.withSavedColors(favorites).withMinecraftPackEnabled(false);
        check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(
                io.github.pima95.musictoastenhanced.gui.ToastPreferences.serialize(updated)).equals(updated), "palette and pack selection round trip");
        check(updated.withAccent(0x000000).withInventory(false).savedColors().equals(favorites), "preferences preserve palette");
        check(!updated.withSize(prefs.size()).minecraftPackEnabled(), "preferences preserve pack selection");
        check(prefs.minecraftPackEnabled(), "Minecraft pack selected by default");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.personalColors(
                java.util.stream.IntStream.range(0, 80).boxed().toList()).size() == 64, "personal palette limit");
        check(io.github.pima95.musictoastenhanced.gui.AccentPalette.withChannel(0x123456, 1, 255) == 0x12FF56, "RGB channel change");
    }

    private static void testToastPreferences() {
        var defaults = io.github.pima95.musictoastenhanced.gui.ToastPreferences.DEFAULTS;
        var properties = new java.util.Properties();
        check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(properties).equals(defaults), "default toast preferences");
        properties.setProperty("position", "invalid");
        properties.setProperty("size", "medium");
        var parsed = io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(properties);
        check(parsed.corner() == defaults.corner() && parsed.size().name().equals("MEDIUM"), "invalid corner fallback");
        for (var corner : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.values()) {
            for (var size : io.github.pima95.musictoastenhanced.gui.ToastPreferences.Size.values()) {
                var prefs = new io.github.pima95.musictoastenhanced.gui.ToastPreferences.Values(corner, size);
                check(io.github.pima95.musictoastenhanced.gui.ToastPreferences.parse(
                        io.github.pima95.musictoastenhanced.gui.ToastPreferences.serialize(prefs)).equals(prefs), "preferences round trip");
                var panel = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(prefs, 500, 300);
                check(panel != null && panel.width() == size.width() && panel.height() == size.height(), "fixed size");
                check(panel.x() == (corner.right() ? 500 - size.width() : 0), "horizontal anchor");
                check(panel.y() == (corner.bottom() ? 300 - size.height() : 0), "vertical anchor");
                check(panel.buttonX(1) + 8 == panel.x() + panel.width() / 2, "center button");
                check(panel.buttonY() >= panel.y() && panel.buttonY() + 16 <= panel.y() + panel.height(), "button inside panel");
                check(panel.showsButtons(panel.x(), panel.y()), "hover controls visible");
                check(panel.showsButtons(-1, -1) == !size.name().equals("SMALL"), "small hover only");
                check(panel.showsProgress() == size.name().equals("LARGE"), "only large progress");
                var obstacle = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(panel.x(), panel.y(), 20, 20);
                var moved = panel.avoid(java.util.List.of(obstacle), 500, 300);
                check(moved != null && moved.size() == size && moved.height() == size.height(), "relocation keeps chosen size");
                check(!new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(moved.x(), moved.y(), moved.width(), moved.height()).overlaps(obstacle), "safe relocation");
            }
        }
        check(io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(defaults, 100, 100) == null, "narrow screen fallback");
        for (var corner : List.of(io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.BOTTOM_LEFT,
                io.github.pima95.musictoastenhanced.gui.ToastPreferences.Corner.BOTTOM_RIGHT)) {
            var prefs = defaults.withCorner(corner);
            var panel = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(prefs, 500, 300);
            var obstacle = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(panel.x(), 280, 20, 20);
            var moved = panel.avoid(List.of(obstacle), 500, 300);
            check(moved != null && moved.y() + moved.height() == 300, "bottom relocation stays on edge");
            var tight = new io.github.pima95.musictoastenhanced.gui.MusicToastLayout.Bounds(0, 0, 500, 253);
            var reduced = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.adaptive(prefs, List.of(tight), 500, 300);
            check(reduced != null && reduced.size().name().equals("MEDIUM")
                    && reduced.y() + reduced.height() == 300, "bottom corner adapts to available space");
            var exact = io.github.pima95.musictoastenhanced.gui.MusicToastLayout.atCorner(prefs, 176, 62);
            check(exact != null && exact.y() == 0, "exact height fits");
        }
    }

    private static byte[] oggPage(int flags, long granule, byte[] payload) {
        byte[] page = new byte[28 + payload.length];
        page[0] = 'O'; page[1] = 'g'; page[2] = 'g'; page[3] = 'S';
        page[5] = (byte)flags;
        for (int i = 0; i < 8; i++) page[6+i] = (byte)(granule >>> (8*i));
        page[14] = 7; page[26] = 1; page[27] = (byte)payload.length;
        System.arraycopy(payload, 0, page, 28, payload.length);
        return page;
    }

    private static void testOggDuration() {
        byte[] id = new byte[30];
        id[0] = 1;
        System.arraycopy("vorbis".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, id, 1, 6);
        id[11] = 2;
        int rate = 48000;
        for (int i = 0; i < 4; i++) id[12+i] = (byte)(rate >>> (8*i));
        byte[] first = oggPage(2, 0, id), last = oggPage(4, 48000L * 185, new byte[0]);
        try {
            var out = new java.io.ByteArrayOutputStream();
            out.write(first); out.write(last);
            var reader = new java.io.ByteArrayInputStream(out.toByteArray());
            check(io.github.pima95.musictoastenhanced.audio.OggVorbisDuration.read(reader) == 185, "EOS granule duration");
            // Exercise a shorter segment table after a longer one, including an empty EOS table.
            byte[] middle = new byte[27 + 2 + 5];
            System.arraycopy(oggPage(0, 0, new byte[0]), 0, middle, 0, 27);
            middle[26] = 2;
            middle[27] = 2;
            middle[28] = 3;
            byte[] emptyEos = java.util.Arrays.copyOf(last, 27);
            emptyEos[26] = 0;
            out.reset();
            out.write(first); out.write(middle); out.write(emptyEos);
            check(io.github.pima95.musictoastenhanced.audio.OggVorbisDuration.read(
                    new java.io.ByteArrayInputStream(out.toByteArray())) == 185, "variable Ogg segment tables");
            out.reset();
            out.write(first); out.write(middle, 0, 28);
            check(Double.isNaN(io.github.pima95.musictoastenhanced.audio.OggVorbisDuration.read(
                    new java.io.ByteArrayInputStream(out.toByteArray()))), "truncated segment table unknown");
            check(Double.isNaN(io.github.pima95.musictoastenhanced.audio.OggVorbisDuration.read(new java.io.ByteArrayInputStream(first))), "missing EOS unknown");
            check(Double.isNaN(io.github.pima95.musictoastenhanced.audio.OggVorbisDuration.read(new java.io.ByteArrayInputStream(new byte[3]))), "invalid Ogg unknown");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
