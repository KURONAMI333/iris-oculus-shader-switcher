package com.kuronami.shaderswitcher.profile;

/**
 * One shader profile: a pack name plus the snapshot of its {@code <pack>.txt}
 * option file. {@code hasOverrides} records whether that option file existed
 * when the profile was saved.
 */
public record Profile(String name, String packName, boolean enabled, boolean hasOverrides) {
}
