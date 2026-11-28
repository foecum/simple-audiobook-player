package sap.desktop.playback

import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery

/** Finding LibVLC, and telling the user how to get it when it is missing. */
public object LibVlc {
    /** True if LibVLC can be loaded. Call this before creating a [VlcEngine]. */
    public fun isAvailable(): Boolean = NativeDiscovery().discover()

    /**
     * A command or instruction that installs LibVLC.
     *
     * @param osRelease the text of `/etc/os-release`, or null where there is none
     * @param osName the `os.name` system property
     */
    public fun installHint(
        osRelease: String?,
        osName: String,
    ): String {
        val os = osName.lowercase()
        return when {
            os.startsWith("windows") || os.startsWith("mac") ->
                "Install VLC from https://www.videolan.org/vlc/ and restart the app."
            else -> linuxHint(osRelease)
        }
    }

    private fun linuxHint(osRelease: String?): String {
        val ids =
            osRelease
                .orEmpty()
                .lineSequence()
                .mapNotNull(::distroIds)
                .flatten()
                .toSet()
        return when {
            ids.any { it in DEBIAN_LIKE } -> "sudo apt install libvlc-dev vlc-plugin-base"
            ids.any { it in FEDORA_LIKE } -> "sudo dnf install vlc-devel"
            ids.any { it in ARCH_LIKE } -> "sudo pacman -S vlc"
            ids.any { it in SUSE_LIKE } -> "sudo zypper install vlc"
            else -> "Install VLC (LibVLC 3) with your package manager, then restart the app."
        }
    }

    private fun distroIds(line: String): List<String>? {
        val key = line.substringBefore('=', "")
        if (key != "ID" && key != "ID_LIKE") return null
        return line
            .substringAfter(
                '=',
            ).trim()
            .trim('"')
            .lowercase()
            .split(' ')
            .filter { it.isNotEmpty() }
    }

    private val DEBIAN_LIKE = setOf("debian", "ubuntu")
    private val FEDORA_LIKE = setOf("fedora", "rhel", "centos")
    private val ARCH_LIKE = setOf("arch")
    private val SUSE_LIKE = setOf("suse", "opensuse", "opensuse-leap", "opensuse-tumbleweed")
}
