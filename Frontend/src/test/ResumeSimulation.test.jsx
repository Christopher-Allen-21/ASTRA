import React from "react";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import "@testing-library/jest-dom";
import CreateGroundStation from "../pages/CreateGroundStation";

const submitForm = () => {
  fireEvent.change(screen.getByPlaceholderText("Name"), { target: { value: "Houston" } });
  fireEvent.change(screen.getByPlaceholderText("Latitude"), { target: { value: "29" } });
  fireEvent.change(screen.getByPlaceholderText("Longitude"), { target: { value: "-95" } });
  fireEvent.change(screen.getByPlaceholderText("Altitude"), { target: { value: "0" } });
  fireEvent.click(screen.getByRole("button", { name: "Create" }));
};

describe("Resume Simulation button on asset screens", () => {
  const assign = vi.fn();

  beforeEach(() => {
    vi.stubGlobal("location", {
      assign,
      origin: "http://localhost:3000",
      pathname: "/create-ground-station",
      search: "?returnTo=%2Fmission-control%3Fscenario%3Dfreeplay",
    });
    window.alert = vi.fn();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    assign.mockClear();
  });

  test("Resumes the simulation before returning to it once the action succeeds", async () => {
    global.fetch = vi.fn().mockResolvedValue({ ok: true, status: 200 });
    render(<CreateGroundStation />);
    expect(screen.queryByRole("button", { name: "Resume Simulation" })).not.toBeInTheDocument();

    submitForm();
    fireEvent.click(await screen.findByRole("button", { name: "Resume Simulation" }));

    await waitFor(() => expect(assign).toHaveBeenCalledWith("/mission-control?scenario=freeplay"));
    expect(global.fetch).toHaveBeenLastCalledWith(
      expect.stringContaining("/api/simulation/pause"),
      expect.objectContaining({ method: "POST", body: JSON.stringify({ paused: false }) })
    );
  });

  test("Back returns to the settings menu without resuming", async () => {
    global.fetch = vi.fn();
    render(<CreateGroundStation />);

    expect(screen.getByRole("link", { name: /BACK/i })).toHaveAttribute("href", "/mission-control?scenario=freeplay&settings=open");
    expect(global.fetch).not.toHaveBeenCalled();
  });

  test("Resume Simulation button is not shown when creating an asset fails", async () => {
    global.fetch = vi.fn().mockResolvedValue({ ok: false, status: 500, statusText: "Error", text: async () => "" });
    render(<CreateGroundStation />);

    submitForm();

    expect(await screen.findByRole("alert")).toHaveTextContent("Could not create ground station");
    expect(screen.queryByRole("button", { name: "Resume Simulation" })).not.toBeInTheDocument();
  });

  test("If resuming the simulation fails, an error is displayed", async () => {
    global.fetch = vi.fn()
      .mockResolvedValueOnce({ ok: true, status: 200 })
      .mockResolvedValueOnce({ ok: false, status: 500 });
    render(<CreateGroundStation />);

    submitForm();
    fireEvent.click(await screen.findByRole("button", { name: "Resume Simulation" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Unable to resume simulation (500)");
    expect(assign).not.toHaveBeenCalled();
  });
});
