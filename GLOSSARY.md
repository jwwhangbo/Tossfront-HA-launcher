# Toss Front Custom Launcher

A custom home dashboard for Toss Front 1st Gen that controls local smart-home equipment and displays nearby public transit arrivals.

## Language

### Home Assistant

**Server**:
A Home Assistant installation running on the local home Wi-Fi network that the launcher authenticates with, observes, and controls.
_Avoid_: Instance, hub, host, backend, bridge

**Discovered Server**:
A **Server** advertising its presence on the local home Wi-Fi network, independent of whether the launcher has authenticated with it.
_Avoid_: Discovered device, scanned host

**Area**:
A named room or physical zone in the home used to organize **Entities**, imported from the **Server** when an **Entity** is pinned and locally editable on the launcher for display purposes.
_Avoid_: Room, zone, group

**Entity**:
An individual addressable point of state (and optionally control) on a **Server** (such as a **Light** or **Weather**), optionally associated with an **Area**.
_Avoid_: Device, accessory, appliance, widget

**Pinned Entity**:
An **Entity** selected and ordered by the user for quick access on the launcher's primary home screen.
_Avoid_: Favorite device, bookmarked device, shortcut, widget

**Light**:
A controllable illumination **Entity** that can be switched on or off and, depending on its capabilities, adjusted for brightness, white color temperature, or chromatic color.
_Avoid_: Bulb, lamp, fixture

**Weather**:
A read-only meteorological **Entity** (`weather.*`) reporting current conditions and measurements (such as temperature, humidity, wind, and pressure) and, when advertised by the **Server**, on-demand forecasts (daily, hourly, or twice-daily).
_Avoid_: Forecast widget, weather sensor, weather station
