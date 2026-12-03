// SPDX-License-Identifier: AGPL-3.0-only
import React, { useState } from 'react';
import { render, screen, fireEvent, cleanup } from '@testing-library/react';
import { afterEach, test, expect, vi } from 'vitest';
import PersonalPeakAssistant from './PersonalPeakAssistant';

const translation = vi.hoisted(() => ({ i18n: { language: 'de-CH' } }));
vi.mock('react-i18next', () => ({ useTranslation: () => translation }));
afterEach(cleanup);

function Harness({ initial, onSubmit }) {
  const [form, setForm] = useState(initial);
  return <form onSubmit={e => { e.preventDefault(); onSubmit(form); }}>
    <PersonalPeakAssistant form={form} setForm={setForm} />
    <output data-testid="form">{JSON.stringify(form)}</output>
    <button type="submit">Speichern</button>
  </form>;
}
const base = { drinkFrom: '2026', drinkTo: '2035', peakFrom: '2027', peakUntil: '2028', notes: 'keep' };
const readForm = () => JSON.parse(screen.getByTestId('form').textContent);
const apply = () => screen.getByRole('button', { name: 'Vorschlag in die Höhepunkt-Felder übernehmen' });

test('preference change is preview only; explicit apply alters only peak fields and does not submit', () => {
  const onSubmit = vi.fn();
  render(<Harness initial={base} onSubmit={onSubmit} />);
  fireEvent.change(screen.getByLabelText('Persönliche Reifepräferenz'), { target: { value: 'late' } });
  expect(screen.getByText(/2032–2035/)).toBeTruthy();
  expect(readForm()).toEqual(base);
  fireEvent.click(apply());
  expect(readForm()).toEqual({ ...base, peakFrom: '2032', peakUntil: '2035' });
  expect(onSubmit).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
  expect(onSubmit).toHaveBeenCalledWith({ ...base, peakFrom: '2032', peakUntil: '2035' });
});
test('incomplete or reversed window cannot overwrite existing peak fields', () => {
  for (const initial of [{...base, drinkTo: ''}, {...base, drinkFrom: '2040'}]) {
    const onSubmit = vi.fn();
    const view = render(<Harness initial={initial} onSubmit={onSubmit} />);
    expect(apply().disabled).toBe(true);
    fireEvent.click(apply());
    expect(readForm()).toEqual(initial);
    expect(onSubmit).not.toHaveBeenCalled();
    view.unmount();
  }
});

test('missing translation instance falls back to English without changing form', () => {
  const previous = translation.i18n;
  try {
    translation.i18n = undefined;
    render(<Harness initial={base} onSubmit={vi.fn()} />);
    expect(screen.getByLabelText('Personal maturity preference')).toBeTruthy();
    expect(readForm()).toEqual(base);
  } finally { translation.i18n = previous; }
});
