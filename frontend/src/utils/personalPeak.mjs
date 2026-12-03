// SPDX-License-Identifier: AGPL-3.0-only
// Kellerklar addition: preference-based allocation, not a maturity forecast.
export function suggestPersonalPeak(fromInput, toInput, preference) {
  function parseYear(value) {
    if (typeof value !== 'number' && typeof value !== 'string') return null;
    if (typeof value === 'string' && !/^\d{4}$/.test(value.trim())) return null;
    const year = Number(value);
    return Number.isInteger(year) && year >= 1900 && year <= 2200 ? year : null;
  }
  const from = parseYear(fromInput), to = parseYear(toInput);
  if (from === null || to === null || from > to) return null;
  const index = ['early', 'balanced', 'late'].indexOf(preference);
  if (index < 0) return null;
  const span = to - from;
  // Overlap at the boundary is intentional for short year-only windows.
  return { peakFrom: from + Math.floor(span * index / 3),
    peakUntil: from + Math.ceil(span * (index + 1) / 3) };
}
