import { normalizeRoleContext, type InterviewCandidateContext } from "./setupRequest";
import type { CvAnswers } from "../cv/candidateFlow.types";

// Local UI context only: candidate identity and current CV are resolved by Java.
export function buildLocalCandidateContext(
    _cvId: string | null,
    _uploadPhase: string,
    answers: CvAnswers,
): InterviewCandidateContext {
    const ranges: Record<string, { minExperience: number; maxExperience: number }> = {
        "0-1yrs": { minExperience: 0, maxExperience: 1 },
        "1-3yrs": { minExperience: 1, maxExperience: 3 },
        "3-5yrs": { minExperience: 3, maxExperience: 5 },
        "5-8yrs": { minExperience: 5, maxExperience: 8 },
        "8+yrs": { minExperience: 8, maxExperience: 30 },
    };
    const selection = answers.experience.replace(/[–—]/g, "-").replace(/\s+/g, "").toLowerCase();
    const range = ranges[selection];
    return {
        roleContext: range ? normalizeRoleContext({ targetRole: answers.role, ...range }) : null,
    };
}
