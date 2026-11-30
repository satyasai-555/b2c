import assert from "node:assert/strict";
import { test } from "node:test";
import { createRequire } from "node:module";
import { resolve } from "node:path";

const require = createRequire(import.meta.url);
const { createInterviewApi, InterviewApiError } = require(resolve(process.env.INTERVIEW_API_COMPILED));
const id = "b13e50d9721a4c04bde937a0";
const otherId = "c64c12b583954ad6813140aa";
const url = `/api/v1/jds/${id}`;
const dto = { jdId: id, jobTitle: null, companyName: null, seniorityLevel: "Senior", yearsOfExperience: "5-8 years", workLocation: null, workMode: null, suggestedSkills: ["Java", "Spring Boot"], alsoConsider: [] };
const text = { jobDescriptionText: "Develop Java services." };
const pdf = () => new File(["%PDF-1.7\nexample"], "job.PDF", { type: "application/pdf" });
const docx = () => new File(["fixture"], "job.docx", { type: "application/vnd.openxmlformats-officedocument.wordprocessingml.document" });
const never = () => createInterviewApi(async () => assert.fail("unexpected token"), "", async () => assert.fail("unexpected fetch"));
const responseApi = (result) => createInterviewApi(async () => "test-token", "", async () => Response.json(result));
const invalid = code => e => e instanceof InterviewApiError && e.code === code;

for (const [method, args, verb, path, body] of [
    ["parseJdText", [text], "POST", "/api/v1/jds/parse", text],
    ["getJd", [id], "GET", url, undefined],
    ["updateJd", [id, { companyName: "Example Co", workMode: null }], "PATCH", url, { companyName: "Example Co" }]
]) {
    test(`${method} uses authenticated, single-attempt ${verb}`, async () => {
        let calls = 0, tokens = 0;
        const signal = new AbortController().signal;
        const api = createInterviewApi(async () => { tokens++; return "test-token"; }, "https://java.example.invalid/", async (target, init) => {
            calls++;
            assert.equal(target, `https://java.example.invalid${path}`);
            assert.equal(init.method, verb);
            assert.equal(init.headers.get("Authorization"), "Bearer test-token");
            assert.equal(init.headers.get("Accept"), "application/json");
            assert.equal(init.headers.get("Content-Type"), body === undefined ? null : "application/json");
            assert.equal(init.credentials, "omit");
            assert.equal(init.cache, "no-store");
            assert.equal(init.redirect, "error");
            assert.equal(init.signal, signal);
            assert.equal(init.body, body === undefined ? undefined : JSON.stringify(body));
            return Response.json(dto);
        });
        assert.deepEqual(await api[method](...args, signal), dto);
        assert.equal(calls, 1); assert.equal(tokens, 1);
    });
}
for (const file of [pdf(), docx(), new File(["fixture"], "job.pdf"), new File(["fixture"], "job.docx", { type: "application/octet-stream" })]) {
    test(`multipart ${file.name} (${file.type || "unknown MIME"})`, async () => {
        let calls = 0;
        const signal = new AbortController().signal;
        const api = createInterviewApi(async () => "token", "", async (target, init) => {
            calls++;
            assert.equal(target, "/api/v1/jds/parse"); assert.equal(init.method, "POST");
            assert.equal(init.headers.get("Authorization"), "Bearer token");
            assert.equal(init.headers.get("Content-Type"), null);
            assert.equal(init.credentials, "omit"); assert.equal(init.signal, signal);
            assert.ok(init.body instanceof FormData);
            assert.deepEqual([...init.body.keys()], ["file"]);
            const part = init.body.get("file");
            assert.equal(part.name, file.name); assert.equal(part.size, file.size);
            assert.equal(await part.text(), await file.text());
            // Exercise browser-compatible Request serialization, including generated boundary.
            const request = new Request("https://java.example.invalid/api/v1/jds/parse", init);
            assert.match(request.headers.get("Content-Type"), /^multipart\/form-data; boundary=/);
            const decoded = await request.formData();
            assert.equal(await decoded.get("file").text(), await file.text());
            return Response.json(dto);
        });
        assert.deepEqual(await api.parseJdFile(file, signal), dto);
        assert.equal(calls, 1);
    });
}
for (const input of ["", " \n\t", "x".repeat(20001), null, 123]) {
    test(`reject invalid text (${typeof input}, length ${input?.length ?? "n/a"})`, () => {
        assert.throws(() => never().parseJdText({ jobDescriptionText: input }), invalid("INVALID_REQUEST"));
    });
}
test("accept exactly 20,000 characters without changing original text", async () => {
    const original = " " + "x".repeat(19998) + " ";
    const api = createInterviewApi(async () => "token", "", async (_url, init) => {
        assert.equal(JSON.parse(init.body).jobDescriptionText, original);
        return Response.json(dto);
    });
    await api.parseJdText({ jobDescriptionText: original });
});
for (const [file, code] of [
    [new File([], "job.pdf", { type: "application/pdf" }), "INVALID_FILE"],
    [new File([new Uint8Array(5 * 1024 * 1024 + 1)], "job.pdf"), "FILE_SIZE_EXCEEDED"],
    [new File(["a"], "job.doc", { type: "application/msword" }), "UNSUPPORTED_FILE_TYPE"],
    [new File(["a"], "job.pdf", { type: "image/png" }), "UNSUPPORTED_FILE_TYPE"],
    [new Blob(["a"]), "INVALID_FILE"]
]) test(`reject file ${file.name ?? "non-File"}: ${code}`, () => assert.throws(() => never().parseJdFile(file), invalid(code)));
test("accept exactly 5 MiB", async () => {
    const file = new File([new Uint8Array(5 * 1024 * 1024)], "job.pdf");
    const api = createInterviewApi(async () => "token", "", async (_url, init) => {
        assert.equal(init.body.get("file").size, 5 * 1024 * 1024); return Response.json(dto);
    });
    await api.parseJdFile(file);
});
for (const payload of [{}, {companyName:null}, {companyName:"  "}, {companyName:"x".repeat(201)}, {seniorityLevel:"x".repeat(101)}, {yearsOfExperience:5}, {candidateProvidedFields:[]}, {suggestedSkills:["Java"]}, {jdId:id}, null]) {
    test(`reject invalid PATCH: ${payload === null ? "null" : Object.keys(payload).join(",") || "empty"}`, () => assert.throws(() => never().updateJd(id,payload), invalid("INVALID_REQUEST")));
}
test("PATCH trims values, omits null and undefined, and permits all six fields at limits", async () => {
    const patch = {jobTitle:"x".repeat(200),companyName:" Example Co ",seniorityLevel:"x".repeat(100),yearsOfExperience:"x".repeat(100),workLocation:"x".repeat(200),workMode:"x".repeat(100)};
    const api = createInterviewApi(async () => "token", "", async (_url, init) => { assert.deepEqual(JSON.parse(init.body), {...patch, companyName:"Example Co"}); return Response.json(dto); });
    await api.updateJd(id,patch);
});
test("PATCH does not send an undefined optional field", async () => {
    const api = createInterviewApi(async () => "token", "", async (_url, init) => { assert.deepEqual(JSON.parse(init.body), {workMode:"Hybrid"}); return Response.json(dto); });
    await api.updateJd(id,{companyName:undefined,workMode:"Hybrid"});
});
for (const op of ["getJd","updateJd"]) test(`${op} rejects invalid identifier before authentication`, () => assert.throws(() => never()[op]("../private",{companyName:"Example"}), invalid("INVALID_REQUEST")));
for (const result of [ {...dto,jdId:"invalid"}, {...dto,jobTitle:42}, {...dto,workMode:undefined}, {...dto,suggestedSkills:[]}, {...dto,suggestedSkills:[" "]}, {...dto,alsoConsider:null}, {...dto,alsoConsider:[42]}, {...dto,companyName:[]}, [] ]) {
    test(`reject malformed JD response: ${JSON.stringify(result).slice(0,60)}`, async () => await assert.rejects(responseApi(result).parseJdText(text),invalid("INVALID_RESPONSE")));
}
for (const op of ["getJd","updateJd"]) test(`${op} rejects mismatched response ID`,async () => await assert.rejects(responseApi({...dto,jdId:otherId})[op](...(op === "getJd" ? [id] : [id,{companyName:"Example"}])),invalid("INVALID_RESPONSE")));
test("preserve nullable and populated text exactly, project away internal metadata",async () => {
    const expected = {...dto, jobTitle:"  ", workMode:" Hybrid ", suggestedSkills:[" Java ","Java"]};
    const actual = await responseApi({...expected,candidateId:otherId,usage:{tokens:99},candidateProvidedFields:["WORK_MODE"]}).parseJdText(text);
    assert.deepEqual(actual,expected);
});
for (const [status,code] of [[400,"INVALID_FILE"],[404,"JD_NOT_FOUND"],[409,"JD_UPDATE_CONFLICT"],[413,"FILE_SIZE_EXCEEDED"],[415,"UNSUPPORTED_FILE_TYPE"],[500,"PERSISTENCE_FAILED"],[502,"HTTP_ERROR"],[502,"INVALID_RESPONSE"],[503,"CONNECTION_FAILED"],[503,"SERVICE_UNAVAILABLE"],[401,"REQUEST_FAILED"],[403,"ACCESS_DENIED"]]) {
    test(`JD error ${status} ${code} is sanitized and not retried`, async () => {
        let calls=0;
        const api=createInterviewApi(async()=>"token","",async()=>{calls++;return Response.json({code,message:"private JD content"},{status});});
        await assert.rejects(api.updateJd(id,{companyName:"Example"}),e=>e instanceof InterviewApiError && e.code===code && e.status===status && !e.message.includes("private"));
        assert.equal(calls,1);
    });
}
test("JD network failure is not retried",async()=>{let calls=0;const api=createInterviewApi(async()=>"token","",async()=>{calls++;throw new Error("private file");});await assert.rejects(api.parseJdFile(pdf()),e=>invalid("NETWORK_ERROR")(e)&&!e.message.includes("private"));assert.equal(calls,1);});
test("JD authentication failure prevents upload",async()=>{const api=createInterviewApi(async()=>{throw new Error("private token");},"",async()=>assert.fail("unexpected fetch"));await assert.rejects(api.parseJdFile(pdf()),invalid("ACCESS_TOKEN_UNAVAILABLE"));});
test("pre-aborted JD request does not obtain credentials",async()=>{const controller=new AbortController();controller.abort();await assert.rejects(never().parseJdText(text,controller.signal),{name:"AbortError"});});
test("cancellation during token acquisition prevents JD PATCH",async()=>{const controller=new AbortController();const api=createInterviewApi(async()=>{controller.abort();return "token";},"",async()=>assert.fail("unexpected fetch"));await assert.rejects(api.updateJd(id,{companyName:"Example"},controller.signal),{name:"AbortError"});});
test("cancellation during response parsing prevents returning stale JD",async()=>{const controller=new AbortController();const api=createInterviewApi(async()=>"token","",async()=>({ok:true,status:200,json:async()=>{controller.abort();return dto;}}));await assert.rejects(api.getJd(id,controller.signal),{name:"AbortError"});});

for (const badId of ['12345678-1234-4321-8765-123456789abc',id.toUpperCase(),id+'\n']) {
    test(`reject noncanonical JD ID ${JSON.stringify(badId)}`,()=>assert.throws(()=>never().getJd(badId),invalid('INVALID_REQUEST')));
    test(`reject noncanonical JD response ${JSON.stringify(badId)}`,async()=>await assert.rejects(responseApi({...dto,jdId:badId}).parseJdText(text),invalid('INVALID_RESPONSE')));
}
