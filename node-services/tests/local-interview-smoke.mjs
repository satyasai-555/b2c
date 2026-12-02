// Manual smoke test: requires the local Java interview bypass and AI mocks.
// Creates demo JD/session records and leaves them available for inspection.
import assert from "node:assert/strict";

const base = "http://localhost:9001";
let ready = false;
for (let attempt = 0; attempt < 30; attempt++) {
  try { ready = (await fetch(base + "/actuator/health", { signal: AbortSignal.timeout(1500) })).ok; } catch { /* Container may still be starting. */ }
  if (ready) break;
  await new Promise(resolve => setTimeout(resolve, 1000));
}
assert.ok(ready, "Local Java did not become healthy");
async function api(path, method = "GET", body) {
  const multipart = body instanceof FormData;
  const response = await fetch(base + path, {
    method,
    headers: { Authorization: "Bearer deliberately-invalid-local-test", ...(!multipart ? { "Content-Type": "application/json" } : {}) },
    ...(body === undefined ? {} : { body: multipart ? body : JSON.stringify(body) }),
  });
  const value = await response.json();
  assert.ok(response.ok, `${path} ${response.status} ${JSON.stringify(value)}`);
  return value;
}

// A valid in-memory PDF exercises the actual multipart validation path.
function pdf() {
  const stream = "BT /F1 12 Tf 30 750 Td (Full Stack Engineer React TypeScript Java communication teamwork) Tj ET";
  const objects = ["<< /Type /Catalog /Pages 2 0 R >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
    "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>", `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`];
  let result = "%PDF-1.4\n";
  const offsets = [0];
  objects.forEach((object, i) => { offsets.push(Buffer.byteLength(result)); result += `${i + 1} 0 obj\n${object}\nendobj\n`; });
  const xref = Buffer.byteLength(result);
  result += `xref\n0 6\n0000000000 65535 f \n${offsets.slice(1).map(offset => String(offset).padStart(10, "0") + " 00000 n \n").join("")}trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
  return new Blob([result], { type: "application/pdf" });
}

const skills = await api("/api/v1/interview-setups/role-skills", "POST", { targetRole: "Full Stack Engineer", minExperience: 3, maxExperience: 5 });
assert.ok(skills.suggestedSkills.length);
console.log("PASS role skills");
const textJd = await api("/api/v1/jds/parse", "POST", { jobDescriptionText: "Full Stack Engineer with 3 to 5 years of experience in React, TypeScript and Java. Collaborate with teams and deliver reliable applications." });
const form = new FormData();
form.append("file", pdf(), "local-test-jd.pdf");
const fileJd = await api("/api/v1/jds/parse", "POST", form);
console.log("PASS JD text and PDF parsing");

for (const [mode, jd] of [["ROLE_BASED", null], ["JD_BASED", textJd], ["JD_BASED", fileJd]]) {
  if (jd) await api(`/api/v1/jds/${jd.jdId}`);
  const session = await api("/api/v1/interview", "POST", {
    cvId: "674b01234567890123456789", interviewType: mode, jdId: jd?.jdId ?? null,
    targetRole: jd ? null : "Full Stack Engineer", minExperience: jd ? null : 3, maxExperience: jd ? null : 5,
    selectedSkills: ["React", "TypeScript", "Communication"],
  });
  const path = `/api/v1/interview/${session.interviewSessionId}`;
  console.log(`Created ${mode} ${session.interviewSessionId}`);
  await api(path + "/start", "POST");
  let done = false;
  for (let count = 0; count < 30; count++) {
    const progress = await api(path + "/questions/current");
    if (progress.allQuestionsAnswered) { done = true; break; }
    assert.ok(progress.currentQuestion, "Expected current question");
    await api(path + "/answers", "POST", {
      questionId: progress.currentQuestion.questionId,
      answerText: "I profile performance bottlenecks, design typed reusable components, write automated tests, collaborate with stakeholders, and measure improvements using application metrics.",
      answerToken: progress.currentQuestion.answerToken,
    });
  }
  assert.ok(done, "Question flow did not finish");
  const completed = await api(path + "/complete", "POST");
  assert.equal(completed.status, "COMPLETED");
  await api(path + "/evaluation", "POST");
  await api(path + "/evaluation");
  console.log(`PASS ${mode} questions answers completion and mock analysis`);
}
