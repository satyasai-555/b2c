import { isObjectId } from "../../lib/identifiers";
import { JD_FIELD_LIMITS } from "./types/interviewJd";
import type { JdEditableField, ParsedJdResponse, UpdateJdRequest } from "./types/interviewJd";
import type { ParsedJdContext } from "./types/interviewSetup";
import { normalizeSkills } from "./setupRequest";

export type JdDraft = Partial<Record<JdEditableField, string>>;
export const jdFields = Object.keys(JD_FIELD_LIMITS) as JdEditableField[];

export function mapJdContext(jd: ParsedJdResponse): ParsedJdContext {
    if (!isObjectId(jd.jdId)) throw new Error("Invalid job description ID.");
    return { jdId: jd.jdId, jobTitle: jd.jobTitle, company: jd.companyName,
        seniorityLevel: jd.seniorityLevel, yearsOfExperience: jd.yearsOfExperience,
        workLocation: jd.workLocation, workMode: jd.workMode,
        suggestedSkills: normalizeSkills(jd.suggestedSkills).slice(0, 15),
        alsoConsider: normalizeSkills(jd.alsoConsider) };
}

export function canEditJdField(jd: ParsedJdResponse, field: JdEditableField,
                               confirmed: readonly JdEditableField[]): boolean {
    return jd[field] === null || confirmed.includes(field);
}

export function buildJdPatch(jd: ParsedJdResponse, draft: JdDraft,
                             confirmed: readonly JdEditableField[]): UpdateJdRequest {
    const patch: UpdateJdRequest = {};
    for (const field of jdFields) {
        const raw = draft[field];
        if (raw === undefined || raw === (jd[field] ?? "")) continue;
        if (!canEditJdField(jd, field, confirmed)) throw new Error("Only missing or previously saved fields can be edited.");
        const value = raw.trim();
        if (!value || raw.length > JD_FIELD_LIMITS[field]) throw new Error("Enter nonblank JD details within the field limits.");
        if (value !== jd[field]) patch[field] = value;
    }
    return patch;
}

// Only a successful PATCH response can establish provenance in this workflow.
export function confirmJdPatch(previous: ParsedJdResponse, updated: ParsedJdResponse,
                               patch: UpdateJdRequest, confirmed: readonly JdEditableField[]): JdEditableField[] {
    if (!isObjectId(previous.jdId) || previous.jdId !== updated.jdId) throw new Error("JD update could not be verified.");
    const changed = jdFields.filter(field => typeof patch[field] === "string");
    if (changed.some(field => updated[field] !== patch[field])) throw new Error("JD update could not be verified.");
    return [...new Set([...confirmed, ...changed])];
}
