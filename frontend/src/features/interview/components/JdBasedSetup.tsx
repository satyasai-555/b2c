import { useRef, useState } from "react";
import {
    ArrowRight,
    FileText,
    Upload,
    X,
    RefreshCw,
} from "lucide-react";

import SkillSelector from "./SkillSelector";
import { JD_FIELD_LIMITS } from "../types/interviewJd";
import type { JdEditableField, ParsedJdResponse } from "../types/interviewJd";
import { canEditJdField, jdFields } from "../jdContext";
import type { JdDraft } from "../jdContext";

const fieldLabels: Record<JdEditableField, string> = {
    jobTitle: "Job title", companyName: "Company name", seniorityLevel: "Seniority level",
    yearsOfExperience: "Years of experience", workLocation: "Work location", workMode: "Work mode"
};

import type {
    JdParsingInput,
    ParsedJdContext,
} from "../types/interviewSetup";

type JdBasedSetupProps = {
    parsedJd: ParsedJdContext | null;
    jd: ParsedJdResponse | null;
    draft: JdDraft;
    confirmedFields: JdEditableField[];
    needsRefresh: boolean;
    onEdit: (field: JdEditableField, value: string) => void;
    onSave: () => void;
    onDiscard: () => void;
    onReload: () => void;
    selectedSkills: string[];
    loading: boolean;
    disabled?: boolean;
    error: string | null;
    onParse: (input: JdParsingInput) => void;
    onSkillsChange: (skills: string[]) => void;
    onChangeJd: () => void;
};

const MAX_FILE_SIZE = 5 * 1024 * 1024;

export default function JdBasedSetup({
                                         parsedJd, jd, draft, confirmedFields, needsRefresh,
                                         onEdit, onSave, onDiscard, onReload,
                                         selectedSkills,
                                         loading,
                                         disabled = false,
                                         error,
                                         onParse,
                                         onSkillsChange,
                                         onChangeJd,
                                     }: JdBasedSetupProps) {
    const [jobDescription, setJobDescription] = useState("");
    const [selectedFile, setSelectedFile] = useState<File | null>(null);
    const [fileError, setFileError] = useState("");

    const fileInputRef = useRef<HTMLInputElement>(null);

    const canParse =
        !loading && !disabled &&
        !fileError &&
        (Boolean(selectedFile) ||
            jobDescription.trim().length > 0);

    function handleFileSelection(file: File | undefined) {
        setFileError("");

        if (!file) return;

        if (!/\.(pdf|docx)$/i.test(file.name)) {
            setFileError("Please upload a PDF or DOCX file.");
            return;
        }

        if (file.size === 0) {
            setFileError("The selected file is empty.");
            return;
        }

        if (file.size > MAX_FILE_SIZE) {
            setFileError("File size must not exceed 5 MB.");
            return;
        }

        setSelectedFile(file);
        setJobDescription("");
    }

    function removeFile() {
        setSelectedFile(null);
        setFileError("");

        if (fileInputRef.current) {
            fileInputRef.current.value = "";
        }
    }

    function handleParse() {
        if (!canParse) return;

        if (selectedFile) {
            onParse({
                type: "file",
                file: selectedFile,
            });

            return;
        }

        onParse({
            type: "text",
            text: jobDescription.trim(),
        });
    }

    function handleChangeJd() {
        setJobDescription("");
        removeFile();
        onChangeJd();
    }

    if (parsedJd && jd) {
        const dirty = Object.keys(draft).length > 0;
        return (
            <div className="space-y-6">
                <section className="rounded-2xl border border-[#dce3ef] bg-white p-6 sm:p-8">
                    <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
                        <div>
                            <h2 className="text-xl font-bold text-[#202052]">
                                Job context we captured
                            </h2>

                            <p className="mt-2 text-sm text-slate-600">
                                Extracted from your job description.
                            </p>
                        </div>

                        <button
                            type="button"
                            disabled={loading || disabled}
                            onClick={handleChangeJd}
                            className="text-sm font-semibold text-brand hover:underline"
                        >
                            Change JD
                        </button>
                    </div>

                    <p className="mb-4 text-sm text-slate-600">
                        Fill missing details if available. A job title is required; other details are optional.
                        Populated fields are read-only unless you saved them in this setup.
                    </p>
                    <div className="grid gap-4 sm:grid-cols-2">
                        {jdFields.map(field => {
                            const editable = canEditJdField(jd, field, confirmedFields);
                            return <label key={field} className="block">
                                <span className="mb-2 block text-xs font-semibold text-slate-500">{fieldLabels[field]}{field === "jobTitle" ? " *" : ""}</span>
                                {editable ? <input
                                    type="text"
                                    value={draft[field] ?? jd[field] ?? ""}
                                    maxLength={JD_FIELD_LIMITS[field]}
                                    placeholder={`Enter ${fieldLabels[field].toLowerCase()}`}
                                    disabled={loading || disabled || needsRefresh}
                                    onChange={event => onEdit(field, event.target.value)}
                                    className="w-full rounded-xl border border-[#dce3ef] px-4 py-3 text-sm disabled:bg-slate-50"
                                /> : <span className="block break-words rounded-xl border border-[#dce3ef] bg-slate-50 px-4 py-3 text-sm">{jd[field]?.trim() || "Not specified (read-only)"}</span>}
                            </label>;
                        })}
                    </div>
                    {error && <p role="alert" className="mt-4 text-sm text-red-600">{error}</p>}
                    {needsRefresh && <p role="status" className="mt-3 text-sm text-slate-600">Reload saved details before making further changes. This discards unsaved edits.</p>}
                    <div className="mt-5 flex flex-wrap gap-3">
                        <button type="button" onClick={onSave} disabled={!dirty || loading || disabled || needsRefresh}
                                className="rounded-xl bg-brand px-4 py-3 text-sm font-semibold text-white disabled:opacity-50">Save JD details</button>
                        {dirty && !needsRefresh && <button type="button" onClick={onDiscard} disabled={loading || disabled}
                                                           className="text-sm font-semibold text-brand disabled:opacity-50">Discard edits</button>}
                        <button type="button" onClick={onReload} disabled={loading || disabled}
                                className="text-sm font-semibold text-brand disabled:opacity-50">{dirty ? "Discard edits and reload saved details" : "Reload saved details"}</button>
                    </div>
                    {loading && <p role="status" className="mt-3 text-sm text-slate-600">Updating job details…</p>}
                </section>

                <SkillSelector
                    title="Skills captured from the JD"
                    selectedSkills={selectedSkills}
                    alsoConsider={parsedJd.alsoConsider}
                    onSkillsChange={onSkillsChange}
                    disabled={loading || disabled}
                />

                <div className="flex justify-end">
                    <button
                        type="button"
                        disabled={loading || disabled}
                        onClick={() =>
                            onSkillsChange([...parsedJd.suggestedSkills])
                        }
                        className="inline-flex items-center gap-2 text-sm font-semibold text-brand disabled:opacity-50"
                    >
                        <RefreshCw size={15} />
                        Reset defaults
                    </button>
                </div>
            </div>
        );
    }

    return (
        <section
            aria-busy={loading}
            className="rounded-2xl border border-[#dce3ef] bg-white p-6 sm:p-8"
        >
            <h2 className="text-xl font-bold text-[#202052]">
                Paste the job description
            </h2>

            <p className="mt-2 text-sm leading-7 text-slate-600">
                Paste or upload a JD — we'll pull out the skills
                and context.
            </p>

            <fieldset disabled={loading || disabled} className="mt-6">
                <legend className="sr-only">
                    Provide job description
                </legend>

                <textarea
                    aria-label="Job description"
                    value={jobDescription}
                    onChange={(event) => {
                        removeFile();
                        setJobDescription(event.target.value);
                    }}
                    rows={8}
                    maxLength={20000}
                    placeholder="Paste the complete job description here..."
                    className="w-full resize-y rounded-xl border border-[#dce3ef] bg-white p-4 text-sm leading-7 text-[#202052] outline-none transition focus:border-brand focus:ring-4 focus:ring-brand/10 disabled:bg-slate-50"
                />

                <div className="mt-2 flex justify-between text-xs text-slate-500">
                    <span>Plain text input</span>

                    <span>
            {jobDescription.length.toLocaleString()} / 20,000
          </span>
                </div>

                <input
                    ref={fileInputRef}
                    type="file"
                    accept=".pdf,.docx"
                    className="hidden"
                    onChange={(event) => {
                        handleFileSelection(event.target.files?.[0]);
                        event.target.value = "";
                    }}
                />

                {selectedFile && (
                    <div className="mt-5 flex items-center gap-3 rounded-xl border border-violet-100 bg-violet-50 p-4">
                        <FileText
                            size={21}
                            className="shrink-0 text-brand"
                        />

                        <span className="min-w-0 flex-1 truncate text-sm font-medium text-brand">
              {selectedFile.name}
            </span>

                        <button
                            type="button"
                            aria-label="Remove JD file"
                            onClick={removeFile}
                        >
                            <X size={17} className="text-brand" />
                        </button>
                    </div>
                )}

                <div className="mt-6 flex flex-wrap items-center justify-between gap-4">
                    <button
                        type="button"
                        onClick={() => fileInputRef.current?.click()}
                        className="inline-flex items-center gap-3 rounded-xl border border-[#dce3ef] px-4 py-3 text-sm font-semibold text-[#202052] transition hover:bg-slate-50 disabled:opacity-50"
                    >
                        <Upload size={18} />

                        <span className="text-left">
              Upload a JD file

              <span className="block text-xs font-normal text-slate-500">
                PDF, DOCX · Max 5 MB
              </span>
            </span>
                    </button>

                    <button
                        type="button"
                        disabled={!canParse}
                        onClick={handleParse}
                        className="inline-flex items-center gap-2 rounded-xl bg-brand px-6 py-3.5 text-sm font-bold text-white transition disabled:cursor-not-allowed disabled:bg-slate-300"
                    >
                        {loading ? (
                            <>
                                <span className="h-4 w-4 animate-spin rounded-full border-2 border-white border-t-transparent" />
                                Reading JD...
                            </>
                        ) : (
                            <>
                                Read this JD
                                <ArrowRight size={17} />
                            </>
                        )}
                    </button>
                </div>
            </fieldset>

            {(fileError || error) && (
                <p role="alert" className="mt-4 text-sm text-red-600">
                    {fileError || error}
                </p>
            )}
        </section>
    );
}