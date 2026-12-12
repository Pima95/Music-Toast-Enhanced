// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.Locale;

/** Dependency-free names for resources that supply no localized music title. */
public final class TrackTitle {
    private TrackTitle() {}

    public static String overrideKey(String namespace, String path) {
        return "musictoastenhanced.track." + namespace + "." + path.replace('/', '.');
    }

    public static String readable(String namespace, String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (name.endsWith(".ogg")) name = name.substring(0, name.length() - 4);
        String[] words = name.split("[_.\\-\\s]+");
        StringBuilder title = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (!title.isEmpty()) title.append(' ');
            title.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        String result = title.isEmpty() ? path : title.toString();
        return namespace.equals("minecraft") ? result : result + " (" + namespace + ")";
    }
}
