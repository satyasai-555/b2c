import type { InterviewSessionRequest, InterviewSessionResponse } from "./types/interviewSession";
import type { InterviewMode, RoleSkillsRequest, ParsedJdContext } from "./types/interviewSetup";

// UI integration contract, not a new candidate-service API contract.
export type InterviewCandidateContext = {
    cvId: string;
    roleContext: RoleSkillsRequest | null;
};

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (value: unknown): value is string =>
    typeof value === "string" && UUID.test(value);

export function normalizeRoleContext(role: RoleSkillsRequest | null | undefined): RoleSkillsRequest | null {
    if (!role || typeof role.targetRole !== "string") return null;
    const targetRole = role.targetRole.trim();
    const { minExperience, maxExperience } = role;
    if (!targetRole || targetRole.length > 200 || !Number.isInteger(minExperience)
        || minExperience < 0 || minExperience > 2147483647 || maxExperience === null
        || !Number.isInteger(maxExperience) || maxExperience < minExperience
        || maxExperience > 2147483647) return null;
    return { targetRole, minExperience, maxExperience };
}

export function normalizeSkills(values: readonly string[]): string[] {
    const unique = new Map<string, string>();
    for (const value of values) {
        if (typeof value !== "string") continue;
        const skill = value.trim().replace(/\s+/g, " ");
        if (skill && skill.length <= 60 && !unique.has(skill.toLowerCase())) {
            unique.set(skill.toLowerCase(), skill);
        }
    }
    return [...unique.values()];
}

export function buildSetupRequest(
    mode: InterviewMode,
    context: InterviewCandidateContext | null | undefined,
    jd: ParsedJdContext | null,
    skills: readonly string[],
): InterviewSessionRequest | null {
    if (!isUuid(context?.cvId)) return null;
    const selectedSkills = normalizeSkills(skills);
    if (!selectedSkills.length || selectedSkills.length > 15) return null;
    if (mode === "role") {
        const role = normalizeRoleContext(context.roleContext);
        if (!role || role.maxExperience === null) return null;
        return { cvId: context.cvId, selectedSkills, interviewType: "ROLE_BASED", jdId: null,
            targetRole: role.targetRole, minExperience: role.minExperience, maxExperience: role.maxExperience };
    }
    if (!jd || !isUuid(jd.jdId) || typeof jd.jobTitle !== "string" || !jd.jobTitle.trim()) return null;
    return { cvId: context.cvId, selectedSkills, interviewType: "JD_BASED", jdId: jd.jdId,
        targetRole: null, minExperience: null, maxExperience: null };
}

export function configuredSessionId(response: InterviewSessionResponse, request: InterviewSessionRequest): string {
    // Avoid handing off an invalid or unrelated response. Backend remains authoritative for ownership.
    if (!response || !isUuid(response.interviewSessionId) || response.status !== "CONFIGURED"
        || response.cvId?.toLowerCase() !== request.cvId.toLowerCase()
        || response.interviewType !== request.interviewType
        || (response.jdId?.toLowerCase() ?? null) !== (request.jdId?.toLowerCase() ?? null)) {
        throw new Error("The configured interview could not be verified. Check your interview history before creating another.");
    }
    return response.interviewSessionId;
}
