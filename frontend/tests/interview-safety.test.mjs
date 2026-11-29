import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
const require = createRequire(import.meta.url);
const { acquireSessionLease, executionNavigationRisk, permitNavigation } = require(process.env.INTERVIEW_SAFETY_COMPILED);
const id = "b13e50d9-721a-4c04-bde9-37a0c468ab11";
const tick = () => new Promise(resolve => setImmediate(resolve));
function mockLocks() {
    const occupied = new Set(), requests = [];
    return { occupied, requests, async request(name, options, callback) {
            requests.push({name, options});
            if (occupied.has(name)) return callback(null);
            occupied.add(name);
            try { return await callback({ name, mode: "exclusive" }); }
            finally { occupied.delete(name); }
        } };
}
test("lease is exclusive, normalized and nonqueued", async () => {
    const locks = mockLocks(), states = [], otherStates = [];
    const first = acquireSessionLease(locks,id.toUpperCase(),s=>states.push(s));
    const second = acquireSessionLease(locks,id,s=>otherStates.push(s));
    assert.deepEqual(states,["checking","held"]); assert.deepEqual(otherStates,["checking","busy"]);
    assert.equal(first.held(),true); assert.equal(second.held(),false);
    assert.deepEqual(locks.requests[0],{name:`welhire:interview:${id}`,options:{mode:"exclusive",ifAvailable:true}});
    await second.release(); await first.release(); assert.equal(first.held(),false); assert.equal(locks.occupied.size,0);
});
test("explicit acquisition after release succeeds", async () => {
    const locks=mockLocks(); const first=acquireSessionLease(locks,id,()=>{}); await first.release();
    const next=acquireSessionLease(locks,id,()=>{}); assert.equal(next.held(),true); await next.release();
});
test("different session locks are independent", async () => {
    const locks=mockLocks(); const a=acquireSessionLease(locks,id,()=>{}); const b=acquireSessionLease(locks,"d13e50d9-721a-4c04-bde9-37a0c468ab22",()=>{});
    assert.ok(a.held()&&b.held()); await Promise.all([a.release(),b.release()]);
});
test("unsupported browser fails closed", async () => {
    const states=[]; const lease=acquireSessionLease(undefined,id,s=>states.push(s));
    assert.deepEqual(states,["unavailable"]); assert.equal(lease.held(),false); await lease.release();
});
test("lock request rejection fails closed", async () => {
    const states=[]; const lease=acquireSessionLease({request:()=>Promise.reject(new Error("denied"))},id,s=>states.push(s));
    await tick(); assert.deepEqual(states,["checking","unavailable"]); assert.equal(lease.held(),false); await lease.release();
});
test("synchronous lock failure fails closed", async () => {
    const states=[]; const lease=acquireSessionLease({request(){throw new Error("denied");}},id,s=>states.push(s));
    assert.deepEqual(states,["checking","unavailable"]); await lease.release();
});
test("late acquisition after cleanup never grants control", async () => {
    let grant; const states=[]; const lease=acquireSessionLease({request:(_n,_o,cb)=>new Promise(resolve=>{grant=()=>resolve(cb({}));})},id,s=>states.push(s));
    const release=lease.release(); grant(); await release; assert.deepEqual(states,["checking"]); assert.equal(lease.held(),false);
});
test("release is idempotent", async () => {
    const locks=mockLocks(); const lease=acquireSessionLease(locks,id,()=>{}); await Promise.all([lease.release(),lease.release()]); assert.equal(locks.occupied.size,0);
});
const idle={active:false,requestPending:false,unresolved:false,speechBusy:false,uploadBusy:false,phase:"idle"};
for (const key of ["active","requestPending","unresolved","speechBusy","uploadBusy"]) test(`navigation warns for ${key}`,()=>assert.equal(executionNavigationRisk({...idle,[key]:true}),true));
for (const phase of ["acquiring","recording","stopping","ready"]) test(`navigation warns for ${phase}`,()=>assert.equal(executionNavigationRisk({...idle,phase}),true));
for (const phase of ["idle","uploaded","failed"]) test(`no warning for settled ${phase} without other risks`,()=>assert.equal(executionNavigationRisk({...idle,phase}),false));
const url=`/interview/session?interviewSessionId=${id}`;
test("only exact handoff is permitted",()=>assert.equal(permitNavigation(url,"/interview/session",`?interviewSessionId=${id}`,""),true));
test("different route blocked",()=>assert.equal(permitNavigation(url,"/interview/ready",`?interviewSessionId=${id}`,""),false));
test("different query blocked",()=>assert.equal(permitNavigation(url,"/interview/session","?interviewSessionId=other",""),false));
test("different hash blocked",()=>assert.equal(permitNavigation(url,"/interview/session",`?interviewSessionId=${id}`,"#x"),false));
test("null permit never bypasses",()=>assert.equal(permitNavigation(null,"/interview/session",`?interviewSessionId=${id}`,""),false));
