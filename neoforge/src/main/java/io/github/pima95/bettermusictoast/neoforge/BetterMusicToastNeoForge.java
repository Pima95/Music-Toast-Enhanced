// SPDX-License-Identifier: Apache-2.0

package io.github.pima95.bettermusictoast.neoforge;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = BetterMusicToast.MOD_ID, dist = Dist.CLIENT)
public final class BetterMusicToastNeoForge {
    public BetterMusicToastNeoForge() {
        BetterMusicToast.initializeClient();
    }
}
