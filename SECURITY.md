# Security Policy

## Supported Versions

Only the latest release of **Hermes 0x21** gets security fixes. Update to the newest version before reporting an issue.

| Version | Supported |
| ------- | --------- |
| 5.1.x (latest) | Yes |
| < 5.1.0 | No |

## Reporting a Vulnerability

Do not open a public GitHub issue for security bugs.

Report them privately through GitHub:

- [Report a vulnerability on GitHub](https://github.com/0x21co/hermes-mobile/security/advisories/new)

Include:

- What the bug is and what it lets someone do
- Steps to reproduce it (or a proof of concept)
- The app version, Android version, and device model, if relevant
- A suggested fix, if you have one

We will acknowledge reports within a few days and work on a fix. Please hold off on public disclosure until a patched release is out.

## Scope

**In scope:**
- The Hermes 0x21 Android app (`co.hermes0x21.mobile`): credential and token storage, network/WebSocket handling, local storage, deep links/intents, and release signing.

**Out of scope:**
- Bugs in self-hosted backends or upstream projects (`hermes-agent`, `hermes-webapp`, etc.). Report those to their own repos. Bugs that exist in upstream Hermes Mobile as well are best reported to both projects.
- Issues that require physical access to an unlocked device or a rooted environment without a broader app-level bug.
