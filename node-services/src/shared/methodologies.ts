import { randomUUID } from "node:crypto";
import { ObjectId } from "mongodb";
import type {
  CompleteInterviewPayload,
  CvRecord,
  AssociateCvPayload,
  InterviewRecord,
  SaveAnswersPayload,
  StartInterviewPayload,
  UploadCvPayload,
  UpsertCandidatePayload,
} from "./domain/types.js";
import { CandidateDb } from "./database/database.js";
const now = () => new Date().toISOString();
const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((x) => x[0]?.toUpperCase())
    .join("");
export class CandidateMethods {
  constructor(private readonly db: CandidateDb) {}
  async createOrUpdateGuest(
    guestSessionId: string,
    payload: UpsertCandidatePayload = {},
  ) {
    const old = await this.db.findCandidateByGuestSession(guestSessionId);
    const time = now();
    const name = payload.name ?? old?.name ?? "";
    return this.db.saveCandidate({
      id: old?.id ?? new ObjectId().toHexString(),
      guestSessionId,
      email: old?.email ?? "",
      name,
      initials: initials(name),
      role: payload.role ?? old?.role ?? null,
      experience: payload.experience ?? old?.experience ?? null,
      location: payload.location ?? old?.location ?? null,
      createdAt: old?.createdAt ?? time,
      updatedAt: time,
    });
  }
  async claimCandidate(guestSessionId: string, email: string, subject: string) {
    return this.db.resolveCandidate(subject, email, guestSessionId);
  }
  async updateCandidate(id: string, payload: UpsertCandidatePayload) {
    const old = await this.require(id);
    const name = payload.name ?? old.name;
    return this.db.saveCandidate({
      ...old,
      role: payload.role ?? old.role,
      experience: payload.experience ?? old.experience,
      location: payload.location ?? old.location,
      name,
      initials: initials(name),
      updatedAt: now(),
    });
  }
  async uploadCv(candidateId: string, payload: UploadCvPayload) {
    await this.require(candidateId);
    const cv: CvRecord = {
      id: randomUUID(),
      candidateId,
      fileName: payload.fileName,
      fileSize: payload.fileSize ?? null,
      mimeType: payload.mimeType ?? null,
      parsed: true,
      parsedDetails: {
        skills: ["React", "TypeScript", "JavaScript", "CSS"],
        yearsExperience: 3.5,
        parserVersion: "node-mock-parser-1.0",
      },
      uploadedAt: now(),
    };
    return this.db.saveCv(cv);
  }
  async associateCv(candidateId: string, payload: AssociateCvPayload) {
    const candidate = await this.require(candidateId);
    if (!/^[0-9a-f]{24}$/.test(payload.cvId)) throw new Error("Invalid CV identifier");
    return this.db.saveCandidate({ ...candidate, currentCvId: payload.cvId, updatedAt: now() });
  }
  saveAnswers(id: string, payload: SaveAnswersPayload) {
    return this.updateCandidate(id, payload);
  }
  async startInterview(candidateId: string, payload: StartInterviewPayload) {
    await this.require(candidateId);
    const interview: InterviewRecord = {
      id: randomUUID(),
      candidateId,
      role: payload.role,
      status: "started",
      answers: [],
      score: null,
      startedAt: now(),
      completedAt: null,
    };
    return this.db.saveInterview(interview);
  }
  async completeInterview(
    candidateId: string,
    interviewId: string,
    payload: CompleteInterviewPayload,
  ) {
    await this.require(candidateId);
    const old = (await this.db.listInterviews(candidateId)).find(
      (x) => x.id === interviewId,
    );
    if (!old) throw new Error("Interview not found");
    return this.db.saveInterview({
      ...old,
      status: "completed",
      answers: payload.answers,
      score: payload.answers.length ? 65 : null,
      completedAt: now(),
    });
  }
  async getCandidate(id: string) {
    const candidate = await this.require(id);
    return {
      candidate,
      cvs: await this.db.listCvs(id),
      interviews: await this.db.listInterviews(id),
    };
  }
  async getCandidateBySubject(subject: string) {
    const candidate = await this.db.findCandidateBySubject(subject);
    if (!candidate) throw new Error("Candidate not found");
    return candidate;
  }
  private async require(id: string) {
    const candidate = await this.db.findCandidateById(id);
    if (!candidate) throw new Error("Candidate not found");
    return candidate;
  }
}
