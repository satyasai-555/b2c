import { Check } from "lucide-react";
import type { InterviewMode } from "../types/interviewSetup.ts";

type InterviewModeSelectorProps = {
    mode: InterviewMode;
    disabled?: boolean;
    targetRole: string;
    onModeChange: (mode: InterviewMode) => void;
};

export default function InterviewModeSelector({
                                                  mode,
                                                  disabled = false,
                                                  targetRole,
                                                  onModeChange,
                                              }: InterviewModeSelectorProps) {
    const options = [
        {
            value: "role" as const,
            title: "Role-based",
            description: (
                <>
                    Skills suggested from <strong>{targetRole}</strong>.
                    Quickest way to start.
                </>
            ),
        },
        {
            value: "jd" as const,
            title: "From a job description",
            description:
                "Paste or upload a JD — we'll pull out the skills and context.",
        },
    ];

    return (
        <fieldset disabled={disabled}>
            <legend className="sr-only">Interview type</legend>

            <div className="grid gap-4 sm:grid-cols-2">
                {options.map((option) => {
                    const selected = mode === option.value;

                    return (
                        <label
                            key={option.value}
                            className="relative block cursor-pointer"
                        >
                            <input
                                type="radio"
                                name="interview-mode"
                                value={option.value}
                                checked={selected}
                                onChange={() => onModeChange(option.value)}
                                className="peer sr-only"
                            />

                            <div
                                className={[
                                    "relative h-full min-h-32 overflow-hidden",
                                    "rounded-xl border bg-white p-5 transition",
                                    "peer-focus-visible:ring-4",
                                    "peer-focus-visible:ring-brand/20",
                                    selected
                                        ? "border-brand"
                                        : "border-[#dce3ef] shadow-sm hover:border-violet-300",
                                ].join(" ")}
                            >
                                {selected && (
                                    <span
                                        aria-hidden="true"
                                        className="absolute inset-x-0 top-0 h-1 bg-brand"
                                    />
                                )}

                                <div className="mb-3 flex items-center justify-between gap-3">
                                    <h2 className="text-lg font-bold text-[#202052]">
                                        {option.title}
                                    </h2>

                                    <span
                                        aria-hidden="true"
                                        className={[
                                            "grid h-5 w-5 shrink-0 place-items-center",
                                            "rounded-full",
                                            selected
                                                ? "bg-brand text-white"
                                                : "bg-gray-200",
                                        ].join(" ")}
                                    >
                    {selected && <Check size={13} />}
                  </span>
                                </div>

                                <p className="text-sm leading-6 text-slate-600">
                                    {option.description}
                                </p>
                            </div>
                        </label>
                    );
                })}
            </div>
        </fieldset>
    );
}