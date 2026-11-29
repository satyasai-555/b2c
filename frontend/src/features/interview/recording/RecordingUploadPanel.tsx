import { canUpload, uploadsVerified } from "./recordingUpload";
import type { UploadState } from "./recordingUpload";

type Props = { state: UploadState; terminal: boolean; enabled: boolean; onUpload: () => void; onCancel: () => void };
export default function RecordingUploadPanel({ state, terminal, enabled, onUpload, onCancel }: Props) {
    return <section className="mt-5 space-y-3 border-t border-indigo-100 pt-4" aria-label="Recording upload">
        <h3 className="font-bold">Secure recording upload</h3>
        {!terminal && <p className="text-xs">Recordings can be uploaded after interview completion or termination.</p>}
        {(["audio", "video"] as const).map(key => {
            const part = state[key];
            const label = part.phase === "verified" ? "Verified" : part.phase === "staging" ? "Uploading blocks" : part.phase === "committing" ? "Committing recording" : part.phase === "verifying" ? "Server verification" : part.phase === "verify-pending" ? "Verification pending" : part.phase === "commit-unknown" ? "Commit uncertain" : "Not uploaded";
            return <div key={key} className="space-y-1 text-xs"><p className="font-semibold capitalize">{key}: {label}</p>
                {part.totalBytes > 0 && <progress className="w-full" aria-label={`${key} staged bytes`} value={part.stagedBytes} max={part.totalBytes} />}
                {part.message && <p role={part.phase === "commit-unknown" ? "alert" : "status"}>{part.message}</p>}
            </div>;
        })}
        {state.error && <p role="alert" className="text-xs text-red-800">{state.error}</p>}
        {uploadsVerified(state) ? <p role="status" className="text-sm font-semibold text-green-800">Both recordings verified. Browser recording data released.</p> : <>
            <button type="button" className="rounded-lg bg-[#534db6] px-3 py-2 text-sm font-semibold text-white disabled:opacity-40" disabled={!terminal || !enabled || !canUpload(state)} onClick={onUpload}>Upload / verify recordings</button>
            {state.busy && <button type="button" className="ml-2 rounded-lg border border-indigo-200 px-3 py-2 text-sm" onClick={onCancel}>Cancel upload</button>}
            <p className="text-xs">Keep this page open until verification finishes. An uncertain commit requires support; no automatic upload retries are made.</p>
        </>}
    </section>;
}
