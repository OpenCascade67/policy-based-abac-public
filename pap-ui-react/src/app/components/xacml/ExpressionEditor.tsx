// XACML expressions (conditions, variables, obligation and advice values): Apply, AttributeValue, AttributeDesignator,
// Function and VariableReference, nested to any depth.

import React from 'react';
import {
  Autocomplete, Box, Button, MenuItem, Paper, Stack, TextField, Typography,
} from '@mui/material';
import type { XacmlEffectExpression, XacmlExpression, XacmlExpressionKind } from '../../api/types';
import { DesignatorEditor, SharedNote, ValueEditor } from './Fields';
import { AddButton, RemoveButton } from './TargetEditor';
import { useXacmlData, useXacmlScope } from './XacmlContext';
import { functionLabel, newExpression, removeAt, replaceAt, shortType } from './model';

const KINDS: { kind: XacmlExpressionKind; label: string }[] = [
  { kind: 'Apply', label: 'Function call (Apply)' },
  { kind: 'Value', label: 'Value' },
  { kind: 'Designator', label: 'Attribute' },
  { kind: 'Function', label: 'Function (argument of a higher-order function)' },
  { kind: 'VariableReference', label: 'Variable' },
];

function FunctionField({ value, onChange, label }: { value?: string; onChange: (id: string) => void; label: string }) {
  const { catalog } = useXacmlData();
  const { readOnly } = useXacmlScope();
  const functions = catalog?.functions ?? [];
  return (
    <Autocomplete
      size="small" disabled={readOnly} sx={{ flex: 1, minWidth: 260 }}
      options={functions.map(f => f.id)}
      groupBy={id => functions.find(f => f.id === id)?.group ?? ''}
      getOptionLabel={id => functionLabel(catalog, id)}
      value={value ?? null}
      onChange={(_, v) => v && onChange(v)}
      renderInput={params => <TextField {...params} label={label} required />}
    />
  );
}

export function ExpressionEditor({ expression, onChange, onRemove, label = 'Expression', depth = 0 }: {
  expression: XacmlExpression;
  onChange: (e: XacmlExpression) => void;
  onRemove?: () => void;
  label?: string;
  depth?: number;
}) {
  const { catalog } = useXacmlData();
  const { readOnly, variableIds } = useXacmlScope();
  const args = expression.arguments ?? [];
  const fn = catalog?.functions.find(f => f.id === expression.functionId);

  const setKind = (kind: XacmlExpressionKind) => {
    if (kind === expression.kind) return;
    onChange({ ...newExpression(kind), description: expression.description });
  };

  return (
    <Paper variant="outlined" sx={{ p: 1.5, borderLeft: 3, borderLeftColor: depth % 2 ? 'secondary.light' : 'primary.light' }}>
      <Stack spacing={1.5}>
        <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
          <Typography variant="subtitle2" sx={{ minWidth: 80 }}>{label}</Typography>
          <TextField select size="small" label="Kind" value={expression.kind} disabled={readOnly} sx={{ minWidth: 220 }}
            onChange={e => setKind(e.target.value as XacmlExpressionKind)}>
            {KINDS.map(k => <MenuItem key={k.kind} value={k.kind}>{k.label}</MenuItem>)}
          </TextField>
          {expression.sharedComponentId && (
            <>
              <SharedNote id={expression.sharedComponentId} />
              {!readOnly && <Button size="small" onClick={() => onChange({ ...expression, sharedComponentId: undefined })}>Define here</Button>}
            </>
          )}
          <Box sx={{ flex: 1 }} />
          {onRemove && <RemoveButton onClick={onRemove} />}
        </Stack>

        {expression.kind === 'Apply' && (
          <>
            <FunctionField label="Function" value={expression.functionId}
              onChange={functionId => onChange({ ...expression, functionId })} />
            {fn && (
              <Typography variant="caption" color="text.secondary">
                {fn.signature} → {fn.returnsBag ? 'bag of ' : ''}{shortType(catalog, fn.returnType)}
              </Typography>
            )}
            <Stack spacing={1} sx={{ pl: 2 }}>
              {args.map((a, i) => (
                <ExpressionEditor key={i} expression={a} depth={depth + 1} label={`Argument ${i + 1}`}
                  onChange={next => onChange({ ...expression, arguments: replaceAt(args, i, next) })}
                  onRemove={() => onChange({ ...expression, arguments: removeAt(args, i) })} />
              ))}
              <Box>
                <AddButton onClick={() => onChange({ ...expression, arguments: [...args, newExpression('Value')] })}>Add argument</AddButton>
              </Box>
            </Stack>
          </>
        )}

        {expression.kind === 'Value' && (
          <ValueEditor value={expression.value ?? { dataType: '', value: '' }}
            onChange={value => onChange({ ...expression, value })} />
        )}

        {expression.kind === 'Designator' && (
          <DesignatorEditor designator={expression.designator ?? newExpression('Designator').designator!}
            onChange={designator => onChange({ ...expression, designator })} />
        )}

        {expression.kind === 'Function' && (
          <FunctionField label="Function passed as argument" value={expression.functionId}
            onChange={functionId => onChange({ ...expression, functionId })} />
        )}

        {expression.kind === 'VariableReference' && (
          <Autocomplete
            freeSolo size="small" disabled={readOnly} options={variableIds}
            value={expression.variableId ?? ''}
            onChange={(_, v) => onChange({ ...expression, variableId: v ?? '' })}
            onInputChange={(_, v, reason) => { if (reason === 'input') onChange({ ...expression, variableId: v }); }}
            renderInput={params => <TextField {...params} label="Variable id" required
              helperText={variableIds.length === 0 ? 'The policy defines no variables.' : undefined} />}
          />
        )}
      </Stack>
    </Paper>
  );
}

/** Obligation or advice expressions: an id, the effect they go with, and attribute assignments. */
export function NotesEditor({ notes, onChange, noun }: {
  notes: XacmlEffectExpression[];
  onChange: (n: XacmlEffectExpression[]) => void;
  noun: 'Obligation' | 'Advice';
}) {
  const { readOnly } = useXacmlScope();
  return (
    <Stack spacing={1.5}>
      {notes.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {noun === 'Obligation' ? 'No obligations. The PEP must carry out an obligation along with the decision.'
            : 'No advice. Advice is information the PEP may act on.'}
        </Typography>
      )}
      {notes.map((note, i) => {
        const set = (patch: Partial<XacmlEffectExpression>) => onChange(replaceAt(notes, i, { ...note, ...patch }));
        return (
          <Paper key={i} variant="outlined" sx={{ p: 1.5 }}>
            <Stack spacing={1.5}>
              <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap>
                <TextField size="small" label={`${noun} id`} required disabled={readOnly} sx={{ flex: 1, minWidth: 240 }}
                  value={note.id} onChange={e => set({ id: e.target.value })} />
                <TextField select size="small" label="On" value={note.effect} disabled={readOnly} sx={{ width: 120 }}
                  onChange={e => set({ effect: e.target.value as 'Permit' | 'Deny' })}>
                  <MenuItem value="Permit">Permit</MenuItem>
                  <MenuItem value="Deny">Deny</MenuItem>
                </TextField>
                <RemoveButton onClick={() => onChange(removeAt(notes, i))} />
              </Stack>
              {note.assignments.map((a, j) => (
                <Box key={j} sx={{ pl: 2 }}>
                  <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap sx={{ mb: 1 }}>
                    <TextField size="small" label="Attribute id" required disabled={readOnly} sx={{ flex: 1, minWidth: 200 }}
                      value={a.attributeId}
                      onChange={e => set({ assignments: replaceAt(note.assignments, j, { ...a, attributeId: e.target.value }) })} />
                    <TextField size="small" label="Category" disabled={readOnly} sx={{ minWidth: 200 }}
                      value={a.category ?? ''}
                      onChange={e => set({ assignments: replaceAt(note.assignments, j, { ...a, category: e.target.value || undefined }) })} />
                    <RemoveButton label="Remove assignment" onClick={() => set({ assignments: removeAt(note.assignments, j) })} />
                  </Stack>
                  <ExpressionEditor label="Value" expression={a.expression}
                    onChange={expression => set({ assignments: replaceAt(note.assignments, j, { ...a, expression }) })} />
                </Box>
              ))}
              <Box>
                <AddButton onClick={() => set({ assignments: [...note.assignments, { attributeId: '', expression: newExpression('Value') }] })}>
                  Add attribute assignment
                </AddButton>
              </Box>
            </Stack>
          </Paper>
        );
      })}
      <Box>
        <AddButton onClick={() => onChange([...notes, { id: '', effect: 'Permit', assignments: [] }])}>Add {noun.toLowerCase()}</AddButton>
      </Box>
    </Stack>
  );
}
