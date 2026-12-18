# Public Transit Times

Tracks real-time Korean public bus arrivals and records historical arrival times at user-selected boarding points so commuters can compare today's buses against the previous two weeks.

## Language

**Bus Stop**:
A physical roadside boarding point for buses traveling in a specific direction.
_Avoid_: Station, node, platform

**Bus Route**:
A numbered or named public bus service operating along a fixed sequence of **Bus Stops**.
_Avoid_: Bus line, line, bus

**Pinned Bus Route**:
A user-selected pairing of a **Bus Stop** and a **Bus Route** (disambiguated by stop sequence when a loop route visits the same **Bus Stop** twice) tracked for live countdowns and historical comparison.
_Avoid_: Pinned bus, pinned stop, favorite bus, bookmarked route

**Live Arrival**:
The current real-time prediction for approaching vehicles on a **Pinned Bus Route**, including estimated time until arrival, stops remaining, operational status, and (where reported) **Remaining Seats**.
_Avoid_: Timetable, schedule, arrival record

**Remaining Seats**:
The live count of unoccupied passenger seats reported for an approaching vehicle on seat-oriented **Bus Routes** (such as Gyeonggi express and commuter buses), distinct from an unreported seat count on standard city buses.
_Avoid_: Capacity, headcount, crowding

**Arrival Record**:
An estimated historical timestamp of when a vehicle on a **Pinned Bus Route** reached its **Bus Stop**, inferred from consecutive **Live Arrival** observations.
_Avoid_: Actual schedule, departure log, check-in

**Active Hours**:
The daily Korea Standard Time window during which the plugin continues polling **Pinned Bus Routes** in the background to capture **Arrival Records** even while the home screen is not interactive.
_Avoid_: Business hours, service hours, operating hours
