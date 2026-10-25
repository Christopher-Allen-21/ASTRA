// Formats a number with thousands separators and a fixed number of decimal places, e.g. 560127.177 -> "560,127.18"
export function formatNumber(value: number | null | undefined, fractionDigits = 0): string {
  return (value ?? 0).toLocaleString("en-US", {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits
  });
}
