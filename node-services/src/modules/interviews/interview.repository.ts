import type { InterviewRecord } from "./interview.types.js";
export class InterviewRepository {
  private readonly records = new Map<string, InterviewRecord>();
  save(record: InterviewRecord) { this.records.set(record.id, record); return Promise.resolve(record); }
  find(id: string) { return Promise.resolve(this.records.get(id) ?? null); }
}
