# DESIGN.md — Toss Design System (TDS) Reference & Launcher Spec

This document captures research on **Toss Design System (TDS)**—its design philosophy, color/typography/spacing/rounding tokens, component anatomy, and interaction motion—and adapts them for our **Toss Front 1st Gen** (`7"`, `800×1280` portrait / `1280×800` landscape) Jetpack Compose custom launcher.

---

## 1. Design Philosophy & Principles

Toss treats **Simplicity** not as a minimalist visual trend, but as a functional standard: **users should never have to learn how to use the interface.** Every screen minimizes cognitive load through calm visual hierarchy, generous whitespace, and clear next actions.

### Core TDS Product Principles
1. **Casual Concept**: Replace technical jargon with everyday language (e.g., *"Living Room"* and *"2 min"* instead of raw HA entity IDs like `light.living_room_main`).
2. **Simple Policy**: Simplify underlying rules and states before designing UI—avoid exposing unnecessary configuration on the primary surface.
3. **Value First**: Show immediate utility (live controls & arrivals) or clear benefit (what connecting Home Assistant unlocks) before asking for input.
4. **Clear Action & CTA**: Every card or flow has one unmistakable primary action (`Toss Blue #3182F6`).
5. **Context-Based Journey**: Flows progress naturally without jarring context switches (e.g., tapping an unlinked Home Assistant state takes the user directly into Settings → Connect).
6. **Minimize Input & Effort**: Prefer 1-tap toggles, mDNS auto-discovery, and presets over manual typing on a countertop touchscreen.
7. **One Thing Per Page / Step**: Keep dialogs and setup steps focused on a single objective (Step 1: pick/enter HA server → Step 2: OAuth sign-in).

---

## 2. Color System

TDS recently modernized its color system around **perceptual luminance consistency (OKLCH)** across hues and a **4-tier adaptive token model** (`Target / Role / Variant / Level`) so light and dark themes switch seamlessly without ad-hoc conditional overrides.

### 2.1 Primitive Palette (Light / Static Reference)

#### Grey Scale (Neutrals, Text, Surfaces)
| Token | Hex | Typical Usage |
| :--- | :--- | :--- |
| `grey50` | `#F9FAFB` | Subtle recessed surface / nested tile background |
| `grey100` | `#F2F4F6` | **`greyBackground`** — Default page canvas behind white cards |
| `grey200` | `#E5E8EB` | Hairline dividers, inactive chip/badge fills |
| `grey300` | `#D1D6DB` | Disabled controls, inactive switch tracks |
| `grey400` | `#B0B8C1` | Placeholder text, tertiary icons |
| `grey500` | `#8B95A1` | Captions, timestamps, muted metadata |
| `grey600` | `#6B7684` | Secondary labels, inactive tab icons |
| `grey700` | `#4E5968` | Secondary body text |
| `grey800` | `#333D4B` | High-emphasis body / subheadings |
| `grey900` | `#191F28` | Primary headings & ink (never harsh `#000000`) |

#### Blue Scale (Brand & Primary Interaction — Toss Blue)
| Token | Hex | Typical Usage |
| :--- | :--- | :--- |
| `blue50` | `#E8F3FF` | Soft brand surface, active icon pill background |
| `blue100` | `#C9E2FF` | Subtle selected highlight |
| `blue200` | `#90C2FF` | Light accent / disabled-active tint |
| `blue300` | `#64A8FF` | Dark-mode readable blue text accent |
| `blue400` | `#4593FC` | Secondary blue emphasis |
| `blue500` | `#3182F6` | **Canonical Toss Blue** — Primary CTA, active device state |
| `blue600` | `#2272EB` | Pressed / active CTA state |
| `blue700–900` | `#1B64DA` – `#194AA6` | High-contrast text on `blue50` (`#1B64DA`), deep accents |

#### Semantic & Status Scales
| Scale | `50` (Soft Fill) | `500` (Primary) | `600` (Pressed/Strong) | Usage in Launcher |
| :--- | :--- | :--- | :--- | :--- |
| **Red** | `#FFEEEE` | `#F04452` | `#E42939` | Imminent transit (`Arriving` / `≤2 min`), Express bus badge, errors |
| **Orange** | `#FFF3E0` | `#FE9800` | `#FB8800` | Warm lighting indicator, HA disconnected warning |
| **Green** | — | `#03B26C` | — | HA Online dot, seats available, Subway Line 2 badge |
| **Teal** | — | `#18A5A5` | — | Climate / air quality / secondary positive accents |

### 2.2 Adaptive Surface Hierarchy (Light vs. Dark Mode)
TDS avoids pure black/white inversion (`#000000` ↔ `#FFFFFF`). Instead, dark mode uses cool charcoal/slate layers that step lighter with elevation:

| Semantic Role | Light Mode | Dark Mode | Notes |
| :--- | :--- | :--- | :--- |
| **Base Canvas (`greyBackground`)** | `#F2F4F6` (`grey100`) | `#101013` | Main screen background |
| **Card Surface (`layeredBackground`)** | `#FFFFFF` | `#17171C` | Borderless elevated cards |
| **Elevated / Modal / Sheet** | `#FFFFFF` | `#202027` | BottomSheets, dialogs, floating pills |
| **Nested Tile / Chip** | `#F9FAFB` / `#E5E8EB` | `#25252D` / `#2C2C35` | Arrival sub-boxes, inactive badges |
| **Primary Text** | `#191F28` | `#F9FAFB` | Titles, primary numbers |
| **Secondary Text** | `#4E5968` | `#B0B8C1` | Subtitles, route directions |
| **Muted Text** | `#8B95A1` | `#6B7684` | Timestamps, inactive labels |
| **Hairline Divider** | `#E5E8EB` | `rgba(255,255,255,0.07)` | Row separators inside cards |

---

## 3. Typography System

TDS abstracts typography into semantic scale tokens (`t1`–`t7`) rather than ad-hoc font sizes, pairing tight, readable line-heights with OS accessibility font scaling (`sp` in Android Compose).

### 3.1 Font Family
- **Primary UI Font**: **Pretendard** (SIL Open Font License — bundled in `app/src/main/res/font/`). Chosen as the closest open-source Neo-Grotesque match to proprietary *Toss Product Sans* for both Korean and Latin scripts.
- **Emoji / Expressive Accents**: **Tossface** (bundled in `app/src/main/res/font/`) for Toss-native emoji styling where appropriate (e.g., room/scene icons or status accents), paired with crisp vector icons for core controls.
- **Tabular Numerals**: Always apply `fontFeatureSettings = "tnum"` on clocks, indoor temperatures, and bus/subway arrival countdowns so digits never jitter during live updates.

### 3.2 TDS Typography Scale (`t1`–`t7`)
| Token | Size | Line Height | Weight (Typical) | Launcher Usage |
| :--- | :--- | :--- | :--- | :--- |
| **`t1`** | `30sp` | `40sp` | Bold (`700`) | Ambient clock / hero numbers |
| **`t2`** | `26sp` | `35sp` | Bold (`700`) | Top-level display headers |
| **`t3`** | `22sp` | `31sp` | Bold (`700`) | Tab headers (`Settings`, empty-state titles) |
| **`t4`** | `20sp` | `29sp` | Bold (`700`) | BottomSheet titles, imminent arrival callouts |
| **`t5`** | `17sp` | `25.5sp` | Bold (`700`) / SemiBold (`600`) | Section headers (`Home Controls`, `Transit Arrivals`), card titles |
| **`t6`** | `15sp` | `22.5sp` | SemiBold (`600`) / Medium (`500`) | Device names, station names, button labels |
| **`t7`** | `13sp` | `19.5sp` | Medium (`500`) / Regular (`400`) | Subtitles, stop directions, timestamps, badges, bottom nav labels |

---

## 4. Rounding (Border Radius) & Surface Separation

TDS achieves its signature friendly, approachable look through **generous rounded corners (squircle feel)** and **borderless contrast** between canvas and card—avoiding heavy drop shadows.

| Scale | Radius | Component Usage |
| :--- | :--- | :--- |
| **`xs` – `s`** | `4dp` – `8dp` | Inline route badges (`146`, `9404`), compact status tags |
| **`m` – `l`** | `12dp` – `16dp` | Text inputs, inner arrival tiles, primary CTA buttons (`16dp`), icon containers |
| **`2xl` – `3xl`** | `20dp` – `24dp` | Main content cards (`22dp`), BottomSheets (`24dp` top corners), dialogs, persistent bottom nav top corners |
| **`hero`** | `32dp` – `40dp` | Large hero/feature graphic containers (if used) |
| **`full` (Pill)** | `CircleShape` (`50%`) | Status pills (`HA Online`, `2 On`), filter chips, toggle switches |

- **Shadows**: Prefer **0dp elevation** on cards sitting on `greyBackground` (`#F2F4F6` / `#101013`). Reserve subtle elevation/scrims only for overlays (BottomSheets, floating dialogs).

---

## 5. Spacing & Layout Rhythm

TDS uses a **4dp base grid** guided by visual proximity: tight spacing within related items, generous breathing room between distinct groups.

| Token | Value | Usage |
| :--- | :--- | :--- |
| `space-1` | `4dp` | Title-to-subtitle vertical gap, icon-to-label micro gap |
| `space-2` | `8dp` | Inline chip gaps, compact row spacing |
| `space-3` | `12dp` | Bento grid gutter (`10–12dp`), icon-to-text gap in `ListRow` |
| `space-4` | `16dp` | Screen horizontal padding (`16–20dp`), internal card padding (`16–20dp`) |
| `space-5` | `20dp` | Card-to-card vertical gap, section header spacing |
| `space-6` | `24dp` | Major section separation (e.g., Home Assistant section → Transit section) |

### Toss Front 1st Gen Countertop Ergonomics (`7"`, `800×1280`)
- Users interact at arm's length (~40–80 cm) on an angled countertop stand.
- **Minimum interactive target**: `48dp` for secondary controls; `54–56dp` for primary CTAs; `≥116dp` height for Home Assistant Bento control tiles; `64–68dp` height for the bottom navigation bar.

---

## 6. Core TDS Component Patterns & Motion

### 6.1 Components
- **Button (`TDSButton`)**: Sizes `small`, `medium`, `large`, `xlarge` (primary full-width CTA: `54dp` height, `16dp` radius, bold `t6`/`t5` text). Variants: `fill` (Toss Blue `#3182F6`), `weak` (`blue50` fill + `blue700` ink, or `grey200` + `grey700`).
- **ListRow (`TDSListRow`)**: Standard 3-slot horizontal row used for transit bus lines and Settings items:
  - *Left*: `36–44dp` squircle (`12–14dp` radius) or pill badge.
  - *Contents*: 1–2 line vertical stack (`t6` bold primary + `t7` muted secondary).
  - *Right*: Bold arrival countdown, status badge, `Switch`, or chevron (`›`).
- **BottomSheet (`TDSBottomSheet`)**: `24dp` top corner radius, top center drag handle (`40×5dp`, `grey200`), dim scrim (`rgba(0,0,0,0.48)`), pinned `BottomCTA` button at the bottom. Used for the **Home Assistant Login Flow** and device detail controls (e.g., light brightness slider).
- **Switch (`TDSSwitch`)**: Pill track (`grey300` off → `blue500` on) with smooth thumb translation.

### 6.2 Tactile Motion & Feedback
- **Press Scale**: Interactive cards and buttons scale down subtly to **`0.98f`** on press (`spring` or fast `100–120ms` ease-out) accompanied by a slight surface darkening (`blue500` → `blue600` or subtle grey overlay on white cards).
- **Transitions**: Fast, purposeful ease-out / spring physics (`200–250ms` for BottomSheet slide + dimmer fade; `150ms` for state/color transitions on light toggles). Avoid bouncy or decorative animations that slow down daily home control.

---

## 7. Jetpack Compose Implementation Blueprint

When implementing in `com.jwwhangbo.tossfront_custom_launcher`, structure the theme layer under `ui/theme/` using `CompositionLocalProvider` so components read semantic TDS tokens directly (never hardcoded hex values):

- `TdsColors.kt`: Defines `TdsColorPalette` (`canvas`, `surface`, `surfaceElevated`, `surfaceSubtle`, `divider`, `inkPrimary`, `inkSecondary`, `inkMuted`, `brand`, `brandPressed`, `brandSoft`, `brandSoftInk`, `red`, `green`, `orange`) with `LightTdsColors` and `DarkTdsColors` instances.
- `TdsTypography.kt`: Defines `TdsTypography` exposing `t1` through `t7` `TextStyle`s plus a `tabular()` helper (`fontFeatureSettings = "tnum"`).
- `TdsShapes.kt`: Exposes `xs (6.dp)`, `sm (8.dp)`, `md (12.dp)`, `lg (16.dp)`, `card (22.dp)`, `sheet (24.dp)`, `pill (CircleShape)`.
- `TdsModifiers.kt`: Reusable `Modifier.tdsPressable(onClick)` providing the `0.98f` press-scale animation and pressed state feedback.
