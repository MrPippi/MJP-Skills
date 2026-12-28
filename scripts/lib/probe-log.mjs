/**
 * Reads a probe's console output (see verify/runtime/probe/com/example/probe/Probe.java for the protocol).
 * Shared by scripts/runtime-check.mjs and scripts/eval-score.mjs.
 */
export const START_TIMEOUT_MS = 5 * 60 * 1000;
const CHECK_LINE = /\[PROBE\] CHECK (OK|FAIL)\s+(.*)$/;
const DONE_LINE = /\[PROBE\] DONE\b/;
/** Everything a probe logs, without the server's line prefix. */
const PROBE_LINE = /\[PROBE\] .*$/;
/** Probe exceptions and plugins that fail to load, bootstrap or enable. */
const ERROR_LINE = /\[PROBE\] FAILED|Error occurred while (?:enabling|loading)|Could not load plugin|Failed to (?:load|run) (?:plugin|bootstrap)/i;

/** Reads one server start's console output ({ lines, code, timedOut } from runServer). */
export function evaluateStart(run) {
  const checks = [];
  const errors = [];
  const probeLog = [];
  let done = false;
  for (const line of run.lines) {
    const probe = line.match(PROBE_LINE);
    if (probe) probeLog.push(probe[0]);
    const check = line.match(CHECK_LINE);
    if (check) checks.push({ ok: check[1] === 'OK', what: check[2].trim() });
    if (DONE_LINE.test(line)) done = true;
    if (ERROR_LINE.test(line)) errors.push(line.trim());
  }
  if (run.timedOut) errors.push(`server did not stop within ${START_TIMEOUT_MS / 1000} s`);
  else if (!done) errors.push(`server exited (code ${run.code}) before the probe logged DONE`);
  return { checks, errors, probeLog, finished: done && !run.timedOut };
}

/**
 * Why a scenario did not go as declared; empty when it did.
 *
 * A normal scenario needs every check to pass, no error, and exactly `checks` passed checks. A negative control
 * (`"expect": "fail"`) runs a template with a deliberate mistake: every pattern in `failures` must match a failed
 * check or an error, nothing else may fail, and `checks` still counts the checks that pass.
 *
 * @param {{ checks: number, expect?: string, failures?: string[] }} scenario
 * @param {{ passed: number, failed: string[], errors: string[] }} run
 * @returns {string[]}
 */
export function scenarioProblems(scenario, { passed, failed, errors }) {
  const declared = (scenario.expect === 'fail' ? scenario.failures : []).map((source) => new RegExp(source));
  const isDeclared = (text) => declared.some((pattern) => pattern.test(text));
  const undetected = declared.filter((pattern) => ![...failed, ...errors].some((text) => pattern.test(text)));
  return [
    ...undetected.map((pattern) => `the deliberate mistake was not detected: ${pattern.source}`),
    ...failed.filter((what) => !isDeclared(what)).map((what) => `failed check: ${what}`),
    ...errors.filter((error) => !isDeclared(error)),
    ...(passed === scenario.checks ? [] : [`${passed} checks passed, expected ${scenario.checks}`]),
  ];
}
