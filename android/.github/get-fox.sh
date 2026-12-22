#!/usr/bin/env bash
# Puts Arman VPN's core (Firefox VPN, GPL-3.0, github.com/armanlife/arman-vpn-client) in
# app/src/main/jniLibs as libfox.so, from its official Linux builds, checked against known
# hashes (the release's SHA256SUMS.txt). They are static Go programs, so Android runs them as
# they are; Android runs programs only from the app's library folder, so it goes there under a
# library's name, like Xray and Aether. Unmodified; its license and source go in the APK's assets.
set -euo pipefail
version=1.0.24
jni=app/src/main/jniLibs
licenses=app/src/main/assets/licenses
tmp=$(mktemp -d)
while read -r abi arch sha; do
  file="arman-vpn-core-$version-linux-$arch.tar.gz"
  curl -fsSL -o "$tmp/$file" "https://github.com/armanlife/arman-vpn-client/releases/download/v$version/$file"
  echo "$sha  $tmp/$file" | sha256sum -c -
  rm -rf "$tmp/x" && mkdir "$tmp/x"
  tar xzf "$tmp/$file" -C "$tmp/x"
  mkdir -p "$jni/$abi" "$licenses"
  install -m 755 "$tmp/x/arman-vpn-core-linux-$arch/arman-vpn-core" "$jni/$abi/libfox.so"
  cp "$tmp/x/arman-vpn-core-linux-$arch/LICENSE" "$licenses/arman-vpn-LICENSE.txt"
done <<LIST
arm64-v8a arm64 ae92ad6fc552595249a4ab1ddb45388730fd65d28df90d38c138454cb0dbf1b3
armeabi-v7a armv7 1b640d1bd57f1824c2c4003ef57aa83519ef06d5e50171c4f1daf227e16472ab
x86_64 amd64 7ce513a05d0da563f4037ab2d97eb1698a50b9b5ba413278a1e402c37eac9f42
LIST
cat > "$licenses/FOX-SOURCE.txt" <<NOTE
Firefox VPN in Bridge runs Arman VPN's core $version, unmodified, licensed under GPL-3.0 (see arman-vpn-LICENSE.txt).
Source code: https://github.com/armanlife/arman-vpn-client/tree/v$version
Not made, owned, sponsored or endorsed by Mozilla.
NOTE
rm -rf "$tmp"
ls -l "$jni"/*/libfox.so
