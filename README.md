# Toss Front Custom Launcher

A custom Android home launcher built for **Toss Front 1st Gen** (7" TFT LCD, 800×1280 portrait), designed with a **Toss Design System (TDS)**-inspired interface for countertop smart-home and transit glanceability.

## Purpose & Scope

The launcher is organized around a 3-tab bottom navigation bar:

- **Home**: Displays pinned **Home Assistant** device controls (such as lights, switches, and climate) alongside real-time **Korean public transportation arrival times** for selected subway stations and bus stops.
- **Automation** *(deferred)*: Placeholder tab reserving space in the navigation architecture for post-pilot automation features.
- **Settings**: Provides Home Assistant server connection (URL / mDNS discovery and OAuth2 login) as well as configuration for pinned entities, transit stops, and display options.

## Design & Technical Highlights

- **TDS-Inspired UI**: Cool grey canvas (`#F2F4F6` light / `#101013` dark), borderless rounded cards, Toss Blue (`#3182F6`) accents, tabular numerals for countdowns, and large countertop-friendly touch targets locked to portrait orientation (`800×1280`).
- **Tech Stack**: Kotlin, Jetpack Compose, and Material 3 (`minSdk = 33`, `targetSdk = 37`).

For detailed architecture, design tokens, and implementation notes, see [AGENTS.md](AGENTS.md), [DESIGN.md](DESIGN.md), and [GLOSSARY.md](GLOSSARY.md).
