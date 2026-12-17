// Leaf editors: attribute values, attribute designators and matches, each optionally taken from the Shared Library.

import React from 'react';
import {
  Autocomplete, Box, Checkbox, FormControlLabel, MenuItem, Paper, Stack, TextField, Typography, Chip,
} from '@mui/material';
import { Bookmark } from '@mui/icons-material';
import type {
  SharedComponentDto, SharedComponentKind, XacmlAttributeValue, XacmlDesignator, XacmlMatch,
} from '../../api/types';
import { KIND_LABELS, XacmlScopeProvider, useComponents, useXacmlData, useXacmlScope } from './XacmlContext';
import { STRING, matchFunctions, shortType } from './model';

// ── Shared Library picker ──────────────────────────────────────────────────────────────────────

/**
 * "Defined here" or one of the Shared Library's components of {@code kind}. Shows nothing when the scope offers
 * no component of that kind and none is selected.
 */
export function SharedPick({ kind, selectedId, onPick, onDetach }: {
  kind: SharedComponentKind;
  selectedId?: string;
  onPick: (component: SharedComponentDto) => void;
  onDetach: () => void;
}) {
  const options = useComponents(kind);
  const { readOnly } = useXacmlScope();
  const { components } = useXacmlData();
  if (options.length === 0 && !selectedId) return null;
  const missing = selectedId && !components.some(c => c.id === selectedId);
  return (
    <TextField
      select size="small" sx={{ minWidth: 220 }} disabled={readOnly}
      label={`${KIND_LABELS[kind].one} from Shared Library`}
      value={selectedId ?? ''}
      onChange={e => {
        const id = e.target.value;
        if (!id) { onDetach(); return; }
        const c = components.find(x => x.id === id);
        if (c) onPick(c);
      }}
    >
      <MenuItem value=""><em>Defined here</em></MenuItem>
      {missing && <MenuItem value={selectedId}>Missing shared item</MenuItem>}
      {options.map(c => <MenuItem key={c.id} value={c.id}>{c.name}</MenuItem>)}
    </TextField>
  );
}

/** A marker that the content shown comes from the Shared Library and is changed there. */
export function SharedNote({ id }: { id: string }) {
  const { components } = useXacmlData();
  const c = components.find(x => x.id === id);
  return (
    <Chip size="small" color={c ? 'secondary' : 'error'} variant="outlined" icon={<Bookmark />}
      label={c ? `Shared: ${c.name} (read only here)` : 'The shared item no longer exists'} />
  );
}

// ── Data types and categories ──────────────────────────────────────────────────────────────────

export function DataTypeSelect({ value, onChange, label = 'Data type' }: { value: string; onChange: (v: string) => void; label?: string }) {
  const { catalog } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const known = catalog?.dataTypes ?? [{ id: STRING, shortName: 'string' }];
  return (
    <TextField select size="small" label={label} value={value} disabled={readOnly} sx={{ minWidth: 150 }}
      onChange={e => onChange(e.target.value)}>
      {!known.some(t => t.id === value) && value && <MenuItem value={value}>{value}</MenuItem>}
      {known.map(t => <MenuItem key={t.id} value={t.id}>{t.shortName}</MenuItem>)}
    </TextField>
  );
}

export function CategoryField({ value, onChange }: { value: string; onChange: (v: string) => void }) {
  const { catalog } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const options = catalog?.categories ?? [];
  return (
    <Autocomplete
      freeSolo size="small" disabled={readOnly} sx={{ minWidth: 220, flex: 1 }}
      options={options.map(c => c.id)}
      getOptionLabel={id => options.find(c => c.id === id)?.label ?? id}
      value={value}
      onChange={(_, v) => onChange(v ?? '')}
      onInputChange={(_, v, reason) => { if (reason === 'input') onChange(options.find(c => c.label === v)?.id ?? v); }}
      renderInput={params => <TextField {...params} label="Category" required />}
    />
  );
}

// ── Attribute value ────────────────────────────────────────────────────────────────────────────

/**
 * @param allowList offer "several values": in a match each value is tried in turn, in an expression they form a bag
 */
export function ValueEditor({ value, onChange, label = 'Value', allowList = true, fixedType }: {
  value: XacmlAttributeValue;
  onChange: (v: XacmlAttributeValue) => void;
  label?: string;
  allowList?: boolean;
  /** The data type is set by something else (the match's attribute). */
  fixedType?: boolean;
}) {
  const { components } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const shared = value.sharedComponentId ? components.find(c => c.id === value.sharedComponentId)?.value : undefined;
  const shown = value.sharedComponentId && shared ? shared : value;
  const ro = readOnly || !!value.sharedComponentId;
  const isList = shown.values !== undefined && shown.values !== null;

  return (
    <Stack spacing={1}>
      <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
        <SharedPick kind="Value" selectedId={value.sharedComponentId}
          onPick={c => onChange({ ...(c.value ?? { dataType: STRING, value: '' }), sharedComponentId: c.id })}
          onDetach={() => onChange({ ...shown, sharedComponentId: undefined })} />
        {value.sharedComponentId && <SharedNote id={value.sharedComponentId} />}
      </Stack>
      <XacmlScopeProvider readOnly={ro}>
        <Stack direction="row" spacing={1} alignItems="flex-start" flexWrap="wrap" useFlexGap>
          {!fixedType && <DataTypeSelect value={shown.dataType} onChange={dataType => onChange({ ...value, dataType })} />}
          {isList ? (
            <TextField size="small" label={`${label}s (one per line)`} multiline minRows={2} disabled={ro} sx={{ flex: 1, minWidth: 200 }}
              value={(shown.values ?? []).join('\n')}
              onChange={e => onChange({ ...value, value: '', values: e.target.value.split('\n') })} />
          ) : (
            <TextField size="small" label={label} disabled={ro} sx={{ flex: 1, minWidth: 200 }}
              value={shown.value ?? ''} onChange={e => onChange({ ...value, value: e.target.value })} />
          )}
          {allowList && !ro && (
            <FormControlLabel
              control={<Checkbox size="small" checked={isList}
                onChange={e => onChange(e.target.checked
                  ? { ...value, values: shown.value ? [shown.value] : [''], value: '' }
                  : { ...value, value: (shown.values ?? [])[0] ?? '', values: undefined })} />}
              label="Several values"
            />
          )}
        </Stack>
      </XacmlScopeProvider>
    </Stack>
  );
}

// ── Attribute designator ───────────────────────────────────────────────────────────────────────

export function DesignatorEditor({ designator, onChange, title = 'Attribute' }: {
  designator: XacmlDesignator;
  onChange: (d: XacmlDesignator) => void;
  title?: string;
}) {
  const { catalog, components } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const shared = designator.sharedComponentId ? components.find(c => c.id === designator.sharedComponentId)?.attribute : undefined;
  const shown = designator.sharedComponentId && shared ? shared : designator;
  const ro = readOnly || !!designator.sharedComponentId;
  const set = (patch: Partial<XacmlDesignator>) => onChange({ ...designator, ...patch });

  return (
    <Stack spacing={1}>
      <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
        <Typography variant="caption" color="text.secondary" sx={{ minWidth: 70 }}>{title}</Typography>
        <SharedPick kind="Attribute" selectedId={designator.sharedComponentId}
          onPick={c => onChange({ ...(c.attribute as XacmlDesignator), sharedComponentId: c.id })}
          onDetach={() => onChange({ ...shown, sharedComponentId: undefined })} />
        {designator.sharedComponentId && <SharedNote id={designator.sharedComponentId} />}
      </Stack>
      <XacmlScopeProvider readOnly={ro}>
        <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
          <CategoryField value={shown.category} onChange={category => set({ category })} />
          <Autocomplete
            freeSolo size="small" disabled={ro} sx={{ minWidth: 240, flex: 1 }}
            options={catalog?.commonAttributes ?? []}
            value={shown.attributeId}
            onChange={(_, v) => set({ attributeId: v ?? '' })}
            onInputChange={(_, v, reason) => { if (reason === 'input') set({ attributeId: v }); }}
            renderInput={params => <TextField {...params} label="Attribute id" required />}
          />
          <DataTypeSelect value={shown.dataType} onChange={dataType => set({ dataType })} />
          <TextField size="small" label="Issuer" disabled={ro} value={shown.issuer ?? ''} sx={{ width: 140 }}
            onChange={e => set({ issuer: e.target.value || undefined })} />
          <FormControlLabel disabled={ro}
            control={<Checkbox size="small" checked={shown.mustBePresent} onChange={e => set({ mustBePresent: e.target.checked })} />}
            label="Must be present" />
        </Stack>
      </XacmlScopeProvider>
    </Stack>
  );
}

// ── Match ──────────────────────────────────────────────────────────────────────────────────────

/** A XACML Match: the function compares the value (first) with each value of the attribute (second). */
export function MatchEditor({ match, onChange, actions }: {
  match: XacmlMatch;
  onChange: (m: XacmlMatch) => void;
  actions?: React.ReactNode;
}) {
  const { catalog, components } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const shared = match.sharedComponentId ? components.find(c => c.id === match.sharedComponentId)?.match : undefined;
  const shown = match.sharedComponentId && shared ? shared : match;
  const ro = readOnly || !!match.sharedComponentId;
  const functions = matchFunctions(catalog);

  const setFunction = (matchId: string) => {
    const f = functions.find(x => x.id === matchId);
    const type = f?.parameters[0]?.dataType;
    onChange({
      ...match, matchId,
      // The function's argument type decides the value's and the attribute's data type.
      value: type ? { ...match.value, dataType: type } : match.value,
      designator: type ? { ...match.designator, dataType: f?.parameters[1]?.dataType ?? type } : match.designator,
    });
  };

  return (
    <Paper variant="outlined" sx={{ p: 1.5 }}>
      <Stack spacing={1.5}>
        <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
          <SharedPick kind="Match" selectedId={match.sharedComponentId}
            onPick={c => onChange({ ...(c.match as XacmlMatch), sharedComponentId: c.id })}
            onDetach={() => onChange({ ...shown, sharedComponentId: undefined })} />
          {match.sharedComponentId && <SharedNote id={match.sharedComponentId} />}
          <Box sx={{ flex: 1 }} />
          {actions}
        </Stack>
        <XacmlScopeProvider readOnly={ro} kinds={ro ? [] : undefined}>
          <Autocomplete
            size="small" disabled={ro}
            options={functions.map(f => f.id)}
            groupBy={id => functions.find(f => f.id === id)?.group ?? ''}
            getOptionLabel={id => {
              const f = functions.find(x => x.id === id);
              return f ? `${f.name} (${shortType(catalog, f.parameters[0].dataType)})` : id;
            }}
            value={shown.matchId}
            onChange={(_, v) => v && setFunction(v)}
            renderInput={params => <TextField {...params} label="Match function" required />}
          />
          <ValueEditor value={shown.value} fixedType
            onChange={value => onChange({ ...match, value })} />
          <DesignatorEditor designator={shown.designator}
            onChange={designator => onChange({ ...match, designator })} />
        </XacmlScopeProvider>
      </Stack>
    </Paper>
  );
}
