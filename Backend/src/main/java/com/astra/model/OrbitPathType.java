package com.astra.model;

public enum OrbitPathType {
    EQUATORIAL, // orbits along Earth's equator; inclination of 0 degrees (prograde) or 180 degrees (retrograde)
    INCLINED, // orbits at an angle relative to the Earth's equator with an inclination between 0 and 90 degrees
    POLAR, // orbits over Earth's poles; inclination of 90 degrees 
    SUN_SYNCHRONOUS, // orbits at near-polar inclination that allows the satellite to pass over the same part of the Earth at roughly the same local solar time; usually slightly greater than 90 degrees inclination
    HIGHLY_ELLIPTICAL, // orbits at high orbital eccentricity producing a long, stretched-out elliptical orbit rather than a circular one
    CUSTOM // user-defined orbit path type; allows for flexibility in defining unique orbits that do not fit into the standard categories
}