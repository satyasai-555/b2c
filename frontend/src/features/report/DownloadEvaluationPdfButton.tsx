import { useEffect, useRef, useState } from "react";
import { keycloak } from "../../services/keycloak";
import { directPdfIssue, type ReportModel } from "./interviewReportModel";
const buttonClass = "inline-flex min-h-12 items-center justify-center rounded-full border border-[#d9ddff] bg-white px-5 py-3 text-sm font-semibold text-[#495c84] hover:bg-indigo-50 disabled:opacity-50";
export default function DownloadEvaluationPdfButton({ model, subject }: { model: ReportModel; subject: string }) {
    const mounted = useRef(false), active = useRef(false);
    const [busy, setBusy] = useState(false), [error, setError] = useState("");
    useEffect(() => { mounted.current = true; return () => { mounted.current = false; }; }, []);
    const allowed = () => mounted.current && !!subject && !!keycloak.authenticated && keycloak.tokenParsed?.sub === subject;
    async function download() {
        if (active.current) return;
        const issue = directPdfIssue(model);
        if (issue) { setError(issue); return; }
        if (!allowed()) { setError("Sign in to download this report."); return; }
        active.current = true; setBusy(true); setError("");
        try {
            // Load the renderer only in the browser and only when requested.
            const { createEvaluationPdf } = await import("./InterviewEvaluationPdf");
            if (!allowed()) return;
            const blob = await createEvaluationPdf(model);
            if (!allowed()) return;
            if (!blob.size || blob.type !== "application/pdf") throw new Error("Invalid PDF output.");
            const url = URL.createObjectURL(blob);
            const anchor = document.createElement("a");
            try {
                anchor.href = url; anchor.download = "WelHire-Interview-Evaluation.pdf";
                document.body.appendChild(anchor); anchor.click();
            } finally {
                anchor.remove(); window.setTimeout(() => URL.revokeObjectURL(url), 30_000);
            }
        } catch {
            if (mounted.current) setError("PDF generation failed. Use Print / Save as PDF instead.");
        } finally { active.current = false; if (mounted.current) setBusy(false); }
    }
    return <div className="report-no-print space-y-2">
        <div className="flex flex-wrap gap-3">
            <button className={buttonClass} type="button" disabled={busy} onClick={() => void download()}>{busy ? "Generating PDF…" : "Download PDF"}</button>
            <button className={buttonClass} type="button" disabled={busy} onClick={() => { if (allowed()) window.print(); else setError("Sign in to print this report."); }}>Print / Save as PDF</button>
        </div>
        {error && <p role="alert" className="text-sm text-red-800">{error}</p>}
    </div>;
}
