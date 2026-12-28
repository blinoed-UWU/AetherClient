# Security Policy

## Supported Versions

| Version | Supported |
| ------- | --------- |
| 1.3.x   | Yes       |
| < 1.3.0 | No        |

## Reporting a Vulnerability

Please report security issues privately via GitHub Security Advisories or open a confidential report rather than posting exploit details in a public issue. Include the affected component (`agent`, `client`, `launcher`, or `web`), version, and minimal reproduction steps.

## Bytecode & Update Safety

- `AetherAgentLoader` isolates runtime classloaders and verifies required Minecraft classes before keeping transformations active.
- `UpdateManager` checks ZIP/JAR magic bytes (`PK\x03\x04`) and minimum size before atomically replacing local JAR payloads.
- User configs in `~/.local/share/AetherClient/configs/` and `%APPDATA%\AetherClient\configs\` are never deleted by Safe Maintenance or presets.
