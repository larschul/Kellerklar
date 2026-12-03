// SPDX-License-Identifier: AGPL-3.0-only
import { useState, useId } from 'react';
import { useTranslation } from 'react-i18next';
import { suggestPersonalPeak } from '../../utils/personalPeak.mjs';

export default function PersonalPeakAssistant({ form, setForm }) {
  const [preference, setPreference] = useState('balanced');
  const id = useId();
  const { i18n } = useTranslation();
  const de = (i18n?.resolvedLanguage || i18n?.language || '').startsWith('de');
  const text = de ? {
    heading: 'Persönliche Reifepräferenz', early: 'Jugendliche Frische',
    balanced: 'Ausgewogene Entwicklung', late: 'Ausgeprägte Reifearomatik',
    hint: 'Teilt dein bereits festgelegtes Trinkfenster nach deinem Geschmack ein. Keine önologische Reifeprognose.',
    missing: 'Zuerst ein gültiges Trinkfenster von/bis eintragen.',
    proposal: 'Vorgeschlagener persönlicher Zielzeitraum', apply: 'Vorschlag in die Höhepunkt-Felder übernehmen',
    save: 'Erst mit dem regulären Speichern werden die Werte übernommen. Vorhandene Höhepunkt-Jahre werden beim Übernehmen ersetzt.'
  } : {
    heading: 'Personal maturity preference', early: 'Youthful freshness',
    balanced: 'Balanced development', late: 'Developed tertiary aromas',
    hint: 'Divides your existing drink window according to taste. Not a prediction of wine maturity.',
    missing: 'Enter a valid start and end year first.', proposal: 'Suggested personal target period',
    apply: 'Copy suggestion into peak fields', save: 'Changes are saved only with the normal Save action. Applying replaces any existing peak years.'
  };
  const suggested = suggestPersonalPeak(form.drinkFrom, form.drinkTo, preference);
  return (
    <div className="form-group">
      <label htmlFor={id}>{text.heading}</label>
      <select id={id} value={preference} onChange={e => setPreference(e.target.value)}>
        <option value="early">{text.early}</option>
        <option value="balanced">{text.balanced}</option>
        <option value="late">{text.late}</option>
      </select>
      <p className="help-text">{text.hint}</p>
      <p aria-live="polite">{suggested ? `${text.proposal}: ${suggested.peakFrom}–${suggested.peakUntil}` : text.missing}</p>
      <button type="button" className="btn btn-secondary" disabled={!suggested}
        onClick={() => setForm(current => {
          const next = suggestPersonalPeak(current.drinkFrom, current.drinkTo, preference);
          return next ? { ...current, peakFrom: String(next.peakFrom), peakUntil: String(next.peakUntil) } : current;
        })}>{text.apply}</button>
      <p className="help-text">{text.save}</p>
    </div>
  );
}
