package com.birch.site.post;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Kinds of public post. Serialized with their display names ("News", "Event", "Notice"), as the frontend expects. */
public enum PostCategory {
    News,
    Event,
    Notice;

    /** Parses a category, case-insensitive; blank means News. */
    public static PostCategory parse(String value) {
        if (value == null || value.isBlank()) {
            return News;
        }
        return Arrays.stream(values())
                .filter(c -> c.name().equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Category must be one of: "
                        + Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", "))));
    }
}
