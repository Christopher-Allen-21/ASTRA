package com.astra.model;

public enum OrbitAltitudeType {
    LEO, // low earth orbit; ranges from 160 km to 2,000 km above the Earth's surface
    MEO, // medium earth orbit; ranges from 2,000 km to 35,500 km above the Earth's surface
    GEO, // geostationary orbit; sits at 35,786 km above the Earth's surface
    ABOVE_GEO, // above geostationary orbit; above 35,786 km above the Earth's surface
    CUSTOM // user-defined orbit altitude type; must be greater than the Earth's equatorial radius (6,378,137 meters)
}