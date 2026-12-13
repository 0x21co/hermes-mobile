# Releasing Hermes 0x21

This is the maintainer checklist for a public release. The release workflow itself is
[`.github/workflows/release.yml`](.github/workflows/release.yml). Do not put keys or passwords in this repository.

## One-time setup

1. Create a release keystore and keep an offline backup. If you lose it, installed apps can never update.
2. In **Settings → Secrets and variables → Actions** of `0x21co/hermes-mobile`, add the secrets `KEYSTORE_BASE64`,
   `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` and the variable `RELEASE_CERTIFICATE_SHA256` (the SHA-256
   fingerprint of the release certificate).
3. Enable GitHub Discussions and private vulnerability reporting, because `SECURITY.md` and the issue template link
   to them.

## Per release

1. Update [`CHANGELOG.md`](CHANGELOG.md) and set `release-version.txt` to the new version (no `v`).
2. Open a pull request to `main`. All required checks must pass, including **CI Summary**.
3. After the merge, wait until **Android Main Smoke** succeeds on that exact commit.
4. Tag that commit `vX.Y.Z` and push the tag. The workflow signs the verified APK, attests it and drafts the release.
5. Open the draft release, check the APK and its SHA-256 against the workflow summary, paste the changelog entry, and
   publish it.
6. Install the published APK over the previous release on a device and confirm the in-app update check.

Debug builds from `release/**` branches are pre-releases for testing only and must never be tagged as `vX.Y.Z`.
