package sap.desktop.database

/** Naming and connection settings shared by every platform's SQLite driver. */
public object DatabaseFile {
    public const val NAME: String = "simple-audiobook-player.db"
    public const val JOURNAL_MODE: String = "WAL"
}
