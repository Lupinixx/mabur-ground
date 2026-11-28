// Helpers and report formatting for MaburXR TX-power & capacity calibration UI.

export const CAL_SWEEP_TOKENS = ['power20', 'cap20', 'power40', 'cap40'];

export function defaultCalState() {
  return {
    connected: false,
    mode: 'spotter',
    linked: false,
    capable: null,
    effectiveWidth: 20,
    marginDb: 1.0,
    defaultSweeps: ['power20', 'cap20'],
    state: 'idle',
    active: false,
    radioSilent: false,
    sweeps: [],
    sweepIdx: 0,
    sweepCount: 0,
    kind: null,
    bw: null,
    cellIdx: 0,
    cellCount: 0,
    channel: 0,
    pickNote: '',
    stampMismatch: 0,
    failReason: '',
    lastError: null,
    logPath: null,
    logs: [],
    results: [],
  };
}

export function canStartCal(cal) {
  if (!cal?.connected) {
    return { ok: false, reason: 'Connect in Ground station mode to run calibration.' };
  }
  if (cal.mode !== 'gs') {
    return { ok: false, reason: 'Switch to Ground station mode (Spotter cannot calibrate).' };
  }
  if (!cal.linked) {
    return { ok: false, reason: 'Waiting for drone session link.' };
  }
  if (cal.capable === null || cal.capable === undefined) {
    return { ok: false, reason: 'Waiting for drone telemetry capabilities…' };
  }
  if (!cal.capable) {
    return { ok: false, reason: 'Connected drone does not advertise CAP_CALIBRATE.' };
  }
  if (cal.active) {
    return { ok: false, reason: null };
  }
  return { ok: true, reason: null };
}

export function formatEff(eff) {
  if (eff === null || eff === undefined || !Number.isFinite(Number(eff))) return '-';
  const n = Number(eff);
  if (n <= 0) return '-';
  if (n >= 0.995) return '1.00';
  const pct = Math.max(5, Math.min(99, Math.round(n * 100)));
  return `.${String(pct).padStart(2, '0')}`;
}

export function formatCalReport(cal) {
  if (!cal) return 'No calibration state.\n';
  const widths = (cal.results || []).filter(
    (w) => w && (w.haveWalls || w.haveEff || w.effUnknown || w.applyReason),
  );
  const lines = [];
  const margin = Number.isFinite(Number(cal.marginDb)) ? Number(cal.marginDb).toFixed(2) : '1.00';
  lines.push(
    `maburcal state=${cal.state || 'idle'} margin=${margin}dB ch=${cal.channel || '-'} pick=${cal.pickNote || '-'}`,
  );
  if (cal.logPath) lines.push(`log: ${cal.logPath}`);
  if (cal.failReason) lines.push(`fail: ${cal.failReason}`);

  if (widths.length) {
    for (const w of widths) {
      lines.push('');
      lines.push(
        `=== ${w.bw} MHz (${w.applied ? 'applied' : 'not applied'}${w.applyReason ? `: ${w.applyReason}` : ''}) ===`,
      );
      lines.push('rate   wall  floor  park  verify   eff  flags');
      for (const r of w.rates || []) {
        const wall = r.wall === null || r.wall === undefined ? '-' : String(r.wall);
        const floor = r.floor === null || r.floor === undefined ? '-' : String(r.floor);
        const park = r.park === null || r.park === undefined ? '-' : String(r.park);
        const verify =
          r.verifyPct === null || r.verifyPct === undefined ? '-' : `${r.verifyPct}%`;
        const eff = formatEff(r.eff);
        const flags = Array.isArray(r.flags) && r.flags.length ? r.flags.join(',') : '-';
        lines.push(
          `mcs${r.rate}  ${wall.padStart(5)}  ${floor.padStart(5)}  ${park.padStart(4)}  ${verify.padStart(6)}  ${eff.padStart(4)}  ${flags}`,
        );
      }
      if (w.effUnknown) {
        lines.push(`${w.bw} MHz capacity: SweepDone timed out (eff not written)`);
      } else if (w.haveEff && !w.haveWalls) {
        lines.push(`${w.bw} MHz eff measured at the existing walls`);
      }
    }
  } else {
    lines.push('');
    lines.push('No calibration measurements recorded in this session yet.');
  }

  if (Array.isArray(cal.logs) && cal.logs.length) {
    lines.push('');
    lines.push('--- log ---');
    lines.push(...cal.logs);
  }
  return `${lines.join('\n')}\n`;
}
