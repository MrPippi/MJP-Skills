#!/usr/bin/env node
/**
 * Runs the skill templates on a real Paper server and checks what they do (verify/runtime/).
 *
 *   node scripts/extract-skill-java.mjs 26.3
 *   (cd verify && ./gradlew buildRuntimePlugins -Pmc=26.3)
 *   node scripts/runtime-check.mjs 26.3 --accept-eula [--client | --client-only] [scenario ...]
 *
 * --accept-eula is required: the script writes eula=true for each test server, which accepts the
 * Minecraft EULA (https://aka.ms/MinecraftEULA). The Paper build matches the dev bundle pinned in
 * verify/build.gradle; scenarios with "server": "folia" run on the latest Folia build instead. Each scenario in verify/runtime/scenarios.json gets a fresh server, started
 * `starts` times; it passes when every start reaches DONE, no CHECK fails, no probe or plugin
 * error is logged, and the passed checks total `checks`. Logs: verify/build/runtime/<mc>/<scenario>/.
 * A scenario with `"expect": "fail"` is a negative control: it runs a deliberate mistake and passes only when
 * exactly the failures it declares are reported. It proves that the checks notice the mistake.
 * Scenarios with `requiresEnv` (for example a database) are skipped when one of those variables is not set;
 * on GitHub Actions that is an error, so CI cannot skip them unnoticed.
 * Scenarios with `client` need a real Minecraft client (verify/client, a Fabric mod project): they are skipped
 * without --client, and are the only ones to run with --client-only. The client opens a game window; in CI on Linux
 * Fabric Loom starts it under xvfb-run by itself.
 * Set JAVA (or JAVA_HOME) to pick the JDK: 25 for 26.3, 21 for 1.21.11.
 */
import fs from 'node:fs';
import path from 'node:path';
import { runClient } from './lib/game-client.mjs';
import { REPO_ROOT } from './lib/registry.mjs';
import { evaluateStart, scenarioProblems, START_TIMEOUT_MS } from './lib/probe-log.mjs';
import { downloadPaper, newServerDir, pinnedBundle, preparePaper, runServer, serverBuildFor, SERVER_PROJECTS } from './lib/paper-server.mjs';

const CLIENT_MODES = ['--client-only', '--client'];
const OPTIONS = ['--accept-eula', ...CLIENT_MODES];

function parseArgs(argv) {
  const positional = argv.filter((a) => !a.startsWith('--'));
  const [mc, ...only] = positional;
  if (!mc) throw new Error('Usage: node scripts/runtime-check.mjs <mc> --accept-eula [--client | --client-only] [scenario ...]');
  const unknown = argv.filter((a) => a.startsWith('--') && !OPTIONS.includes(a));
  if (unknown.length) throw new Error(`Unknown option(s): ${unknown.join(', ')} (expected ${OPTIONS.join(', ')})`);
  const client = CLIENT_MODES.find((mode) => argv.includes(mode)) ?? null;
  return { mc, only, acceptEula: argv.includes('--accept-eula'), client };
}

function javaCommand() {
  if (process.env.JAVA) return process.env.JAVA;
  if (process.env.JAVA_HOME) return path.join(process.env.JAVA_HOME, 'bin', 'java');
  return 'java';
}

function loadScenarios(mc, only, client) {
  const config = JSON.parse(fs.readFileSync(path.join(REPO_ROOT, 'verify', 'runtime', 'scenarios.json'), 'utf8'));
  const scenarios = config.scenarios.filter((s) => s.mc.includes(mc) && (only.length === 0 || only.includes(s.id)));
  const unknown = only.filter((id) => !config.scenarios.some((s) => s.id === id));
  if (unknown.length) throw new Error(`Unknown scenario(s): ${unknown.join(', ')}`);
  if (!scenarios.length) throw new Error(`No runtime scenario targets Minecraft ${mc}`);
  const badServer = scenarios.find((s) => !SERVER_PROJECTS.includes(serverOf(s)));
  if (badServer) throw new Error(`${badServer.id}: unknown server "${badServer.server}" (expected ${SERVER_PROJECTS.join(' or ')})`);
  if (client === '--client-only') return withEnvironment(scenarios.filter((s) => s.client));
  return withEnvironment(client ? scenarios : withoutClient(scenarios));
}

function withoutClient(scenarios) {
  for (const s of scenarios.filter((s) => s.client)) console.log(`SKIP  ${s.id}: needs a Minecraft client (--client)`);
  return scenarios.filter((s) => !s.client);
}

/** Leaves out scenarios whose environment variables are missing (see the header). */
function withEnvironment(scenarios) {
  const missingEnv = (s) => (s.requiresEnv ?? []).filter((name) => !process.env[name]);
  const skipped = scenarios.filter((s) => missingEnv(s).length);
  for (const s of skipped) {
    const message = `${s.id}: not set: ${missingEnv(s).join(', ')}`;
    if (process.env.GITHUB_ACTIONS) throw new Error(message);
    console.log(`SKIP  ${message}`);
  }
  const runnable = scenarios.filter((s) => !skipped.includes(s));
  if (!runnable.length) throw new Error('Nothing to run: every selected scenario was skipped');
  return runnable;
}

function serverOf(scenario) {
  return scenario.server ?? 'paper';
}

const SERVER_NAMES = { paper: 'Paper', folia: 'Folia' };

/** Downloads and prepares one server type; Paper keeps the original folder names (CI caches them). */
async function prepareServer(mc, project, java) {
  const root = path.join(REPO_ROOT, 'verify', 'build', 'runtime', mc);
  const prefix = project === 'paper' ? '' : `${project}-`;
  const download = await downloadPaper(serverBuildFor(mc, pinnedBundle(mc), project), path.join(root, `${prefix}downloads`));
  const server = { ...download, project, name: `${SERVER_NAMES[project]} ${mc} build ${download.build}`, baseDir: path.join(root, `${prefix}base`) };
  console.log(`${server.name} (${path.basename(server.jar)})`);
  preparePaper(server.jar, server.baseDir, java);
  return server;
}

function pluginJars(mc, scenario) {
  return scenario.plugins.map((name) => {
    const jar = path.join(REPO_ROOT, 'verify', 'build', 'runtime-plugins', mc, `${name}.jar`);
    if (!fs.existsSync(jar)) throw new Error(`${jar} is missing. Run: (cd verify && ./gradlew buildRuntimePlugins -Pmc=${mc})`);
    return jar;
  });
}

/** One server start; a scenario with `client` also plays it once the server accepts players. */
async function startServer(scenario, dir, java, log) {
  let playing = null;
  const play = (stopServer) => {
    playing = runClient(scenario.client, dir, START_TIMEOUT_MS);
    // A client that failed never says it is done: do not wait for the probe's timeout. Reported below.
    playing.then((client) => client.code !== 0 && stopServer(), stopServer);
  };
  const run = await runServer(dir, java, log, START_TIMEOUT_MS, scenario.client ? play : undefined);
  if (!playing) return { run, clientErrors: scenario.client ? ['the client was not started: the server never became ready'] : [] };
  const client = await playing;
  if (client.timedOut) return { run, clientErrors: [`the client did not finish within ${START_TIMEOUT_MS / 1000} s`] };
  return { run, clientErrors: client.code === 0 ? [] : [`the client failed (exit code ${client.code}): see client.log`] };
}

async function runScenario(mc, scenario, server, java) {
  const dir = path.join(REPO_ROOT, 'verify', 'build', 'runtime', mc, scenario.id);
  newServerDir(server.baseDir, server.jar, dir, pluginJars(mc, scenario));
  const checks = [];
  const errors = [];
  const probeLog = [];
  for (let start = 1; start <= scenario.starts; start++) {
    const log = path.join(dir, `start-${start}.log`);
    const { run, clientErrors } = await startServer(scenario, dir, java, log);
    const result = evaluateStart(run);
    errors.push(...clientErrors.map((e) => `start ${start}: ${e}`));
    checks.push(...result.checks);
    probeLog.push(...result.probeLog.map((line) => `start ${start}: ${line}`));
    errors.push(...result.errors.map((e) => `start ${start}: ${e}`));
    if (!result.finished) break;   // later starts build on this one
  }
  const passed = checks.filter((c) => c.ok).length;
  const failed = checks.filter((c) => !c.ok).map((c) => c.what);
  const problems = scenarioProblems(scenario, { passed, failed, errors });
  return { scenario, passed, problems, probeLog, ok: problems.length === 0, dir };
}

function checksText(result) {
  const { scenario } = result;
  const control = scenario.expect === 'fail' ? `, ${scenario.failures.length} deliberate failure(s)` : '';
  return `${result.passed}/${scenario.checks} checks${control}`;
}

function report(mc, results) {
  const servers = [...new Set(results.map((r) => r.server))];
  const lines = [servers.join(', ')];
  for (const r of results) {
    const on = servers.length > 1 ? ` [${r.server}]` : '';
    lines.push(`${r.ok ? 'PASS' : 'FAIL'}  ${r.scenario.id}${on} (${r.scenario.skills.join(', ')}): ${checksText(r)}`);
    for (const problem of r.problems) lines.push(`      ${problem}`);
    if (!r.ok) lines.push(...r.probeLog.map((line) => `      | ${line}`), `      logs: ${path.relative(REPO_ROOT, r.dir)}`);
  }
  console.log(lines.join('\n'));

  if (process.env.GITHUB_STEP_SUMMARY) {
    const md = [`### Runtime checks: ${servers.join(', ')}`, '', '| Scenario | Server | Skills | Checks | Result |', '|---|---|---|---|---|'];
    for (const r of results) {
      md.push(`| \`${r.scenario.id}\` | ${r.server} | ${r.scenario.skills.map((s) => `\`${s}\``).join(', ')} | ${checksText(r)} | ${r.ok ? '✅' : '❌'} |`);
    }
    const problems = results.flatMap((r) => r.problems.map((p) => `- \`${r.scenario.id}\`: ${p}`));
    if (problems.length) md.push('', ...problems);
    fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, md.join('\n') + '\n');
  }
}

async function main() {
  const { mc, only, acceptEula, client } = parseArgs(process.argv.slice(2));
  if (!acceptEula) {
    throw new Error('The test servers need the Minecraft EULA (https://aka.ms/MinecraftEULA). Pass --accept-eula to accept it and run.');
  }
  const scenarios = loadScenarios(mc, only, client);
  const java = javaCommand();
  const servers = {};
  for (const project of new Set(scenarios.map(serverOf))) {
    servers[project] = await prepareServer(mc, project, java);
  }

  const results = [];
  for (const scenario of scenarios) {
    const server = servers[serverOf(scenario)];
    console.log(`running ${scenario.id} on ${server.name} ...`);
    results.push({ ...(await runScenario(mc, scenario, server, java)), server: server.name });
  }
  report(mc, results);
  if (results.some((r) => !r.ok)) process.exit(1);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
