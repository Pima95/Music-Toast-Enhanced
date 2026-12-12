// SPDX-License-Identifier: Apache-2.0

package io.github.pima95.bettermusictoast;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BetterMusicToast {
    public static final String MOD_ID = "bettermusictoast";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private BetterMusicToast() {}

    public static void initializeClient() {
        LOGGER.info("Music Toast Enhanced client initialized (Java {}, {})", Runtime.version(), System.getProperty("java.vendor"));
        if (Runtime.version().feature() != 21) {
            LOGGER.warn("Minecraft 1.21.6 development target is Java 21; unexpected Java version can cause native LWJGL incompatibilities");
        }
    }
}
