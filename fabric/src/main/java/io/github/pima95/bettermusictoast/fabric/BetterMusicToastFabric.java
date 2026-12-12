// SPDX-License-Identifier: Apache-2.0

package io.github.pima95.bettermusictoast.fabric;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import net.fabricmc.api.ClientModInitializer;

public final class BetterMusicToastFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BetterMusicToast.initializeClient();
    }
}
