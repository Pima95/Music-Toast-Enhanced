// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.util.List;

/** Optional extension for modded containers with panels not represented by slots or widgets.
 * Coordinates are absolute GUI pixels. Implement on a container screen to reserve those panels.
 */
public interface InventoryToastExclusions {
    List<MusicToastLayout.Bounds> musictoastenhanced$additionalOccupiedBounds();

    /** Full-screen or opaque custom GUI can opt out without changing the saved preference. */
    default boolean musictoastenhanced$hideToast() { return false; }
}
