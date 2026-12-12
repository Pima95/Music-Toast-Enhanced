// SPDX-License-Identifier: Apache-2.0

package io.github.pima95.musictoastenhanced.fabric;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import net.fabricmc.api.ClientModInitializer;

public final class MusicToastEnhancedFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MusicToastEnhanced.initializeClient();
    }
}
