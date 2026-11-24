import React from "react";
import { afterEach, describe, expect, test } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import "@testing-library/jest-dom";
import CreateGroundStation from "../pages/CreateGroundStation";

describe("Create ground station presets", () => {
  afterEach(() => {
    localStorage.clear();
  });

  test.each([
    ["Johnson Space Center", "29.5593", "-95.09"],
    ["Kennedy Space Center", "28.5729", "-80.649"],
  ])("In free play, choosing %s fills in its location", (name, latitude, longitude) => {
    localStorage.setItem("astra_mode", "FREE_PLAY");
    render(<CreateGroundStation />);

    fireEvent.click(screen.getByRole("button", { name }));

    expect(screen.getByPlaceholderText("Name")).toHaveValue(name);
    expect(screen.getByPlaceholderText("Latitude")).toHaveValue(Number(latitude));
    expect(screen.getByPlaceholderText("Longitude")).toHaveValue(Number(longitude));
    expect(screen.getByPlaceholderText("Altitude")).toHaveValue(0);
  });

  test("Presets are not offered outside free play", () => {
    localStorage.setItem("astra_mode", "SCENARIO");
    render(<CreateGroundStation />);

    expect(screen.queryByRole("button", { name: "Johnson Space Center" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Kennedy Space Center" })).not.toBeInTheDocument();
  });
});
