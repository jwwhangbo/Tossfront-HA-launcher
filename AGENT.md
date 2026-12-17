# AGENT.md

## Project Overview
Custom Android home launcher built for **Toss Front 1st Gen** (7" TFT LCD, 800×1280 portrait / 1280×800 landscape), designed to mimic **Toss's native Design System (TDS)**.

- **Application ID**: `com.jwwhangbo.tossfront_custom_launcher`
- **Stack**: Kotlin (`2.2.10`), Jetpack Compose (`compose-bom:2026.02.01`), Material 3, Android Gradle Plugin `9.5.3`
- **SDK**: `minSdk = 33`, `compileSdk / targetSdk = 37`, Java 11

## Design System (TDS-Inspired)
- **Surfaces**: Cool grey canvas (`#F2F4F6` light / `#101013` dark) with borderless rounded cards (`#FFFFFF` light / `#1C1C22` dark, ~`22dp` radius) and minimal elevation.
- **Accents**: Toss Blue (`#3182F6`) for active states and primary CTAs; semantic red/green/amber for transit arrival urgency and device status.
- **Typography & Ergonomics**: Tabular numerals (`tnum`) for clocks and arrival countdowns; large countertop-friendly touch targets (`≥116dp` Bento tiles, persistent bottom navigation).

## Pilot Scope & Navigation
The launcher uses a 3-tab bottom navigation bar:

1. **Home Tab**
   - **Home Assistant Controls section**: Control cards (e.g., lights, switches, climate) for pinned Home Assistant entities. Shows a setup prompt when disconnected.
   - **Public Transportation Arrival Times section**: Arrival time cards for user-selected subway stations and bus stops (backed by Naver Maps API and/or complementary real-time Korean transit APIs).
2. **Automation Tab (Deferred)**
   - Present in the bottom navigation to preserve information architecture; displays a "Coming Soon" placeholder for post-pilot automation features.
3. **Settings Tab**
   - Includes a **"Connect to Home Assistant"** CTA that initiates the Home Assistant login/OAuth2 flow (server URL / mDNS discovery → `/auth/authorize` → token exchange).
   - Configuration for pinned Home Assistant entities, selected transit stops, and launcher display options.

## Open Decisions / Notes
- **Orientation**: Hard-locked to **portrait** (`800×1280`) in `AndroidManifest.xml` since Toss Front 1st Gen only supports portrait.
- Pair Naver Maps API (station/stop search & geocoding) with a real-time arrival source (e.g., `data.go.kr` / TOPIS / TAGO / ODsay) if live countdowns are not provided directly.
- Define Android launcher intent filters (`CATEGORY_HOME`, `CATEGORY_DEFAULT`) in `AndroidManifest.xml` when ready to register as a system home app.
