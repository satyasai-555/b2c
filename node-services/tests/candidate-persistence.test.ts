import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { MongoClient, ObjectId } from "mongodb";
import "dotenv/config";
import { CandidateDb } from "../src/shared/database/database.js";

// Run with npx tsx tests/candidate-persistence.test.ts against the configured MongoDB.
const subject = `persistence-test-${randomUUID()}`;
const guest = randomUUID();
const db = new CandidateDb();
const verifier = new MongoClient(process.env.MONGODB_URI || process.env.B2C_MONGODB_URI!);
try {
  await db.connect();
  const candidates = await Promise.all(Array.from({ length: 8 }, () => db.resolveCandidate(subject, "persistence-test@example.invalid", guest)));
  const candidate = candidates[0]!;
  assert.match(candidate.id, /^[0-9a-f]{24}$/);
  assert.equal(new Set(candidates.map(value => value.id)).size, 1);
  await db.saveCandidate({ ...candidate, name: "Saved profile", currentCvId: "674b01234567890123456789" });
  await db.close();
  await db.connect();
  const next = await db.resolveCandidate(subject, "updated@example.invalid", randomUUID());
  assert.equal(next.id, candidate.id);
  assert.equal(next.name, "Saved profile");
  assert.equal(next.currentCvId, "674b01234567890123456789");
  assert.equal(next.email, "updated@example.invalid");
  await verifier.connect();
  const collection = verifier.db(process.env.MONGODB_DATABASE || undefined).collection("candidates");
  assert.equal(await collection.countDocuments({ keycloakSubject: subject }), 1);
  assert.ok(await collection.findOne({ _id: new ObjectId(candidate.id), keycloakSubject: subject }));
  console.log("PASS: concurrent login, ObjectId mapping, reconnect persistence, profile preservation, email refresh");
} finally {
  await verifier.connect();
  await verifier.db(process.env.MONGODB_DATABASE || undefined).collection("candidates").deleteMany({ keycloakSubject: subject });
  await verifier.close();
  await db.close();
}
