/**
 * How the runtime checks judge a server run (scripts/lib/probe-log.mjs): reading a probe's log, and the
 * verdict of a scenario, including negative controls (`"expect": "fail"` in verify/runtime/scenarios.json).
 */
import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { evaluateStart, scenarioProblems } from '../../scripts/lib/probe-log.mjs';

const log = (...lines: string[]) => ({ lines, code: 0, timedOut: false });

describe('evaluateStart', () => {
  it('collects passed and failed checks until DONE', () => {
    const result = evaluateStart(log('[12:00:00 INFO]: [P] [PROBE] CHECK OK   a', '[12:00:00 INFO]: [P] [PROBE] CHECK FAIL b', '[12:00:01 INFO]: [P] [PROBE] DONE'));
    assert.deepEqual(result.checks, [{ ok: true, what: 'a' }, { ok: false, what: 'b' }]);
    assert.deepEqual(result.errors, []);
    assert.equal(result.finished, true);
  });

  it('reports a server that stopped before DONE', () => {
    const result = evaluateStart(log('[12:00:00 INFO]: [P] [PROBE] CHECK OK   a'));
    assert.equal(result.finished, false);
    assert.match(result.errors.join('\n'), /before the probe logged DONE/);
  });
});

describe('scenarioProblems', () => {
  const scenario = { id: 'demo', checks: 2 };
  const control = { id: 'demo-control', checks: 1, expect: 'fail', failures: ['^items stay$'] };

  it('accepts a scenario whose checks all passed', () => {
    assert.deepEqual(scenarioProblems(scenario, { passed: 2, failed: [], errors: [] }), []);
  });

  it('reports failed checks, errors and a wrong number of passed checks', () => {
    assert.deepEqual(scenarioProblems(scenario, { passed: 1, failed: ['b'], errors: ['start 1: boom'] }),
      ['failed check: b', 'start 1: boom', '1 checks passed, expected 2']);
  });

  it('accepts a control that fails exactly as declared', () => {
    assert.deepEqual(scenarioProblems(control, { passed: 1, failed: ['items stay'], errors: [] }), []);
  });

  it('rejects a control in which nothing failed: the check did not notice the mistake', () => {
    assert.match(scenarioProblems(control, { passed: 1, failed: [], errors: [] }).join('\n'), /not detected: \^items stay\$/);
  });

  it('rejects a control that also fails in a way it does not declare', () => {
    const problems = scenarioProblems(control, { passed: 1, failed: ['items stay', 'other'], errors: [] });
    assert.deepEqual(problems, ['failed check: other']);
  });

  it('still counts the passed checks of a control', () => {
    assert.deepEqual(scenarioProblems(control, { passed: 0, failed: ['items stay'], errors: [] }), ['0 checks passed, expected 1']);
  });

  it('matches declared failures against server errors too', () => {
    const broken = { id: 'x', checks: 0, expect: 'fail', failures: ['Error occurred while enabling'] };
    assert.deepEqual(scenarioProblems(broken, { passed: 0, failed: [], errors: ['start 1: Error occurred while enabling P'] }), []);
  });
});
