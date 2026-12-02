import { isObjectId } from "../../lib/identifiers";
import { normalizeRoleContext, type InterviewCandidateContext } from "./setupRequest";
import type { CvAnswers } from "../cv/candidateFlow.types";

// Local integration only: browser CV state is not proof of candidate ownership.
export function buildLocalCandidateContext(
    cvId: string | null,
    uploadPhase: string,
    answers: CvAnswers,
): InterviewCandidateContext | null {
    if (uploadPhase !== "succeeded" || !isObjectId(cvId)) return null;
    const ranges: Record<string, { minExperience: number; maxExperience: number }> = {
        "0-1yrs": { minExperience: 0, maxExperience: 1 },
        "1-3yrs": { minExperience: 1, maxExperience: 3 },
        "3-5yrs": { minExperience: 3, maxExperience: 5 },
        "5-8yrs": { minExperience: 5, maxExperience: 8 },
        "8+yrs" : {minExperience: 8, maxExperience: 30},
    };
    const selection = answers.experience.replace(/[–—]/g, "-").replace(/\s+/g, "").toLowerCase();
    const range = ranges[selection];
    return {
        cvId,
        roleContext: range ? normalizeRoleContext({ targetRole: answers.role, ...range }) : null,
    };
}
