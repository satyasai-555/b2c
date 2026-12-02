import { MongoClient, ObjectId } from "mongodb";
import type { Candidate, CvRecord, InterviewRecord } from "../domain/types.js";

export class CandidateDb {
  private client?: MongoClient;
  async connect() {
    const uri = process.env.MONGODB_URI || process.env.B2C_MONGODB_URI;
    if (!uri) throw new Error("MONGODB_URI is required for candidate persistence");
    this.client = new MongoClient(uri, { serverSelectionTimeoutMS: 10000 });
    await this.client.connect();
    await this.candidates.createIndex({ keycloakSubject: 1 }, { unique: true, partialFilterExpression: { keycloakSubject: { $type: "string" } } });
    await this.candidates.createIndex({ guestSessionId: 1 });
  }
  async close() { await this.client?.close(); }
  private get candidates() {
    if (!this.client) throw new Error("Candidate database is not connected");
    return this.client.db(process.env.MONGODB_DATABASE || undefined).collection<Omit<Candidate, "id">>("candidates");
  }
  private async find(filter: Record<string, unknown>) {
    const doc = await this.candidates.findOne(filter);
    if (!doc) return null;
    const { _id, ...value } = doc;
    return { ...value, id: _id.toHexString() } as Candidate;
  }
  private readonly cvs = new Map<string, CvRecord>();
  private readonly interviews = new Map<string, InterviewRecord>();
  findCandidateByEmail(email: string) { return this.find({ email: email.toLowerCase() }); }
  findCandidateById(id: string) { return /^[0-9a-f]{24}$/.test(id) ? this.find({ _id: new ObjectId(id) }) : Promise.resolve(null); }
  findCandidateBySubject(subject: string) { return this.find({ keycloakSubject: subject }); }
  findCandidateByGuestSession(id: string) { return this.find({ guestSessionId: id, keycloakSubject: { $exists: false } }); }
  async saveCandidate({ id, ...value }: Candidate) { await this.candidates.updateOne({ _id: new ObjectId(id) }, { $set: value }, { upsert: true }); return { ...value, id }; }
  async resolveCandidate(subject: string, email: string, guestSessionId: string) {
    const time = new Date().toISOString();
    const name = (email.split("@")[0] ?? "").replace(/[._-]+/g, " ").trim();
    const doc = await this.candidates.findOneAndUpdate({ keycloakSubject: subject }, {
      $set: { email: email.toLowerCase(), updatedAt: time },
      $setOnInsert: { guestSessionId, name, initials: name.split(/\s+/).slice(0, 2).map(p => p[0]?.toUpperCase()).join(""), role: null, experience: null, location: null, currentCvId: null, createdAt: time },
    }, { upsert: true, returnDocument: "after" });
    const { _id, ...value } = doc!;
    return { ...value, id: _id.toHexString() } as Candidate;
  }
  saveCv(value: CvRecord) { this.cvs.set(value.id, value); return Promise.resolve(value); }
  listCvs(id: string) { return Promise.resolve([...this.cvs.values()].filter((item) => item.candidateId === id)); }
  saveInterview(value: InterviewRecord) { this.interviews.set(value.id, value); return Promise.resolve(value); }
  listInterviews(id: string) { return Promise.resolve([...this.interviews.values()].filter((item) => item.candidateId === id)); }
}
export const db = new CandidateDb();
