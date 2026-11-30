package sap.desktop.ui

/** One tab: what it says, what a screen reader says, and its test tag. */
internal data class TabItem(
    val label: String,
    val tag: String,
    val description: String = label,
)
