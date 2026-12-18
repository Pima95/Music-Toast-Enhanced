// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/** Only fixed categories and numeric exit statuses may reach runtime logs. */
public final class DecoderDiagnostics {
    private static final Pattern BROKER_EXIT = Pattern.compile("(?m)^FFmpeg exit ([0-9]{1,10}):");
    private DecoderDiagnostics() {}

    public static String describe(int status, boolean broker, byte[] stderr) {
        // The broker returns 1 for a native failure and reports the child DWORD
        // separately. Treat that field as a reported status, not proof of cause.
        String raw = new String(stderr, 0, Math.min(stderr.length, 65536), StandardCharsets.UTF_8);
        String result = "FFmpeg process exit=" + status + " (" + hex(status) + ")";
        int nativeStatus = status;
        if (broker) {
            result = "Decoder broker exit=" + status + " (" + hex(status) + ")";
            var match = BROKER_EXIT.matcher(raw);
            if (match.find()) {
                long code = Long.parseLong(match.group(1));
                if (code <= 0xffffffffL) {
                    nativeStatus = (int)code;
                    result += ", reported FFmpeg exit=" + code + " (" + hex(nativeStatus) + ")";
                }
            }
        }
        String reason = raw.contains("l != csub") ? "Vorbis assertion reported"
                : nativeStatus == 0x40000015 ? "fatal application exit"
                : nativeStatus == 0xc0000005 ? "access violation"
                : nativeStatus == 0xc0000409 ? "fast fail"
                : nativeStatus == 134 ? "possible abort"
                : nativeStatus == 139 ? "possible segmentation fault"
                : "conversion failed";
        return result + ", category=" + reason;
    }

    private static String hex(int status) {
        return String.format(Locale.ROOT, "0x%08X", status);
    }
}
