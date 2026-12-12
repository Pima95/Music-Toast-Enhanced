// SPDX-License-Identifier: Apache-2.0

package io.github.pima95.musictoastenhanced.neoforge;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = MusicToastEnhanced.MOD_ID, dist = Dist.CLIENT)
public final class MusicToastEnhancedNeoForge {
    public MusicToastEnhancedNeoForge() {
        MusicToastEnhanced.initializeClient();
    }
}
