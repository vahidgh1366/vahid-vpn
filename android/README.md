# Vahid VPN Bridge — Android

Android phone/tablet/TV app (Kotlin/Compose). See the repository root
[README.md](../README.md) / [README.fa.md](../README.fa.md) for features,
downloads, the three default Aether profiles, credits and build instructions.

Quick build (cores are fetched, not committed):

```bash
bash .github/get-xray.sh && bash .github/get-aether.sh
bash .github/get-fox.sh && bash .github/get-free.sh
# plus libbox.aar in app/libs/ and rule-sets — see root README / CI workflow
gradle --no-daemon :app:testDebugUnitTest :app:assembleRelease
```

Upstream Bridge-Android READMEs: `../docs/upstream/`. License: GPL-3.0-or-later
(`../LICENSE`, copy in this folder).
