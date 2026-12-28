/**
 * Runs the real Minecraft client of verify/client (Fabric client game tests) for scripts/runtime-check.mjs --client.
 * It joins the test server with the offline development account Fabric Loom gives every mod project.
 */
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import { gradlew } from './gradle.mjs';
import { SERVER_ADDRESS } from './paper-server.mjs';

/** Scenario names go on a command line. */
const SCENARIO_NAME = /^[a-z0-9-]+$/;

/**
 * Plays `scenario`; resolves with the exit code and whether it had to be stopped.
 * @returns {Promise<{ code: number | null, timedOut: boolean }>}
 */
export function runClient(scenario, logFile, timeoutMs) {
  if (!SCENARIO_NAME.test(scenario)) throw new Error(`Invalid client scenario name: ${scenario}`);
  const [command, args, options] = gradlew(['-p', 'client', 'runClientGameTest', '--console=plain',
    `-PclientScenario=${scenario}`, `-PserverAddress=${SERVER_ADDRESS.host}:${SERVER_ADDRESS.port}`]);
  return new Promise((resolve, reject) => {
    const child = spawn(command, args, { ...options, stdio: ['ignore', 'pipe', 'pipe'] });
    const log = fs.createWriteStream(logFile);
    child.stdout.pipe(log, { end: false });
    child.stderr.pipe(log, { end: false });
    let timedOut = false;
    const timer = setTimeout(() => {
      timedOut = true;
      child.kill('SIGKILL');
    }, timeoutMs);
    child.on('error', (error) => {
      clearTimeout(timer);
      log.end();
      reject(error);
    });
    child.on('close', (code) => {
      clearTimeout(timer);
      log.end(() => resolve({ code, timedOut }));
    });
  });
}
