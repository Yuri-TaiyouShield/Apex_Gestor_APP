import { randomUUID } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

export const ALLOWED_STATES = new Set([
  'PENDING',
  'RUNNING',
  'FAILED',
  'REPAIRING',
  'RETESTING',
  'BLOCKED_NEEDS_ADMIN_ACTION',
  'APPROVED',
  'COMPLETED'
]);

const TRANSITIONS = new Map([
  ['PENDING', new Set(['RUNNING'])],
  ['RUNNING', new Set(['RETESTING', 'FAILED', 'BLOCKED_NEEDS_ADMIN_ACTION', 'APPROVED'])],
  ['FAILED', new Set(['REPAIRING', 'BLOCKED_NEEDS_ADMIN_ACTION'])],
  ['REPAIRING', new Set(['RETESTING', 'FAILED'])],
  ['RETESTING', new Set(['APPROVED', 'FAILED', 'BLOCKED_NEEDS_ADMIN_ACTION'])],
  ['BLOCKED_NEEDS_ADMIN_ACTION', new Set(['RUNNING'])],
  ['APPROVED', new Set(['COMPLETED', 'RUNNING'])],
  ['COMPLETED', new Set([])]
]);

export function canTransition(fromState, toState) {
  if (!ALLOWED_STATES.has(fromState) || !ALLOWED_STATES.has(toState)) {
    return false;
  }
  return fromState === toState || Boolean(TRANSITIONS.get(fromState)?.has(toState));
}

export function writeJsonAtomic(filePath, data, fsApi = fs) {
  const dir = path.dirname(filePath);
  fsApi.mkdirSync(dir, { recursive: true });
  const tmpPath = `${filePath}.${process.pid}.${Date.now()}.${randomUUID().slice(0, 8)}.tmp`;
  try {
    fsApi.writeFileSync(tmpPath, JSON.stringify(data, null, 2) + '\n', 'utf8');
    fsApi.renameSync(tmpPath, filePath);
  } catch (err) {
    try {
      if (fsApi.existsSync(tmpPath)) fsApi.unlinkSync(tmpPath);
    } catch {
      // Ignore cleanup failure.
    }
    throw err;
  }
}

export function loadExecutionState(filePath, fsApi = fs) {
  const raw = fsApi.readFileSync(filePath, 'utf8');
  return JSON.parse(raw);
}

export function transitionPhaseState(stateObj, phaseNumber, nextStatus, details = {}) {
  const key = String(phaseNumber);
  const phase = stateObj.phases?.[key];
  if (!phase) {
    throw new Error(`Fase inexistente no estado persistido: ${phaseNumber}`);
  }
  if (!canTransition(phase.status, nextStatus)) {
    throw new Error(`Transicao invalida na Fase ${key}: ${phase.status} -> ${nextStatus}`);
  }

  stateObj.completedPhases = Array.isArray(stateObj.completedPhases) ? stateObj.completedPhases : [];
  const { status: _ignoredStatus, startedAt: _ignoredStart, completedAt: _ignoredEnd, ...safeDetails } = details || {};
  Object.assign(phase, safeDetails);

  phase.status = nextStatus;
  if (nextStatus === 'RUNNING' && !phase.startedAt) {
    phase.startedAt = new Date().toISOString();
  }
  if (nextStatus === 'APPROVED') {
    if (!phase.completedAt) {
      phase.completedAt = new Date().toISOString();
    }
    if (!stateObj.completedPhases.includes(Number(phaseNumber))) {
      stateObj.completedPhases.push(Number(phaseNumber));
      stateObj.completedPhases.sort((a, b) => a - b);
    }
  }
  return stateObj;
}
