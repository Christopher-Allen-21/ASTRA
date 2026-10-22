package com.astra.service;

import com.astra.service.SatelliteTemperatureCalculator;

/** Dependency-free regression checks; run with java after compiling both files. */
public final class SatelliteTemperatureCalculatorTest {
    public static void main(String[] args) {
        var calculator = new SatelliteTemperatureCalculator();
        var day = calculator.calculate(400_000, 0);
        var night = calculator.calculate(400_000, 180);
        check(!day.eclipsed() && night.eclipsed(), "noon/midnight eclipse geometry");
        check(day.temperatureKelvin() > night.temperatureKelvin(), "day warmer than night");
        check(night.solarHeating() == 0 && night.earthInfraredHeating() > 0,
                "Earth infrared remains in eclipse");
        check(!calculator.calculate(400_000, 90).eclipsed(), "terminator sees Sun");
        check(!calculator.calculate(400_000, 109).eclipsed()
                && calculator.calculate(400_000, 111).eclipsed(), "LEO shadow boundary");
        check(calculator.calculate(35_786_000, 180).temperatureKelvin() < night.temperatureKelvin(),
                "Earth heating falls with altitude");
        double emitted = 0.8 * 5.670374419e-8 * Math.pow(day.temperatureKelvin(), 4);
        check(Math.abs(emitted - day.solarHeating() - day.albedoHeating()
                - day.earthInfraredHeating()) < 1e-8, "energy balance");
        var heated = calculator.calculate(400_000, 180, 149_597_870_700.0,
                new SatelliteTemperatureCalculator.ThermalProperties(0.6, 0.8, 20));
        check(heated.temperatureKelvin() > night.temperatureKelvin(), "internal heat");
        check(Math.abs(day.temperatureKelvin() - day.temperatureCelsius() - 273.15) < 1e-10,
                "temperature units");
        rejects(() -> calculator.calculate(-1, 0));
        rejects(() -> calculator.calculate(Double.NaN, 0));
        rejects(() -> calculator.calculate(400_000, 181));
        rejects(() -> calculator.calculate(400_000, 0, Double.POSITIVE_INFINITY, null));
        rejects(() -> new SatelliteTemperatureCalculator.ThermalProperties(0.6, 0, 0));
        System.out.printf("All thermal checks passed. 400 km: noon %.2f °C, midnight %.2f °C%n",
                day.temperatureCelsius(), night.temperatureCelsius());
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected invalid input rejection");
    }
}
