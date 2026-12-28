#!/usr/bin/env node
/**
 * Skill evaluation, step 2: grades the plugins scripts/eval-generate.mjs collected.
 *
 *   node scripts/eval-score.mjs <run dir> [--accept-eula]
 *   node scripts/eval-score.mjs --self-test --accept-eula [--tasks a,b]
 *
 * 1. Builds every unit and each task's probe with verify/eval/eval.gradle (the pinned dev bundle of each task's Minecraft version).
 * 2. Runs the task's static checks over the generated files.
 * 3. With --accept-eula, runs each unit that compiled on a real Paper (or Folia) server next to the task's
 *    probe, like scripts/runtime-check.mjs. Writing eula=true accepts the Minecraft EULA
 *    (https://aka.ms/MinecraftEULA); without the flag the runtime step is skipped and nothing can pass.
 *
 * Writes <run>/results.json and <run>/summary.md, and prints the summary. Set JAVA or JAVA_HOME to a JDK 25.
 *
 * --self-test grades no agent: it checks the grading itself, in verify/build/eval/self-test/. Every task's
 * reference (eval/tasks/<id>/reference/) must pass, and a plugin that does nothing (eval/stub/) must fail.
 * Run it after changing a task, a probe or the pinned Paper version, before paying for agent runs.
 */
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { parseArgs } from 'node:util';
import { EVAL_DIR, loadTasks, SELF_TEST_CONDITIONS, selfTestProblems, skillUsage, staticResults, summarize, TASKS_DIR } from './lib/eval.mjs';
import { gradlew } from './lib/gradle.mjs';
import { downloadPaper, newServerDir, pinnedBundle, preparePaper, runServer, serverBuildFor } from './lib/paper-server.mjs';
import { evaluateStart, START_TIMEOUT_MS } from './lib/probe-log.mjs';
import { REPO_ROOT } from './lib/registry.mjs';

function javaCommand() {
  if (process.env.JAVA) return process.env.JAVA;
  if (process.env.JAVA_HOME) return path.join(process.env.JAVA_HOME, 'bin', 'java');
  return 'java';
}

/** Every generated unit in the run: { task, condition, repeat, dir, meta }. */
function units(runDir, tasks) {
  const found = [];
  for (const task of tasks) {
    const taskDir = path.join(runDir, task.id);
    if (!fs.existsSync(taskDir)) continue;
    for (const name of fs.readdirSync(taskDir).sort()) {
      const metaFile = path.join(taskDir, name, 'meta.json');
      if (!fs.existsSync(metaFile)) continue;
      const meta = JSON.parse(fs.readFileSync(metaFile, 'utf8'));
      found.push({ task, condition: meta.condition, repeat: meta.repeat, dir: path.join(taskDir, name), name, meta });
    }
  }
  return found;
}

function listFiles(dir) {
  if (!fs.existsSync(dir)) return [];
  return fs.readdirSync(dir, { recursive: true, withFileTypes: true })
    .filter((e) => e.isFile())
    .map((e) => path.join(e.parentPath ?? e.path, e.name));
}

/** From the transcript rather than meta.json, so an old run can be graded again with the current rules. */
function readUsage(unitDir) {
  const transcript = path.join(unitDir, 'transcript.jsonl');
  return fs.existsSync(transcript) ? skillUsage(fs.readFileSync(transcript, 'utf8').split(/\r?\n/)) : null;
}

/** Builds the jars of every task for `mc`; returns the Gradle output (compile errors name the unit's folder). */
function build(runDir, mc) {
  const [command, args, options] = gradlew(['buildEvalPlugins', `-Pmc=${mc}`, `-PevalRun=${runDir}`, '--continue', '--console=plain']);
  const result = spawnSync(command, args, { ...options, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
  const output = `${result.stdout}\n${result.stderr}`;
  fs.writeFileSync(path.join(runDir, `gradle-${mc}.log`), output);
  return output;
}

function compileErrors(gradleOutput, unitDir) {
  const marker = path.normalize(unitDir);
  return gradleOutput.split(/\r?\n/).filter((line) => path.normalize(line).includes(marker) && /error:/.test(line)).map((l) => l.trim());
}

async function prepareServer(mc, project, java) {
  const root = path.join(REPO_ROOT, 'verify', 'build', 'runtime', mc);
  const prefix = project === 'paper' ? '' : `${project}-`;
  const download = await downloadPaper(serverBuildFor(mc, pinnedBundle(mc), project), path.join(root, `${prefix}downloads`));
  const baseDir = path.join(root, `${prefix}base`);
  preparePaper(download.jar, baseDir, java);
  return { jar: download.jar, baseDir };
}

async function runtime(unit, jars, server, java) {
  const dir = path.join(unit.dir, 'server');
  newServerDir(server.baseDir, server.jar, dir, jars);
  const checks = [];
  const errors = [];
  const probeLog = [];
  for (let start = 1; start <= unit.task.starts; start++) {
    const result = evaluateStart(await runServer(dir, java, path.join(unit.dir, `start-${start}.log`), START_TIMEOUT_MS));
    checks.push(...result.checks);
    probeLog.push(...result.probeLog.map((line) => `start ${start}: ${line}`));
    errors.push(...result.errors.map((e) => `start ${start}: ${e}`));
    if (!result.finished) break;
  }
  fs.rmSync(dir, { recursive: true, force: true });   // worlds are large; the logs stay
  return { passed: checks.filter((c) => c.ok).length, expected: unit.task.checks, failed: checks.filter((c) => !c.ok).map((c) => c.what), errors, probeLog };
}

/** Builds and grades every unit under `runDir`; also writes results.json. */
async function grade(runDir, tasks, acceptEula) {
  const all = units(runDir, tasks);
  if (!all.length) throw new Error(`No generated units in ${runDir}`);

  console.log(`building ${all.length} unit(s) ...`);
  const gradleOutput = [...new Set(all.map((u) => u.task.mc))].map((mc) => build(runDir, mc)).join('\n');
  const java = javaCommand();
  const servers = {};
  const results = [];
  for (const unit of all) {
    const jar = path.join(runDir, 'jars', `${unit.task.id}-${unit.name}.jar`);
    const compiled = fs.existsSync(jar);
    let runtimeResult = null;
    if (compiled && acceptEula) {
      const probe = path.join(runDir, 'jars', `probe-${unit.task.id}.jar`);
      if (!fs.existsSync(probe)) throw new Error(`${probe} is missing: see the gradle logs in ${runDir}`);
      const server = `${unit.task.server} ${unit.task.mc}`;
      servers[server] ??= await prepareServer(unit.task.mc, unit.task.server, java);
      console.log(`running ${unit.task.id} ${unit.name} on ${server} ...`);
      runtimeResult = await runtime(unit, [jar, probe], servers[server], java);
    }
    results.push(gradedUnit(unit, compiled, gradleOutput, runtimeResult));
  }
  fs.writeFileSync(path.join(runDir, 'results.json'), JSON.stringify(results, null, 2) + '\n');
  return results;
}

function gradedUnit(unit, compiled, gradleOutput, runtimeResult) {
  const files = listFiles(path.join(unit.dir, 'src'))
    .map((f) => ({ path: path.relative(unit.dir, f).replace(/\\/g, '/'), text: fs.readFileSync(f, 'utf8') }));
  return {
    task: unit.task.id,
    condition: unit.condition,
    repeat: unit.repeat,
    skill: unit.task.skill,
    generationError: unit.meta.error,
    usage: readUsage(unit.dir),
    files: files.map((f) => f.path),
    compiled,
    compileErrors: compiled ? [] : compileErrors(gradleOutput, unit.dir),
    static: staticResults(unit.task, files),
    runtime: runtimeResult,
  };
}

/** Lays out the references and the stub like a run of scripts/eval-generate.mjs. */
function writeSelfTestRun(runDir, tasks) {
  fs.rmSync(runDir, { recursive: true, force: true });
  for (const task of tasks) {
    const sources = { reference: path.join(TASKS_DIR, task.id, 'reference'), stub: path.join(EVAL_DIR, 'stub') };
    for (const condition of SELF_TEST_CONDITIONS) {
      const dir = path.join(runDir, task.id, `${condition}-1`);
      fs.cpSync(path.join(sources[condition], 'src'), path.join(dir, 'src'), { recursive: true });
      fs.writeFileSync(path.join(dir, 'meta.json'), JSON.stringify({ condition, repeat: 1, error: null }) + '\n');
    }
    const descriptor = path.join(runDir, task.id, 'stub-1', 'src', 'main', 'resources', 'plugin.yml');
    fs.writeFileSync(descriptor, fs.readFileSync(descriptor, 'utf8').replace('@MC@', task.mc));
  }
}

async function selfTest(only, acceptEula) {
  if (!acceptEula) throw new Error('The self-test runs servers, which need the Minecraft EULA (https://aka.ms/MinecraftEULA). Pass --accept-eula to accept it.');
  const runDir = path.join(REPO_ROOT, 'verify', 'build', 'eval', 'self-test');
  const tasks = loadTasks(only);
  writeSelfTestRun(runDir, tasks);
  const problems = selfTestProblems(await grade(runDir, tasks, acceptEula));
  const report = problems.length
    ? ['Problems with the evaluation itself:', ...problems.map((p) => `- ${p}`)].join('\n')
    : `Self-test passed: ${tasks.length} reference(s) pass and the stub fails every task.`;
  console.log(report);
  if (process.env.GITHUB_STEP_SUMMARY) fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, `### Evaluation self-test\n\n${report}\n`);
  if (problems.length) process.exit(1);
}

async function scoreRun(runDir, acceptEula) {
  const summary = summarize(await grade(runDir, loadTasks(), acceptEula));
  fs.writeFileSync(path.join(runDir, 'summary.md'), summary + '\n');
  console.log(summary);
  if (!acceptEula) console.log('\nRuntime checks skipped: pass --accept-eula to run them (accepts the Minecraft EULA).');
  if (process.env.GITHUB_STEP_SUMMARY) fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, `### Skill evaluation\n\n${summary}\n`);
}

const OPTIONS = {
  'accept-eula': { type: 'boolean', default: false },
  'self-test': { type: 'boolean', default: false },
  tasks: { type: 'string', default: '' },
};

async function main() {
  const { values, positionals } = parseArgs({ options: OPTIONS, allowPositionals: true });
  if (values['self-test']) {
    await selfTest(values.tasks.split(',').filter(Boolean), values['accept-eula']);
    return;
  }
  if (positionals.length !== 1 || !fs.existsSync(positionals[0])) throw new Error('Usage: node scripts/eval-score.mjs <run dir> [--accept-eula] | --self-test --accept-eula [--tasks a,b]');
  if (values.tasks) throw new Error('--tasks only works with --self-test');
  await scoreRun(path.resolve(positionals[0]), values['accept-eula']);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
