package sap.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals

class LibVlcTest {
    private fun hint(
        osRelease: String?,
        osName: String = "Linux",
    ) = LibVlc.installHint(osRelease, osName)

    @Test
    fun debianAndDerivativesUseApt() {
        val apt = "sudo apt install libvlc-dev vlc-plugin-base"
        assertEquals(apt, hint("NAME=\"Debian\"\nID=debian\n"))
        assertEquals(apt, hint("ID=ubuntu\nID_LIKE=debian\n"))
        assertEquals(apt, hint("ID=linuxmint\nID_LIKE=\"ubuntu debian\"\n"))
    }

    @Test
    fun fedoraFamilyUsesDnf() {
        assertEquals("sudo dnf install vlc-devel", hint("ID=fedora\n"))
        assertEquals(
            "sudo dnf install vlc-devel",
            hint("ID=rocky\nID_LIKE=\"rhel centos fedora\"\n"),
        )
    }

    @Test
    fun archAndSuse() {
        assertEquals("sudo pacman -S vlc", hint("ID=manjaro\nID_LIKE=arch\n"))
        assertEquals(
            "sudo zypper install vlc",
            hint("ID=opensuse-leap\nID_LIKE=\"suse opensuse\"\n"),
        )
    }

    @Test
    fun unknownDistroGetsGenericAdvice() {
        assertEquals(
            "Install VLC (LibVLC 3) with your package manager, then restart the app.",
            hint("ID=nixos\n"),
        )
        assertEquals(
            "Install VLC (LibVLC 3) with your package manager, then restart the app.",
            hint(null),
        )
    }

    @Test
    fun windowsAndMacPointToTheVlcDownload() {
        assertEquals(
            "Install VLC from https://www.videolan.org/vlc/ and restart the app.",
            hint(null, "Windows 11"),
        )
        assertEquals(
            "Install VLC from https://www.videolan.org/vlc/ and restart the app.",
            hint(null, "Mac OS X"),
        )
    }
}
