import { Mic } from "lucide-react";
import type { InterviewMode } from "../types/interviewSetup";

type InterviewSessionSummaryProps = {
    mode: InterviewMode;
    interviewTitle: string | null;
    skillCount: number;
    canContinue: boolean;
    loading?: boolean;
    onStart: () => void;
};

export default function InterviewSessionSummary({
                                                    mode,
                                                    interviewTitle,
                                                    skillCount,
                                                    canContinue,
                                                    loading = false,
                                                    onStart,
                                                }: InterviewSessionSummaryProps) {
    const canStart = canContinue && !loading;

    const sessionDetails = [
        {
            label: "Based on",
            value:
                mode === "role"
                    ? "Target role"
                    : "Job description",
        },
        {
            label: "Skills",
            value: `${skillCount} selected`,
        },
        {
            label: "Answer by",
            value: "Voice or text",
        },
    ];

    return (
        <aside
            aria-labelledby="session-heading"
            className="rounded-2xl border border-[#dce3ef] bg-white p-6 sm:p-7 lg:sticky lg:top-6"
        >
            <div className="mb-7 flex items-start justify-between gap-4">
                <div>
                    <p className="mb-2 text-xs font-bold tracking-wide text-cyan-700">
                        INTERVIEW SESSION
                    </p>

                    <h2
                        id="session-heading"
                        className="text-2xl font-bold tracking-tight text-[#202052]"
                    >
                        {interviewTitle ||
                            (mode === "role"
                                ? "Role-based interview"
                                : "JD-based interview")}
                    </h2>
                </div>

                <span className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-gray-100">
          <Mic size={21} />
        </span>
            </div>

            {/* Interview details */}
            <dl className="space-y-3">
                {sessionDetails.map(({ label, value }) => (
                    <div
                        key={label}
                        className="flex items-center justify-between gap-4 rounded-xl bg-gray-50 px-4 py-3.5 text-sm"
                    >
                        <dt className="text-slate-600">
                            {label}
                        </dt>

                        <dd className="flex items-center gap-1.5 text-right font-semibold text-[#202052]">
                            {value}
                        </dd>
                    </div>
                ))}
            </dl>

            {/* Start Interview */}
            <button
                type="button"
                disabled={!canStart}
                onClick={onStart}
                className="mt-6 flex min-h-14 w-full items-center justify-center gap-2 rounded-xl bg-brand px-5 py-4 text-base font-bold text-white transition hover:bg-[#443da1] disabled:cursor-not-allowed disabled:bg-slate-300"
            >
                {loading ? (
                    <>
                        <span className="h-4 w-4 animate-spin rounded-full border-2 border-white border-t-transparent" />
                        Preparing interview...
                    </>
                ) : (
                    "Start Interview"
                )}
            </button>

            <p className="mt-3 text-center text-xs leading-6 text-slate-500">
                Check your microphone and choose how to answer
                before the interview begins.
            </p>
        </aside>
    );
}