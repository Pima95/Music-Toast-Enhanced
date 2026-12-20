// SPDX-License-Identifier: Apache-2.0

package io.github.pima95.musictoastenhanced;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MusicToastEnhanced {
    public static final String MOD_ID = "musictoastenhanced";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final boolean DISABLE_CUSTOM_TOAST = Boolean.getBoolean("musictoastenhanced.disableCustomToast");
    public static final boolean DISABLE_TITLE_TOAST = Boolean.getBoolean("musictoastenhanced.disableTitleToast");
    public static final boolean DISABLE_PAUSE_TOAST = Boolean.getBoolean("musictoastenhanced.disablePauseToast");

    private MusicToastEnhanced() {}

    public static void initializeClient() {
        LOGGER.info("Music Toast Enhanced client initialized (Java {}, {})", Runtime.version(), System.getProperty("java.vendor"));
        LOGGER.info("Music history capacity: {}", io.github.pima95.musictoastenhanced.music.MusicController.historyCapacity());
        String decoderMode = System.getProperty("musictoastenhanced.decoderIsolation", "compatibility");
        // Log only known mode identifiers, not arbitrary supplied text or paths.
        LOGGER.info("Requested decoder isolation mode: {}", switch (decoderMode) {
            case "compatibility", "linux-bwrap", "windows-appcontainer" -> decoderMode;
            default -> "invalid (conversion refused)";
        });
        if (DISABLE_CUSTOM_TOAST) LOGGER.info("Diagnostic mode: custom toast disabled; vanilla renderer retained");
        if (DISABLE_TITLE_TOAST) LOGGER.info("Diagnostic mode: title screen compact toast disabled; vanilla renderer retained");
        if (DISABLE_PAUSE_TOAST) LOGGER.info("Diagnostic mode: extended pause toast disabled; vanilla pause renderer retained");
        if (Runtime.version().feature() != 21) {
            LOGGER.warn("Minecraft 1.21.9/1.21.10 development target is Java 21; unexpected Java version can cause native LWJGL incompatibilities");
        }
    }
}
