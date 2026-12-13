// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

/** Only wake the native scheduler on eligibility transitions, not every idle tick. */
public final class LocalStartPolicy {
    private LocalStartPolicy() {}

    public static boolean wake(boolean ready, boolean wasReady, boolean audible, boolean wasAudible,
            boolean worldChanged, boolean idle) {
        return ready && audible && idle && (!wasReady || !wasAudible || worldChanged);
    }

    /** A selected native pack is not an eligible source in a silent context. */
    public static boolean nativeEligible(boolean selected, boolean hasMusic, boolean positiveGain, boolean hasEvent) {
        return selected && hasMusic && positiveGain && hasEvent;
    }
}
