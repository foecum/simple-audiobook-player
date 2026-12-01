#!/usr/bin/env bash
# Adds .deb files to the APT repository in SITE, then rebuilds and signs its index.
# The newest KEEP versions (default 3) stay, so users can still go back one or two; older
# ones are removed to keep the site small (each package is about 70 MB).
#
# Usage: build-repo.sh SITE KEY DEB...
#   SITE  folder published at https://foecum.github.io/simple-audiobook-player/
#   KEY   fingerprint or user id of the signing key, already in the gpg keyring
#   DEB   one or more .deb files to add
# GPG_PASSPHRASE, if set, unlocks the key.
set -euo pipefail

if [ "$#" -lt 3 ]; then
    echo "usage: $0 SITE KEY DEB..." >&2
    exit 2
fi
site=$1
key=$2
shift 2
here="$(cd "$(dirname "$0")" && pwd)"
pool="$site/pool/main/s/simple-audiobook-player"
dist="$site/dists/stable"

mkdir -p "$pool" "$dist/main/binary-amd64"
cp -f "$@" "$pool/"
keep=${KEEP:-3}
find "$pool" -maxdepth 1 -name '*.deb' -printf '%f\n' | sort -V | head -n -"$keep" |
    while read -r old; do
        echo "Removing $old (keeping the newest $keep)"
        rm -f "$pool/$old"
    done

# The package list, paths relative to the site root as apt expects.
(cd "$site" && apt-ftparchive packages pool) > "$dist/main/binary-amd64/Packages"
gzip -9kf "$dist/main/binary-amd64/Packages"

# Release lists the checksums of the files above; written outside dists/ so it is not listed.
apt-ftparchive -c "$here/release.conf" release "$dist" > "$site/.Release"
mv "$site/.Release" "$dist/Release"

sign=(gpg --batch --yes --local-user "$key")
if [ -n "${GPG_PASSPHRASE:-}" ]; then
    sign+=(--pinentry-mode loopback --passphrase "$GPG_PASSPHRASE")
fi
"${sign[@]}" --clearsign --output "$dist/InRelease" "$dist/Release"
"${sign[@]}" --armor --detach-sign --output "$dist/Release.gpg" "$dist/Release"

gpg --armor --export "$key" > "$site/simple-audiobook-player.asc"
cp "$here/index.html" "$site/index.html"
touch "$site/.nojekyll" # serve the files as they are
echo "Repository in $site now holds:"
ls -1 "$pool"
