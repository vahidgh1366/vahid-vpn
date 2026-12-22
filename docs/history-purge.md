# History purge — runbook (do not run until assets are ready)

Goal: replace all branch history with one orphan commit containing only the
clean open-source tree in this repository, while preserving every tag,
release and release asset (in-app update depends on releases), and sanitize
the v0.10.0 release body (it contains the old panel link).

Workflow: `.github/workflows/purge-history.yml` (manual, type `PURGE`).

## Order of operations

1. **Build and test signed assets first** (Android universal/V8/V7, Windows,
   Linux deb/AppImage/rpm, guide, icon, SHA256SUMS) from this source with
   maintainer build-time values injected. Do not purge before assets exist.
2. **Stage the clean tree**: either land it on `main` in a normal commit, or
   upload a tarball of the tree (root = repo root) to private staging, set
   the repository secret `PURGE_TREE_TAR_URL`, and pass its sha256 as the
   workflow input. Never commit the staging URL.
3. **Recheck forks/clones** (workflow prints fork count). A purge cannot
   recall copies others already have.
4. Run the purge workflow. It snapshots releases/assets/tags, verifies the
   tree (no `panel/`, `private/`, `server-wizard/`, `download-page/`,
   keystores, real panel host, private keys, GitHub tokens or `identity=`
   values), orphan-commits, force-pushes `main`, force-moves **all** tags
   onto the orphan commit (releases/assets are kept by GitHub), deletes
   other branches, sanitizes v0.10.0 notes, and verifies asset names are
   unchanged.
5. **Publish the new release** with `.github/workflows/release.yml`
   (secret `RELEASE_STAGING_BASE`, type `PUBLISH`) so the new tag targets
   the clean `main` and becomes Latest for in-app update.
6. **Ask GitHub Support** to purge unreachable objects/caches; old commits
   may stay fetchable by full SHA until garbage collection.
7. Rotate anything that was ever in old history if it is still valid
   (panel credentials/tokens, staging URLs) — history rewrite is not
   rotation.

## What must never be in the orphan tree

Panel/server-wizard/download-page code, real panel address (only
`panel.example.com`), the Ather/Mobile identity value, credentials, tokens,
subscription URLs, signing keys/keystores, commercial font files, prebuilt
core binaries. See README "What is not in this repository".
