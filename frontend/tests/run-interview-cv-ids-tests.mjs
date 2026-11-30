// Compile the actual CV client as ESM, then supply Vite's import.meta.env in a test-only VM.
import { mkdtempSync, rmSync, existsSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { spawnSync } from "node:child_process";
const output = mkdtempSync(join(tmpdir(), "welhire-cv-ids-"));
try {
    const env = join(output, "vite-env.d.ts");
    writeFileSync(env, "interface ImportMeta { readonly env: Record<string, string | undefined>; }\n");
    const compiler = resolve("node_modules/typescript/bin/tsc");
    const flags = ["--strict", "--noUnusedLocals", "--noUnusedParameters", "--target", "ES2022", "--module", "ES2022", "--moduleResolution", "bundler", "--lib", "ES2022,DOM,DOM.Iterable", "--skipLibCheck", "--rootDir", "src", "--outDir", output, "src/services/cvApi.ts", env];
    const result = existsSync(compiler)
        ? spawnSync(process.execPath, [compiler, ...flags], { stdio: "inherit" })
        : spawnSync(process.platform === "win32" ? "tsc.cmd" : "tsc", flags, { stdio: "inherit", shell: process.platform === "win32" });
    if (result.error) throw result.error;
    if (result.status !== 0) process.exitCode = result.status ?? 1;
    else {
        const tests = spawnSync(process.execPath, ["--experimental-vm-modules", "--test", "tests/interview-cv-ids.test.mjs"], {
            stdio: "inherit", env: { ...process.env, CV_IDS_COMPILED: output }
        });
        if (tests.error) throw tests.error;
        process.exitCode = tests.status ?? 1;
    }
} finally { rmSync(output, { recursive: true, force: true }); }
