// Run from frontend root. Stop on the first failed suite, preserving its exit status.
import { spawnSync } from "node:child_process";
const suites = ["api","setup","ready","execution","speech","capture","upload","completion","report","safety","jd","jd-setup","cv-ids"];
for (const suite of suites) {
    const result = spawnSync(process.execPath, [`tests/run-interview-${suite}-tests.mjs`], { stdio: "inherit" });
    if (result.error) throw result.error;
    if (result.status !== 0) { process.exitCode = result.status ?? 1; break; }
}
