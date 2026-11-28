package sap.desktop.model

/** UI theme preference. Synced across devices. */
public enum class Theme { SYSTEM, LIGHT, DARK }

/**
 * Accent palette of the UI. Synced across devices. [GLASS] is a dark teal look that ignores
 * [Theme].
 */
public enum class Accent { PURPLE, TEAL, CORAL, BLUE, GREEN, GLASS }

/** How the library lists books. Device-local, not synced. */
public enum class LibraryView { THUMBNAILS, LIST }
