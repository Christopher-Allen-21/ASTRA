# Satellite temperature estimate
`SatelliteTemperatureCalculator` is a calculator for a
uniform-temperature spherical spacecraft. Altitude is in meters above a spherical
Earth with radius 6,371,000 m. The angle at Earth's center between the satellite
and Sun is in degrees: 0 means noon, 90 the terminator, and 180 midnight.

The overload accepting Earth–Sun distance in meters and `ThermalProperties` allows
custom solar absorptivity, infrared emissivity, and internal heat per square meter
of total radiating surface. Defaults are 0.6, 0.8, and 0 W/m² respectively; these
are illustrative assumptions, not calibrated satellite properties. Supported
altitudes are greater than zero through 1e9 m, Earth–Sun distances 1e10–1e13 m,
absorptivity 0–1, emissivity 1e-6–1, and internal heating 0–1e6 W/m².
Invalid or nonfinite inputs throw `IllegalArgumentException`.

## Simulation and REST API
`SpacecraftTemperature.celsius(state)` uses the satellite position and Sun position
in the same Earth-centered frame at the propagated simulation date.
`OrbitalSimulationService` calculates and saves the Celsius temperature on
initialization and every scheduled propagation step.

## Physics and limitations
The equilibrium balance per unit total surface area is
`epsilon * sigma * T^4 = solar + albedo + Earth infrared + internal heat`.
Direct solar irradiance is 1361 W/m² at 1 AU with inverse-square distance scaling.
A sphere has projected area equal to one quarter of its surface area. A line
segment from satellite to Sun intersecting Earth removes direct solar heating.
Earth infrared uses 237 W/m² and the spherical spacecraft view factor
`(1 - sqrt(1 - (EarthRadius / orbitalRadius)^2)) / 2`.
Reflected sunlight uses albedo 0.30, the same view factor, and the positive
cosine of the Earth-centered Sun angle as a local dayside approximation.

These heating terms follow the framework described in
[NASA's spacecraft thermal-control overview](https://www.nasa.gov/smallsat-institute/sst-soa/thermal-control/).
This is a simulation estimate of **equilibrium**, not instantaneous temperature.
It excludes thermal inertia, attitude, individual components, atmospheric heating,
partial eclipses, and spatial variations in Earth radiation. Albedo near the
terminator is approximate. For temperature evolving over time, a future integrator
must use satellite heat capacity and the net heat balance over each time step.
