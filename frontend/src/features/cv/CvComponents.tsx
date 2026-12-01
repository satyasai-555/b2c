import { useEffect, useState, type DragEvent, type RefObject } from "react";
import type {UploadPhase} from "./CvAnalysisContext.tsx";

export const steps = [
  "Upload CV",
  "Your goal",
  "CV score",
  "Log in",
  "Analysis",
  "Interview",
  "Report",
];
export const features = [
  [
    "01",
    "Deep Skill Extraction",
    "Our AI analyzes your CV to extract key skills, experience, qualifications, projects and more.",
    "/images/DeepSkillExtraction.svg",
  ],
  [
    "02",
    "Target Match & Scoring",
    "Get an instant CV score showing how well you match your selected role and industry requirements.",
    "/images/TragetMatchScoring.svg",
  ],
  [
    "03",
    "Improve & Unlock Details",
    "See key strengths, missing skills and suggestions to improve. Log in to unlock your detailed analysis and personalized recommendations.",
    "/images/UnlockSkillsIcon.svg",
  ],
] as const;

export function CvStepper({ current = 0 }: { current?: number }) {
  return (
    <div className="flex min-h-[62px] shrink-0 gap-2 overflow-x-auto border-b border-slate-100 bg-[#fafaff] px-10 py-2 lg:min-h-[62px] lg:justify-between lg:gap-1 lg:overflow-hidden">
      {steps.map((step, index) => (
        <div
          className="flex shrink-0 items-center gap-1.5 whitespace-nowrap text-sm md:text-base lg:min-w-0 lg:shrink"
          key={step}
        >
          <div className={`flex items-center gap-1.5 rounded-full px-2 py-1.5 md:px-2.5 lg:px-2 md:py-2 ${index < current ? "bg-[#eaf2f9] font-semibold text-[#34445c]" : index === current ? "font-semibold text-[#5050bb]" : "text-[#64748b]"}`}>
          <b
            className={`grid h-8 w-8 place-items-center rounded-full text-sm ${index < current ? "bg-[#10b981] text-white" : index === current ? "bg-[#5453bd] text-white" : "bg-[#e5ebf4] text-[#52627a]"}`}
          >
            {index < current ? "✓" : index + 1}
          </b>
          <span>
            {step}
          </span>
          </div>
          {index < steps.length - 1 && (
            <i
              className={`mx-0.5 h-0.5 w-3 shrink-0 md:w-5 lg:flex-1 ${index < current ? "bg-[#6258df]" : "bg-[#dce3ed]"}`}
            />
          )}
        </div>
      ))}
    </div>
  );
}
export function UploadZone({
  inputRef,
  onSelect,
}: {
  inputRef: RefObject<HTMLInputElement | null>;
  onSelect: (file?: File) => void;
}) {
  const drop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    onSelect(event.dataTransfer.files[0]);
  };
  return (
    <div className="rounded-3xl border border-slate-100 bg-white p-4 shadow-[0_12px_35px_rgba(45,45,110,0.06)] sm:p-8">
      <div
        className="grid min-h-80 cursor-pointer place-content-center rounded-2xl border-[3px] border-dashed border-[#5754bd] bg-[#fbfbff] px-5 text-center transition hover:bg-[#f5f4ff]"
        onClick={() => inputRef.current?.click()}
        onDragOver={(event) => event.preventDefault()}
        onDrop={drop}
      >
        <div className="mx-auto mb-6 grid h-15 w-20 place-items-center rounded-2xl bg-[#5654bd] text-2xl text-white shadow-lg shadow-indigo-200">
          ↑
        </div>
        <h2 className="text-xl font-bold text-[#1d1d55] sm:text-2xl">
          Drag and drop your CV
        </h2>
        <p className="mt-2 text-base text-slate-500">
          or{" "}
          <button
            className="font-bold text-[#4d4db5]"
            onClick={(event) => {
              event.stopPropagation();
              inputRef.current?.click();
            }}
          >
            browse files
          </button>
        </p>
        <small className="mx-auto mt-4 w-max rounded-full border border-indigo-100 px-4 py-2 text-xs text-slate-600">
          PDF or DOCX · up to 5 MB
        </small>
        <input
          ref={inputRef}
          type="file"
          accept=".pdf,.docx"
          hidden
          onChange={(event) => onSelect(event.target.files?.[0])}
        />
      </div>
      <div className="flex flex-wrap items-center justify-between gap-4 border-t border-slate-100 py-5 text-sm text-slate-500 sm:text-base">
        <span className="inline-flex items-center gap-2">
          <img src="/images/LockIcon.svg" alt="" aria-hidden="true" className="h-4 w-4 object-contain" />
          Private until you choose to share.
        </span>
        <button className="font-bold text-[#4d4db5]" onClick={() => onSelect()}>
          No CV handy? Try a sample →
        </button>
      </div>
      <div className="flex flex-wrap justify-center gap-5 pb-5 text-sm text-slate-500 sm:gap-12">
        <span className="inline-flex items-center gap-2">
          <img src="/images/TickIcon.svg" alt="" aria-hidden="true" className="h-4 w-4 object-contain" />
          Zero Spam Guarantee
        </span>
        <span className="inline-flex items-center gap-2">
          <img src="/images/TickIcon.svg" alt="" aria-hidden="true" className="h-4 w-4 object-contain" />
          ATS Resume Parser 4.2
        </span>
      </div>
    </div>
  );
}
export function FeatureCards() {
  return (
    <section className="px-5 py-16 md:px-10 lg:px-16 lg:py-18" id="features">
      <span className="font-bold tracking-[0.2em] text-[#2e2c77]">
        CONTINUOUS INTELLIGENCE
      </span>
      <h2 className="mt-4 max-w-4xl text-4xl font-bold tracking-tight text-[#1d1d55] md:text-5xl">
        What happens after you drop your file?
      </h2>
      <div className="mt-10 grid gap-6 lg:grid-cols-3">
        {features.map(([number, title, text, image]) => (
          <article
            className="relative min-h-72 rounded-3xl border border-slate-200 bg-white p-7 shadow-sm md:p-10"
            key={number}
          >
            <b className="text-4xl text-indigo-200">{number}</b>
            <span className="absolute right-8 top-8 grid h-14 w-14 place-items-center rounded-2xl bg-transparent">
              <img src={image} alt="" className="h-8 w-8 object-contain" />
            </span>
            <h3 className="mt-12 text-2xl font-bold text-[#1d1d55]">{title}</h3>
            <p className="mt-4 text-base leading-7 text-slate-500">{text}</p>
          </article>
        ))}
      </div>
    </section>
  );
}
/* PROCESSING_MODAL_START */
export function ProcessingModal({
  file,
  phase,
  error,
  onClose,
  onContinue,
}: {
  file: { name: string; size: string; pages: string };
  phase: UploadPhase;
  error: string | null;
  onClose: () => void;
  onContinue: () => void;
}) {
  const progress = phase === "succeeded" ? 100 : phase === "parsing" ? 78 : phase === "uploading" ? 42 : phase === "initializing" ? 15 : 0;
  const processingDone = phase === "succeeded";
  const failed = phase === "failed";
  return (
    <div className="fixed inset-0 z-50 grid place-items-center overflow-y-auto bg-[#19182e]/45 p-4 sm:p-6">
      <section
        className="relative max-h-[calc(100vh-2rem)] w-full max-w-2xl overflow-y-auto rounded-3xl bg-white p-4 shadow-2xl sm:max-h-[calc(100vh-3rem)] sm:p-6"
        role="dialog"
        aria-modal="true"
      >
        <button
          className="absolute right-4 top-4 grid h-9 w-9 place-items-center rounded-full bg-slate-50 text-2xl leading-none text-slate-400"
          onClick={onClose}
          aria-label="Close"
        >
          ×
        </button>
        <div className="flex items-center gap-3 border-b border-slate-100 pb-4 pr-10">
          <img src="/images/UploadHead.svg" alt="" className="h-11 w-11 rounded-xl bg-[#5554bd] p-2 object-contain" />
         
          <div>
            <h2 className="text-md font-bold text-[#1d1d55] sm:text-xl">
              Uploading &amp; Analyzing CV
            </h2>
            <p className="text-xs text-slate-500 sm:text-sm">
              WelHire Adaptive Parsing Engine
            </p>
          </div>
        </div>
        <div className="mt-5 flex items-center gap-3 rounded-xl border border-purple-100 bg-purple-50/50 p-3">
          <span className="text-xl text-[#5654bd]">▣</span>
          <div className="min-w-0 flex-1">
            <b className="block truncate text-xs text-slate-800 sm:text-sm">
              {file.name}
            </b>
            <small className="text-xs text-slate-500">
              {file.size} · {file.pages}
            </small>
          </div>
          <strong className="shrink-0 rounded-full bg-emerald-100 px-2.5 py-1.5 text-[10px] text-emerald-700 sm:text-xs">
            {failed ? "FAILED" : `${progress}% ${processingDone ? "READ" : "PROCESSING"}`}
          </strong>
        </div>
        <div className="mt-4 flex justify-between gap-3 text-xs text-slate-600 sm:text-sm">
          <span>{failed ? "CV parsing could not be completed" : processingDone ? "CV data & telemetry complete" : "Reading CV data & telemetry..."}</span>
          <b className="text-[#5754bd]">{failed ? "Failed" : processingDone ? "Complete" : `${progress}%`}</b>
        </div>
        <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-slate-100">
          {!failed && <i className="block h-full rounded-full bg-indigo-300 transition-all duration-500" style={{ width: `${progress}%` }} />}
        </div>
        <div className="mt-5 space-y-2 rounded-xl border border-slate-100 p-3 text-xs sm:p-4 sm:text-sm">
          <p className={["uploading", "parsing", "succeeded"].includes(phase) ? "text-emerald-600" : "text-indigo-400 animate-pulse"}>
            {["uploading", "parsing", "succeeded"].includes(phase) ? "✓" : "•"}{" "}
            <span className="text-slate-700">
              File verified &amp; virus scanned
            </span>
          </p>
          <p className={["parsing", "succeeded"].includes(phase) ? "text-emerald-600" : "text-indigo-400 animate-pulse"}>
            {["parsing", "succeeded"].includes(phase) ? "✓" : "•"}{" "}
            <span className="text-slate-700">
              Extracting <b>48 skills &amp; work history</b> (3.5 yrs detected)
            </span>
          </p>
          <p className={processingDone ? "text-emerald-600" : "text-indigo-400 animate-pulse"}>
            {processingDone ? "✓" : "•"}{" "}
            <span className="text-slate-700">
              Formatting profile for role matching
            </span>
          </p>
        </div>
        <div className="mt-4 rounded-xl border border-indigo-100 bg-indigo-50 p-3 text-xs text-indigo-700 sm:text-sm">
          {failed ? "CV parsing failed. Please try uploading your CV again." : error ?? (processingDone ? "Ready for your quick questions." : "Almost ready! Calibrating your questions...")}
        </div>
        <button
          className="mt-4 w-full rounded-xl bg-[#5754bd] px-4 py-3 text-sm font-bold text-white shadow-lg shadow-indigo-200 disabled:cursor-not-allowed disabled:opacity-50 sm:text-base"
          onClick={onContinue}
          disabled={!processingDone}
          aria-disabled={!processingDone}
        >
          Answer 3 Quick Questions{" "}
          <span className="float-right text-xl">→</span>
        </button>
      </section>
    </div>
  );
}

export function ScoringModal({
  stage,
  error,
  onClose,
  onContinue,
}: {
  stage: "matching" | "calculating" | "complete";
  error?: string | null;
  onClose: () => void;
  onContinue: () => void;
}) {
  const scoringDone = stage === "complete";
  const matchingDone = stage === "calculating" || scoringDone;
  return (
    <div className="fixed inset-0 z-50 grid place-items-center bg-[#19182e]/45 p-3 backdrop-blur-[2px]">
      <section
        className="scoring-modal relative w-full max-w-xl rounded-3xl bg-white p-3 shadow-2xl sm:p-7"
        role="dialog"
        aria-modal="true"
      >
        <button
          className="absolute right-5 top-5 grid h-9 w-9 place-items-center rounded-full bg-slate-100 text-xl text-slate-500"
          onClick={onClose}
          aria-label="Close"
        >
          ×
        </button>
        <div className="flex items-center gap-6 pr-15">
          <span className="grid h-12 w-12 place-items-center rounded-full border-8 border-slate-100 border-r-cyan-400 text-xl">
            <img src="/images/UploadHead.svg" alt="" className="h-5 w-5 object-contain" />
          </span>
          <div>
            <h1 className="text-xl font-bold text-[#131750]">
              Scoring your CV
            </h1>
            <p className="text-base text-slate-600">
              for Frontend Engineer roles
            </p>
          </div>
        </div>
        <div className="mt-7 space-y-3">
          <div className="flex items-center gap-4 rounded-2xl bg-slate-100 p-4 text-lg">
            <span className="grid h-10 w-10 place-items-center rounded-full bg-cyan-300 text-white">
              <img src="/images/TickIcon.svg" alt="" className="h-5 w-5 object-contain" />
              ✓
            </span>
            <p className="font-700 text-[#131750]">Reading your CV</p>
            <small className="ml-auto text-cyan-700">DONE</small>
          </div>
          <div className="flex items-center gap-4 rounded-2xl bg-slate-100 p-4 text-lg">
            <span className="grid h-10 w-10 place-items-center rounded-full bg-cyan-300 text-white">
            <img src={matchingDone ? "/images/TickIcon.svg" : "/images/Reload.svg"} alt="" className={`h-5 w-5 object-contain ${matchingDone ? "" : "animate-spin"}`} />
              
            </span>
            <p className="font-700 text-[#131750]">Matching to Frontend Engineer roles</p>
            {matchingDone && <small className="ml-auto text-cyan-700">DONE</small>}
          </div>
          <div className="flex items-center gap-4 rounded-2xl bg-slate-100 p-4 text-lg text-[#1d1d55]">
            <span className="grid h-10 w-10 place-items-center rounded-full bg-cyan-700 text-white">
            <img src={scoringDone ? "/images/TickIcon.svg" : "/images/Reload.svg"} alt="" className={`h-5 w-5 object-contain ${scoringDone ? "" : "animate-spin"}`} />
          
            </span>
            <p className="font-700 text-[#131750]">Calculating your score</p>
            {scoringDone && <small className="ml-auto text-cyan-700">READY</small>}
          </div>
        </div>
        {error && <p role="alert" className="mt-4 rounded-xl bg-red-50 p-3 text-sm text-red-700">{error}</p>}
        <button
          disabled={!scoringDone}
          className={`mt-7 w-full rounded-2xl px-4 py-4 text-xl font-bold text-white ${scoringDone ? "bg-[#5754bd]" : "cursor-not-allowed bg-[#a8a8dc]"}`}
          onClick={onContinue}
        >
          View CV Score &amp; Insights <span className="float-right">→</span>
        </button>
      </section>
    </div>
  );
}
