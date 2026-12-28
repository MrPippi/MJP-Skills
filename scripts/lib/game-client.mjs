/**
 * Runs the real Minecraft client of verify/client (Fabric client game tests) for scripts/runtime-check.mjs --client.
 * It joins the test server with the offline development account Fabric Loom gives every mod project.
 */
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { gradlew, VERIFY_DIR } from './gradle.mjs';
import { SERVER_ADDRESS } from './paper-server.mjs';

/** Scenario names go on a command line. */
const SCENARIO_NAME = /^[a-z0-9-]+$/;
/** The game's folder, which Fabric Loom empties before every run. */
const SCREENSHOTS = path.join(VERIFY_DIR, 'client', 'build', 'run', 'clientGameTest', 'screenshots');

/**
 * Plays `scenario` and leaves client.log and the screenshots in `dir`; resolves with the exit code and whether it
 * had to be stopped.
 * @returns {Promise<{ code: number | null, timedOut: boolean }>}
 */
export function runClient(scenario, dir, timeoutMs) {
  if (!SCENARIO_NAME.test(scenario)) throw new Error(`Invalid client scenario name: ${scenario}`);
  const [command, args, options] = gradlew(['-p', 'client', 'runClientGameTest', '--console=plain',
    `-PclientScenario=${scenario}`, `-PserverAddress=${SERVER_ADDRESS.host}:${SERVER_ADDRESS.port}`]);
  return new Promise((resolve, reject) => {
    const child = spawn(command, args, { ...options, stdio: ['ignore', 'pipe', 'pipe'] });
    const log = fs.createWriteStream(path.join(dir, 'client.log'));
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
      if (fs.existsSync(SCREENSHOTS)) fs.cpSync(SCREENSHOTS, path.join(dir, 'screenshots'), { recursive: true });
      log.end(() => resolve({ code, timedOut }));
    });
  });
}
