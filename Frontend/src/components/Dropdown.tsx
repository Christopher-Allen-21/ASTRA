import { useEffect, useLayoutEffect, useRef, useState, type SelectHTMLAttributes } from "react";
import { createPortal } from "react-dom";

export type DropdownOption = { value: string; label: string; disabled?: boolean };

type DropdownProps = Omit<SelectHTMLAttributes<HTMLSelectElement>, "children" | "value" | "defaultValue" | "onChange"> & {
  options: DropdownOption[];
  value?: string;
  defaultValue?: string;
  onValueChange?: (value: string) => void;
  // Classes for the visible field, in place of the select's own styling
  triggerClassName?: string;
};

type Placement = { left: number; width: number; top?: number; bottom?: number; maxHeight: number };

// Space kept between the field, the list and the screen edges (px)
const GAP = 4;
const EDGE = 8;
const MAX_LIST_HEIGHT = 320;
// Open upward when less than this fits below the field
const MIN_SPACE_BELOW = 200;

/**
 * A select whose option list is drawn by the page, not the browser. Phones draw native select popups at their own
 * size and position (tiny and detached from the field in some browsers), so tapping the field opens a list anchored
 * to it with large touch targets instead. A real <select> stays underneath for form data, validation, the keyboard
 * and screen readers; the visible field and list are hidden from assistive technology so nothing is announced twice.
 */
export default function Dropdown({ options, value, defaultValue = "", onValueChange, triggerClassName = "astra-select", className = "", disabled, ...selectProps }: DropdownProps) {
  const [uncontrolledValue, setUncontrolledValue] = useState(defaultValue);
  const current = value ?? uncontrolledValue;
  const [placement, setPlacement] = useState<Placement | null>(null);
  const open = placement != null;

  const triggerRef = useRef<HTMLButtonElement>(null);
  const listRef = useRef<HTMLUListElement>(null);

  const choose = (next: string) => {
    if (value === undefined) setUncontrolledValue(next);
    onValueChange?.(next);
  };

  const place = () => {
    const trigger = triggerRef.current;
    if (!trigger) return;
    const rect = trigger.getBoundingClientRect();
    const spaceBelow = window.innerHeight - rect.bottom - GAP - EDGE;
    const spaceAbove = rect.top - GAP - EDGE;
    const openUp = spaceBelow < MIN_SPACE_BELOW && spaceAbove > spaceBelow;
    const maxHeight = Math.min(MAX_LIST_HEIGHT, openUp ? spaceAbove : spaceBelow);
    setPlacement(openUp
      ? { left: rect.left, width: rect.width, bottom: window.innerHeight - rect.top + GAP, maxHeight }
      : { left: rect.left, width: rect.width, top: rect.bottom + GAP, maxHeight });
  };

  // Keep the list attached to the field while the page scrolls or resizes, and close it on an outside tap or Escape
  useEffect(() => {
    if (!open) return;

    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node;
      if (!triggerRef.current?.contains(target) && !listRef.current?.contains(target)) setPlacement(null);
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setPlacement(null);
    };
    const onScroll = (event: Event) => {
      if (!listRef.current?.contains(event.target as Node)) place();
    };

    document.addEventListener("pointerdown", onPointerDown, true);
    document.addEventListener("keydown", onKeyDown);
    window.addEventListener("scroll", onScroll, true);
    window.addEventListener("resize", place);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown, true);
      document.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("scroll", onScroll, true);
      window.removeEventListener("resize", place);
    };
  }, [open]);

  // Show the current choice when the list opens
  useLayoutEffect(() => {
    if (open) listRef.current?.querySelector<HTMLElement>("[data-selected='true']")?.scrollIntoView?.({ block: "nearest" });
  }, [open]);

  useEffect(() => {
    if (disabled) setPlacement(null);
  }, [disabled]);

  const selected = options.find(option => option.value === current);
  const isPlaceholder = !selected || selected.disabled;

  return (
    <div className={`relative ${className}`}>
      <select
        {...selectProps}
        disabled={disabled}
        value={current}
        onChange={event => choose(event.target.value)}
        className="peer pointer-events-none absolute inset-0 h-full w-full opacity-0"
      >
        {options.map(option => (
          <option key={option.value} value={option.value} disabled={option.disabled}>{option.label}</option>
        ))}
      </select>

      <button
        ref={triggerRef}
        type="button"
        tabIndex={-1}
        aria-hidden="true"
        disabled={disabled}
        onClick={() => (open ? setPlacement(null) : place())}
        className={`${triggerClassName} block w-full truncate text-left peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-blue-400 ${isPlaceholder ? "text-slate-400" : ""}`}
      >
        {selected?.label ?? " "}
      </button>

      {placement && typeof document !== "undefined" && createPortal(
        <ul
          ref={listRef}
          aria-hidden="true"
          style={{ left: placement.left, width: placement.width, top: placement.top, bottom: placement.bottom, maxHeight: placement.maxHeight }}
          className="fixed z-10001 overflow-y-auto overscroll-contain rounded-md border border-slate-600 bg-slate-900 py-1 text-slate-200 shadow-xl shadow-black/50"
        >
          {options.map(option => {
            const isSelected = option.value === current;
            return (
              <li
                key={option.value}
                data-selected={isSelected}
                onClick={() => {
                  if (option.disabled) return;
                  choose(option.value);
                  setPlacement(null);
                }}
                className={`flex items-center justify-between gap-3 px-4 py-3 text-base sm:py-2 sm:text-sm ${option.disabled
                  ? "cursor-default text-slate-500"
                  : isSelected
                    ? "cursor-pointer bg-blue-900/50 font-bold text-blue-200"
                    : "cursor-pointer hover:bg-slate-800 active:bg-slate-700"}`}
              >
                <span className="min-w-0 break-words">{option.label}</span>
                {isSelected && !option.disabled && <span aria-hidden="true" className="text-blue-300">✓</span>}
              </li>
            );
          })}
        </ul>,
        document.body
      )}
    </div>
  );
}
