// XACML targets: AnyOf (condition groups, all must hold) of AllOf (alternatives, one must hold) of Matches (all must hold).

import React from 'react';
import { Box, Button, Chip, MenuItem, Paper, Stack, TextField, Typography } from '@mui/material';
import { Add, Close } from '@mui/icons-material';
import type { XacmlAllOf, XacmlAnyOf, XacmlTarget } from '../../api/types';
import { MatchEditor, SharedNote, SharedPick } from './Fields';
import { XacmlScopeProvider, useXacmlData, useXacmlScope } from './XacmlContext';
import { newAllOf, newAnyOf, newMatch, normalizeTarget, removeAt, replaceAt } from './model';

export function RemoveButton({ onClick, label = 'Remove' }: { onClick: () => void; label?: string }) {
  const { readOnly } = useXacmlScope();
  if (readOnly) return null;
  return <Button size="small" color="error" startIcon={<Close />} onClick={onClick}>{label}</Button>;
}

export function AddButton({ onClick, children }: { onClick: () => void; children: React.ReactNode }) {
  const { readOnly } = useXacmlScope();
  if (readOnly) return null;
  return <Button size="small" variant="outlined" startIcon={<Add />} onClick={onClick}>{children}</Button>;
}

function AllOfEditor({ allOf, onChange, onRemove, index }: {
  allOf: XacmlAllOf; onChange: (a: XacmlAllOf) => void; onRemove: () => void; index: number;
}) {
  return (
    <Box sx={{ pl: 1.5, borderLeft: 3, borderColor: 'divider' }}>
      <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 1 }}>
        <Typography variant="subtitle2">{index === 0 ? 'All of these' : 'Or all of these'}</Typography>
        <Box sx={{ flex: 1 }} />
        <RemoveButton onClick={onRemove} label="Remove alternative" />
      </Stack>
      <Stack spacing={1}>
        {allOf.matches.map((m, i) => (
          <MatchEditor key={i} match={m}
            onChange={match => onChange({ matches: replaceAt(allOf.matches, i, match) })}
            actions={<RemoveButton onClick={() => onChange({ matches: removeAt(allOf.matches, i) })} />} />
        ))}
        <Box><AddButton onClick={() => onChange({ matches: [...allOf.matches, newMatch()] })}>Add match</AddButton></Box>
      </Stack>
    </Box>
  );
}

/** An AnyOf: one of its alternatives (AllOf) must hold. May be a shared condition group. */
export function ConditionGroupEditor({ anyOf, onChange, onRemove, title = 'Condition group' }: {
  anyOf: XacmlAnyOf; onChange: (a: XacmlAnyOf) => void; onRemove?: () => void; title?: string;
}) {
  const { components } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const shared = anyOf.sharedComponentId ? components.find(c => c.id === anyOf.sharedComponentId)?.conditionGroup : undefined;
  const shown = anyOf.sharedComponentId && shared ? shared : anyOf;
  const ro = readOnly || !!anyOf.sharedComponentId;
  const allOf = shown.allOf ?? [];

  return (
    <Paper variant="outlined" sx={{ p: 1.5 }}>
      <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap" useFlexGap sx={{ mb: 1 }}>
        <Typography variant="subtitle2">{title}</Typography>
        <SharedPick kind="ConditionGroup" selectedId={anyOf.sharedComponentId}
          onPick={c => onChange({ ...(c.conditionGroup as XacmlAnyOf), sharedComponentId: c.id })}
          onDetach={() => onChange({ allOf, sharedComponentId: undefined })} />
        {anyOf.sharedComponentId && <SharedNote id={anyOf.sharedComponentId} />}
        <Box sx={{ flex: 1 }} />
        {onRemove && <RemoveButton onClick={onRemove} />}
      </Stack>
      <XacmlScopeProvider readOnly={ro} kinds={ro ? [] : undefined}>
        <Stack spacing={1.5}>
          {allOf.length === 0 && <Typography variant="caption" color="text.secondary">An empty group never matches; add an alternative.</Typography>}
          {allOf.map((a, i) => (
            <AllOfEditor key={i} index={i} allOf={a}
              onChange={next => onChange({ ...anyOf, allOf: replaceAt(allOf, i, next) })}
              onRemove={() => onChange({ ...anyOf, allOf: removeAt(allOf, i) })} />
          ))}
          <Box><AddButton onClick={() => onChange({ ...anyOf, allOf: [...allOf, newAllOf()] })}>Add alternative (or)</AddButton></Box>
        </Stack>
      </XacmlScopeProvider>
    </Paper>
  );
}

/** A Target; an empty one applies to every request. May be a shared target where the scope allows it. */
export function TargetEditor({ target, onChange }: { target?: XacmlTarget; onChange: (t: XacmlTarget) => void }) {
  const { sharedTargets } = useXacmlData();
  const { readOnly, allowSharedTargets } = useXacmlScope();
  const value = normalizeTarget(target);
  const shared = value.sharedTargetId ? sharedTargets.find(t => t.id === value.sharedTargetId) : undefined;
  const shown = value.sharedTargetId && shared ? normalizeTarget(shared.target) : value;
  const ro = readOnly || !!value.sharedTargetId;

  return (
    <Stack spacing={1.5}>
      {allowSharedTargets && (sharedTargets.length > 0 || value.sharedTargetId) && (
        <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
          <TextField select size="small" label="Target from Shared Library" sx={{ minWidth: 260 }} disabled={readOnly}
            value={value.sharedTargetId ?? ''}
            onChange={e => {
              const id = e.target.value;
              const t = sharedTargets.find(x => x.id === id);
              onChange(id && t ? { ...normalizeTarget(t.target), sharedTargetId: id } : { anyOf: shown.anyOf });
            }}>
            <MenuItem value=""><em>Defined here</em></MenuItem>
            {value.sharedTargetId && !shared && <MenuItem value={value.sharedTargetId}>Missing shared target</MenuItem>}
            {sharedTargets.map(t => <MenuItem key={t.id} value={t.id}>{t.name}</MenuItem>)}
          </TextField>
          {value.sharedTargetId && (
            <Chip size="small" variant="outlined" color={shared ? 'secondary' : 'error'}
              label={shared ? 'Shared target (read only here; change it in the Shared Library)' : 'The shared target no longer exists'} />
          )}
        </Stack>
      )}
      <XacmlScopeProvider readOnly={ro} kinds={ro ? [] : undefined}>
        {shown.anyOf.length === 0 && (
          <Typography variant="body2" color="text.secondary">No conditions: applies to every request.</Typography>
        )}
        {shown.anyOf.map((a, i) => (
          <ConditionGroupEditor key={i} anyOf={a} title={i === 0 ? 'Condition group' : 'And condition group'}
            onChange={next => onChange({ ...value, anyOf: replaceAt(value.anyOf, i, next) })}
            onRemove={() => onChange({ ...value, anyOf: removeAt(value.anyOf, i) })} />
        ))}
        <Box><AddButton onClick={() => onChange({ ...value, anyOf: [...value.anyOf, newAnyOf()] })}>Add condition group (and)</AddButton></Box>
      </XacmlScopeProvider>
    </Stack>
  );
}
