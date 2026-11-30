// Run from the frontend root after npm ci. Uses the installed TypeScript compiler and Node test runner.
import { mkdtempSync, rmSync, existsSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { spawnSync } from "node:child_process";
const output = mkdtempSync(join(tmpdir(), "welhire-interview-report-"));
try {
    const compiler = resolve("node_modules/typescript/bin/tsc");
    const flags = ["--strict", "--noUnusedLocals", "--noUnusedParameters", "--target", "ES2022", "--module", "commonjs", "--lib", "ES2022,DOM,DOM.Iterable", "--skipLibCheck", "--outDir", output, "src/features/report/interviewReportModel.ts"];
    const result = existsSync(compiler)
        ? spawnSync(process.execPath, [compiler, ...flags], { stdio: "inherit" })
        : spawnSync(process.platform === "win32" ? "tsc.cmd" : "tsc", flags, { stdio: "inherit", shell: process.platform === "win32" });
    if (result.error) throw result.error;
    if (result.status !== 0) process.exitCode = result.status ?? 1;
    else {
        const tests = spawnSync(process.execPath, ["--test", "tests/interview-report.test.mjs"], {
            stdio: "inherit", env: { ...process.env, INTERVIEW_REPORT_COMPILED: join(output, "features/report/interviewReportModel.js") }
        });
        if (tests.error) throw tests.error;
        process.exitCode = tests.status ?? 1;
    }
} finally { rmSync(output, { recursive: true, force: true }); }
