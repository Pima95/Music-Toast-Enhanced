// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import io.github.pima95.bettermusictoast.audio.MusicPauseChannel;
import io.github.pima95.bettermusictoast.mixin.SoundManagerAccessor;
import io.github.pima95.bettermusictoast.mixin.SoundEngineAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundSource;

/** Never suspend the whole sound engine; dispatch only to the manager's music channel. */
final class MusicChannelController {
    private MusicChannelController() {}

    static void toggle(Minecraft minecraft, SoundInstance instance) {
        if (instance == null || instance.getSource() != SoundSource.MUSIC
                || !minecraft.getSoundManager().isActive(instance)) {
            BetterMusicToast.LOGGER.info("Music PAUSE ignored: no active music");
            return;
        }
        var engine = ((SoundManagerAccessor) minecraft.getSoundManager()).bettermusictoast$getSoundEngine();
        ChannelAccess.ChannelHandle handle = ((SoundEngineAccessor) engine).bettermusictoast$getChannels().get(instance);
        if (handle == null || handle.isStopped()) {
            BetterMusicToast.LOGGER.info("Music PAUSE ignored: no live channel");
            return;
        }
        handle.execute(channel -> ((MusicPauseChannel) channel).bettermusictoast$togglePause());
    }
}
