import { isObjectId } from "../../lib/identifiers";

type CandidateCv = { id: string; currentCvId?: string | null };
type CandidateCvApi = {
    getCandidate: () => Promise<{ candidate: CandidateCv }>;
    associateCv: (cvId: string) => Promise<CandidateCv>;
};

// Read persisted state on every attempt: an interrupted PUT may already have succeeded.
export async function ensureCandidateCv(
    api: CandidateCvApi,
    candidateId: string,
    uploadedCvId: string | null,
    uploadPhase: string,
    signal: AbortSignal,
): Promise<CandidateCv> {
    signal.throwIfAborted();
    const { candidate } = await api.getCandidate();
    signal.throwIfAborted();
    if (candidate.id !== candidateId || !isObjectId(candidate.id)) {
        throw new Error("Your candidate account changed. Reload before starting an interview.");
    }
    if (isObjectId(candidate.currentCvId)) return candidate;
    if (candidate.currentCvId) {
        throw new Error("Your saved CV association is invalid. Please contact support.");
    }
    if (uploadPhase !== "succeeded" || !isObjectId(uploadedCvId)) {
        throw new Error("Upload and parse your CV before starting an interview.");
    }
    await api.associateCv(uploadedCvId);
    signal.throwIfAborted();
    const { candidate: refreshed } = await api.getCandidate();
    signal.throwIfAborted();
    if (refreshed.id !== candidateId || refreshed.currentCvId !== uploadedCvId) {
        throw new Error("Your CV association could not be confirmed. Please try again.");
    }
    return refreshed;
}
