package voice.desktop.syncserver

/** Raised when the v2 server backend is selected but not yet implemented. */
public class ServerBackendUnavailable :
    UnsupportedOperationException(
        "The server sync backend is not available in this version. " +
            "Choose the file-based backend or disable sync in Settings.",
    )
