# Security Policy

## Supported Versions

Only the latest release on the `main` branch receives security and engine updates.

| Version | Supported |
| ------- | --------- |
| 3.2.x   | ✅ Yes     |
| < 3.2   | ❌ No      |

## Privacy & Security Guarantees

- **100% Client-Side:** Stow never transmits pasted URLs, device identifiers, or download history to any developer-controlled server.
- **Zero Trackers & Stripped Metadata:** Zero analytics SDKs, zero Google Play Services, and Android's encrypted `dependenciesInfo` signing block is disabled at build time (`includeInApk = false`).
- **Scoped Storage:** Stow writes exclusively through Android's `MediaStore` API (`Movies/Stow`, `Music/Stow`, `Pictures/Stow`) or user-chosen SAF folders — never `MANAGE_EXTERNAL_STORAGE`.
- **Automated Supply-Chain Auditing:** Continuously audited via GitHub Actions CI, Dependabot, and OpenSSF Scorecard.

## Verifying Official Releases

Every official GitHub Release built via `.github/workflows/release.yml` ships with SHA-256 checksums, cryptographic **GitHub Build Provenance Attestations (Sigstore)**, and is signed with Stow's permanent release certificate:

- **APK Signing Certificate (SHA-256):**
  `CE:99:8A:02:3F:0F:CD:18:59:57:2F:9B:4E:90:62:37:35:48:29:E6:23:28:F4:61:37:2C:01:98:80:1F:A4:A2`

```bash
# 1. Verify file integrity with SHA-256 checksums
sha256sum -c checksums.txt

# 2. Verify cryptographic build provenance (requires GitHub CLI)
gh attestation verify stow-v3.2.1-arm64-v8a.apk --repo omkarspace/stow

# 3. (Optional) Verify APK signing certificate fingerprint
apksigner verify --print-certs stow-v3.2.1-arm64-v8a.apk
```

Passing `gh attestation verify` cryptographically proves the APK was built directly from this public repository on GitHub-hosted runners without modification.

## Reporting a Vulnerability

If you discover a security issue (such as intent hijacking, path traversal in file naming, command-flag injection, or unsafe WebView behavior):

1. **Do not** open a public GitHub issue with exploit details.
2. Use GitHub's **Security Advisories** (*Security → Report a vulnerability*) on [omkarspace/stow](https://github.com/omkarspace/stow/security).
3. Include steps to reproduce, affected version, and suggested mitigation if known.

We aim to acknowledge vulnerability reports within **72 hours** and ship a patched release as quickly as possible.
