import assert from "node:assert/strict";
import { test } from "node:test";
import { createRequire } from "node:module";
import { resolve } from "node:path";

const require = createRequire(import.meta.url);
const { createInterviewApi, InterviewApiError } = require(resolve(process.env.INTERVIEW_API_COMPILED));
const id = "b13e50d9721a4c04bde937a0";
const base = `/api/v1/interview/${id}`;
const role = { targetRole: "Java Developer", minExperience: 3, maxExperience: 5 };
const setup = {
    ...role,
    jdId: null,
    interviewType: "ROLE_BASED",
    selectedSkills: ["Java"]
};
const answer = { questionId: id, answerText: "Example answer", answerToken: "42345678-1234-4321-8765-123456789abc" };
const upload = { contentType: "audio/webm" };
const complete = { sizeBytes: 1024, etag: '"example"' };
const routes = [
    ["recommendRoleSkills", [role], "POST", "/api/v1/interview-setups/role-skills", role],
    ["createSession", [setup], "POST", "/api/v1/interview", setup],
    ["getSession", [id], "GET", base],
    ["startSession", [id], "POST", `${base}/start`],
    ["getCurrentQuestion", [id], "GET", `${base}/questions/current`],
    ["submitAnswer", [id, answer], "POST", `${base}/answers`, answer],
    ["completeSession", [id], "POST", `${base}/complete`],
    ["terminateSession", [id], "POST", `${base}/terminate`],
    ["getSpeechToken", [id], "POST", `${base}/speech-token`],
    ["createRecordingUpload", [id, "AUDIO", upload], "POST", `${base}/recordings/AUDIO/upload`, upload],
    ["completeRecordingUpload", [id, "AUDIO", complete], "POST", `${base}/recordings/AUDIO/complete`, complete],
    ["generateEvaluation", [id], "POST", `${base}/evaluation`],
    ["getEvaluation", [id], "GET", `${base}/evaluation`]
];
for (const [name, args, method, path, body] of routes) {
    test(`${name}: method, URL, auth, body, signal and single attempt`, async () => {
        let calls = 0;
        let tokens = 0;
        const signal = new AbortController().signal;
        const api = createInterviewApi(async () => { tokens++; return "test-token"; }, "https://api.example.invalid/", async (url, init) => {
            calls++;
            assert.equal(url, `https://api.example.invalid${path}`);
            assert.equal(init.method, method);
            assert.equal(init.headers.get("Authorization"), "Bearer test-token");
            assert.equal(init.headers.get("Accept"), "application/json");
            assert.equal(init.credentials, "omit");
            assert.equal(init.cache, "no-store");
            assert.equal(init.redirect, "error");
            assert.equal(init.signal, signal);
            assert.equal(init.headers.get("Content-Type"), body === undefined ? null : "application/json");
            assert.deepEqual(init.body === undefined ? undefined : JSON.parse(init.body), body);
            return Response.json({ ok: true });
        });
        assert.deepEqual(await api[name](...args, signal), { ok: true });
        assert.equal(tokens, 1);
        assert.equal(calls, 1);
    });
}

test("authentication failure never sends HTTP request", async () => {
    const api = createInterviewApi(async () => { throw new Error("private auth detail"); }, "", async () => assert.fail("unexpected fetch"));
    await assert.rejects(api.getSession(id), e => e instanceof InterviewApiError && e.code === "ACCESS_TOKEN_UNAVAILABLE" && !e.message.includes("private"));
});
test("401 is not retried", async () => {
    let calls = 0;
    const api = createInterviewApi(async () => "token", "", async () => { calls++; return Response.json({ message: "secret" }, { status: 401 }); });
    await assert.rejects(api.getSession(id), e => e.status === 401 && !e.message.includes("secret"));
    assert.equal(calls, 1);
});
test("409 preserves evaluation-in-progress code, not arbitrary backend message", async () => {
    const api = createInterviewApi(async () => "token", "", async () => Response.json({ code: "INTERVIEW_EVALUATION_IN_PROGRESS", message: "private answer" }, { status: 409 }));
    await assert.rejects(api.generateEvaluation(id), e => e.status === 409 && e.code === "INTERVIEW_EVALUATION_IN_PROGRESS" && !e.message.includes("private"));
});
test("503 non-JSON errors are safe", async () => {
    const api = createInterviewApi(async () => "token", "", async () => new Response("<html>private stack trace</html>", { status: 503 }));
    await assert.rejects(api.startSession(id), e => e.status === 503 && e.code === "REQUEST_FAILED" && !e.message.includes("private"));
});
test("network failures are not retried", async () => {
    let calls = 0;
    const api = createInterviewApi(async () => "token", "", async () => { calls++; throw new TypeError("private URL"); });
    await assert.rejects(api.submitAnswer(id, answer), e => e.code === "NETWORK_ERROR" && !e.message.includes("private"));
    assert.equal(calls, 1);
});
test("malformed success response is rejected", async () => {
    const api = createInterviewApi(async () => "token", "", async () => new Response("not JSON"));
    await assert.rejects(api.getSession(id), e => e.code === "INVALID_RESPONSE");
});
test("pre-aborted request does not acquire token or send HTTP request", async () => {
    const controller = new AbortController(); controller.abort();
    const api = createInterviewApi(async () => assert.fail("unexpected token"), "", async () => assert.fail("unexpected fetch"));
    await assert.rejects(api.getSession(id, controller.signal), { name: "AbortError" });
});
test("abort during token acquisition prevents HTTP request", async () => {
    const controller = new AbortController();
    const api = createInterviewApi(async () => { controller.abort(); return "token"; }, "", async () => assert.fail("unexpected fetch"));
    await assert.rejects(api.getSession(id, controller.signal), { name: "AbortError" });
});
test("invalid path ID is rejected before network access", () => {
    const api = createInterviewApi(async () => assert.fail("unexpected token"), "", async () => assert.fail("unexpected fetch"));
    assert.throws(() => api.getSession("../private"), e => e.code === "INVALID_REQUEST");
});
test("explicit answer replay preserves null answer and token", async () => {
    const replay = { ...answer, answerText: null };
    const api = createInterviewApi(async () => "token", "", async (_url, init) => {
        assert.deepEqual(JSON.parse(init.body), replay);
        return Response.json({ currentQuestion: null });
    });
    await api.submitAnswer(id, replay);
});

const oldUuid = '12345678-1234-4321-8765-123456789abc';
const never = () => createInterviewApi(async () => assert.fail('unexpected token'), '', async () => assert.fail('unexpected fetch'));
for (const invalidId of [oldUuid, id.toUpperCase(), id+'\n', id+'0', id.slice(1), 'g'+id.slice(1), null, 123]) {
    test(`reject noncanonical session ID ${JSON.stringify(invalidId)}`, () => assert.throws(() => never().getSession(invalidId), e => e.code === 'INVALID_REQUEST'));
}
test('reject legacy JD UUID in setup request', () => assert.throws(() => never().createSession({...setup,interviewType:'JD_BASED',jdId:oldUuid}), e => e.code === 'INVALID_REQUEST'));
test('reject UUID question ID before submitting answer', () => assert.throws(() => never().submitAnswer(id,{...answer,questionId:oldUuid}), e => e.code === 'INVALID_REQUEST'));
test('reject ObjectId as answer token', () => assert.throws(() => never().submitAnswer(id,{...answer,answerToken:id}), e => e.code === 'INVALID_REQUEST'));

const { ensureCandidateCv } = require(resolve(process.env.INTERVIEW_CV_COMPILED));

test("missing candidate CV is associated and confirmed before interview creation", async () => {
    const calls = [];
    let currentCvId = null;
    const candidateId = "0123456789abcdef01234567";
    const api = {
        getCandidate: async () => {
            calls.push("get");
            return { candidate: { id: candidateId, currentCvId } };
        },
        associateCv: async cvId => {
            calls.push("associate");
            currentCvId = cvId;
            return { id: candidateId, currentCvId };
        }
    };
    const signal = new AbortController().signal;
    await ensureCandidateCv(api, candidateId, id, "succeeded", signal);
    calls.push("create");
    assert.deepEqual(calls, ["get", "associate", "get", "create"]);
    assert.equal(currentCvId, id);
    calls.length = 0;
    await ensureCandidateCv(api, candidateId, id, "succeeded", signal);
    assert.deepEqual(calls, ["get"], "retry reuses the saved association");
});

test("existing active CV is preserved without an upload", async () => {
    const candidate = { id, currentCvId: id };
    const result = await ensureCandidateCv({
        getCandidate: async () => ({ candidate }),
        associateCv: async () => assert.fail("must not replace active CV")
    }, id, null, "idle", new AbortController().signal);
    assert.equal(result, candidate);
});

for (const [cvId, phase] of [[null, "succeeded"], ["invalid", "succeeded"], [id, "parsing"], [id, "failed"]]) {
    test(`CV preflight rejects unusable upload: ${cvId}/${phase}`, async () => {
        await assert.rejects(ensureCandidateCv({
            getCandidate: async () => ({ candidate: { id, currentCvId: null } }),
            associateCv: async () => assert.fail("unexpected association")
        }, id, cvId, phase, new AbortController().signal));
    });
}

test("association failure prevents subsequent interview creation", async () => {
    let created = false;
    await assert.rejects((async () => {
        await ensureCandidateCv({
            getCandidate: async () => ({ candidate: { id, currentCvId: null } }),
            associateCv: async () => { throw new Error("association failed"); }
        }, id, id, "succeeded", new AbortController().signal);
        created = true;
    })());
    assert.equal(created, false);
});

test("unconfirmed association is rejected", async () => {
    await assert.rejects(ensureCandidateCv({
        getCandidate: async () => ({ candidate: { id, currentCvId: null } }),
        associateCv: async () => ({ id, currentCvId: id })
    }, id, id, "succeeded", new AbortController().signal));
});

test("changed candidate prevents association", async () => {
    await assert.rejects(ensureCandidateCv({
        getCandidate: async () => ({ candidate: { id: "0123456789abcdef01234567" } }),
        associateCv: async () => assert.fail("unexpected association")
    }, id, id, "succeeded", new AbortController().signal));
});

test("abort during candidate lookup prevents association", async () => {
    const controller = new AbortController();
    await assert.rejects(ensureCandidateCv({
        getCandidate: async () => {
            controller.abort();
            return { candidate: { id, currentCvId: null } };
        },
        associateCv: async () => assert.fail("unexpected association")
    }, id, id, "succeeded", controller.signal), { name: "AbortError" });
});
