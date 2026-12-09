# ScanMobile

Android network-metadata monitor prototype. The parsing core is Rust; a small Java Android bridge provides the native Activity and calls Android package/usage APIs. Java is used only for Android framework integration.

## Scope and privacy

Android does not let an ordinary app passively inspect other apps' HTTPS requests. A consent-based local VPN can observe connection metadata (DNS names / destination IPs and timestamps), but TLS normally hides URL paths, request bodies, and order totals. This project deliberately does **not** install a CA, decrypt TLS, bypass certificate pinning, or claim it can extract Yandex Pro order amounts. It cannot identify API endpoints that are hidden inside encrypted TLS traffic. The supported path to reliable order amounts is an official API / partner integration or an authorized export from the app/service.

The first milestone is a Rust metadata parser and Android build/CI foundation, not a working VPN monitor or order widget. No data is sent to a server. OTA must use signed releases and explicit user consent; Android may require user confirmation to install an APK.

## Build

Rust core (host):

```sh
cargo test --workspace
```

Android APK CI is defined in `.github/workflows/android.yml`; it builds the Android project on pushes and pull requests and uploads the APK artifact. Local Android builds require Android SDK, NDK, Rust targets, and `cargo-ndk`.

## Roadmap

1. Ship basic UI and Rust core; inspect visible connection metadata only.
2. Add an explicitly enabled `VpnService` and per-app routing/consent, with on-device-only storage and a stop control.
3. Add a floating overlay only after the user grants Android's overlay permission; display only data from a documented, authorized source.
4. Implement OTA only with a pinned signing key, signed manifest, version/rollback checks, and Android's package installer flow.
