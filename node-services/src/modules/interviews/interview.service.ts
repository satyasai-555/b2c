import { randomUUID } from "node:crypto";
import { InterviewRepository } from "./interview.repository.js";
import { InterviewStorage } from "./interview.storage.js";
import type { InterviewRecord } from "./interview.types.js";
export class InterviewService {
  constructor(private readonly repository = new InterviewRepository(), private readonly storage = new InterviewStorage()) {}
  async create(candidateId: string, body: { role?: string; configuration?: Record<string, unknown> }) {
    const now = new Date().toISOString();
    const record: InterviewRecord = { id: randomUUID(), candidateId, role: body.role?.trim() || "Interview", configuration: body.configuration ?? {}, status: "CREATED", startedAt: now, completedAt: null, durationSeconds: null, blobName: null, contentType: null, fileSizeBytes: null, uploadStatus: "PENDING", processingStatus: "PENDING", failureReason: null, createdAt: now, updatedAt: now };
    return this.repository.save(record);
  }
  private async owned(candidateId: string, id: string) { const record = await this.repository.find(id); if (!record) throw new Error("Interview not found"); if (record.candidateId !== candidateId) throw new Error("Interview not found"); return record; }
  async uploadUrl(candidateId: string, id: string, contentType: string) { const record = await this.owned(candidateId, id); if (!["CREATED", "RECORDING", "UPLOAD_PENDING"].includes(record.status)) throw new Error("Invalid interview state"); record.status = "UPLOAD_PENDING"; record.updatedAt = new Date().toISOString(); await this.repository.save(record); return this.storage.createGrant(candidateId, id, contentType); }
  async complete(candidateId: string, id: string, body: { blobName: string; contentType: string; fileSizeBytes: number; durationSeconds?: number }) { const record = await this.owned(candidateId, id); if (record.status === "UPLOADED" || record.status === "PROCESSING" || record.status === "READY") return record; if (record.status !== "UPLOAD_PENDING") throw new Error("Invalid interview state"); if (!await this.storage.verifyExists(body.blobName)) throw new Error("Uploaded blob not found"); Object.assign(record, { blobName: body.blobName, contentType: body.contentType, fileSizeBytes: body.fileSizeBytes, durationSeconds: body.durationSeconds ?? null, completedAt: new Date().toISOString(), status: "PROCESSING", uploadStatus: "UPLOADED", processingStatus: "PROCESSING", updatedAt: new Date().toISOString() }); return this.repository.save(record); }
  async get(candidateId: string, id: string) { return this.owned(candidateId, id); }
}
