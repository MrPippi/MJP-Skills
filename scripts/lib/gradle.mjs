/** How to start the Gradle wrapper of verify/ with child_process on this platform. */
import path from 'node:path';
import { REPO_ROOT } from './registry.mjs';

export const VERIFY_DIR = path.join(REPO_ROOT, 'verify');

const quote = (arg) => (/[\s"&|<>^]/.test(arg) ? `"${arg.replace(/"/g, '""')}"` : arg);

/**
 * `[command, args, options]` for spawn or spawnSync. gradlew.bat needs a shell on Windows, so there everything
 * becomes one quoted command line, with the wrapper's full path: cmd may not look in the current folder.
 */
export function gradlew(args) {
  return process.platform === 'win32'
    ? [[path.join(VERIFY_DIR, 'gradlew.bat'), ...args].map(quote).join(' '), [], { cwd: VERIFY_DIR, shell: true }]
    : [path.join(VERIFY_DIR, 'gradlew'), args, { cwd: VERIFY_DIR }];
}
