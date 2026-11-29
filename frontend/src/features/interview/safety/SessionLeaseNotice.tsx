import type { LockState } from "./interviewSafety";
export default function SessionLeaseNotice({ status, retry }: { status: LockState; retry: () => void }) {
    if (status === "held") return null;
    return <div role="status" className="my-3 rounded-xl bg-amber-50 p-3 text-sm text-amber-900">
        <p>{status === "checking" ? "Checking exclusive interview access…" : status === "busy" ? "This interview is open in another tab. Close that tab before requesting control here." : "Exclusive interview access is unavailable in this browser. Use a supported browser over HTTPS."}</p>
        {status !== "checking" && <button type="button" className="mt-2 font-semibold underline" onClick={retry}>Request access again</button>}
    </div>;
}
