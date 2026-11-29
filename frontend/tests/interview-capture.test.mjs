import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";
const require = createRequire(import.meta.url);
const { InterviewCapture, recordingContentType, selectFormat, deviceConstraints, MAX_AUDIO_BYTES, MAX_VIDEO_BYTES, CHUNK_INTERVAL_MS } = require(process.env.CAPTURE_COMPILED);
class Track extends EventTarget {
    readyState = "live";
    constructor(kind) { super(); this.kind = kind; }
    stop() { this.readyState = "ended"; }
    clone() { return new Track(this.kind); }
    disconnect() { this.stop(); this.dispatchEvent(new Event("ended")); }
}
class Stream {
    constructor(tracks) { this.tracks = tracks; }
    getTracks() { return this.tracks; }
    getAudioTracks() { return this.tracks.filter(t => t.kind === "audio"); }
    getVideoTracks() { return this.tracks.filter(t => t.kind === "video"); }
}
class Recorder {
    state = "inactive";
    constructor(stream, options) { this.stream = stream; this.options = options; this.mimeType = options.mimeType; }
    start(interval) { this.interval = interval; this.state = "recording"; }
    stop() { this.state = "inactive"; }
    data(text, mime = this.mimeType) { this.ondataavailable?.({data:new Blob([text],{type:mime})}); }
    stopped() { this.state = "inactive"; this.onstop?.(); }
}
function setup(overrides = {}) {
    const mic = new Track("audio"), cam = new Track("video"), source = new Stream([mic,cam]), recorders = [], updates = [];
    let acquisitions = 0;
    const env = { acquire: async () => { acquisitions++; return source; }, supports: () => true, stream: tracks => new Stream(tracks), recorder: (stream, opts) => { const r = new Recorder(stream,opts); recorders.push(r); return r; }, now: () => 1000, ...overrides };
    const capture = new InterviewCapture(value => updates.push(value), env);
    return {capture, mic, cam, source, recorders, updates, acquisitions: () => acquisitions};
}
async function started(overrides) { const s = setup(overrides); await s.capture.start("mic", "cam"); return s; }
for (const [type,mime,expected] of [["AUDIO","audio/webm;codecs=opus","audio/webm"],["AUDIO","audio/mp4","audio/mp4"],["AUDIO","AUDIO/OGG;codecs=opus","audio/ogg"],["VIDEO","video/webm;codecs=vp8,opus","video/webm"],["VIDEO","video/mp4","video/mp4"],["VIDEO","audio/webm",null],["AUDIO","video/webm",null],["AUDIO","audio/wav",null]]) test(`normalize ${type} ${mime}`,()=>assert.equal(recordingContentType(type,mime),expected));
test("prefers WebM",()=>assert.equal(selectFormat("VIDEO",()=>true),"video/webm;codecs=vp8,opus"));
test("MP4 fallback",()=>assert.equal(selectFormat("AUDIO",m=>m==="audio/mp4"),"audio/mp4"));
test("unsupported formats rejected",()=>assert.throws(()=>selectFormat("AUDIO",()=>false)));
test("exact devices and echo cancellation",()=>{ const c=deviceConstraints("mic","cam"); assert.deepEqual(c.audio.deviceId,{exact:"mic"}); assert.deepEqual(c.video.deviceId,{exact:"cam"}); assert.equal(c.audio.echoCancellation,true); });
test("default devices not forced",()=>{ const c=deviceConstraints(null,null); assert.equal(c.audio.deviceId,undefined); assert.equal(c.video.deviceId,undefined); });
test("limits match backend defaults",()=>{assert.equal(MAX_AUDIO_BYTES,52428800);assert.equal(MAX_VIDEO_BYTES,524288000);});
test("one acquisition two recorders and shared track",async()=>{const s=await started();try{assert.equal(s.acquisitions(),1);assert.equal(s.capture.state.phase,"recording");assert.equal(s.recorders.length,2);assert.deepEqual(s.recorders[0].stream.getTracks(),[s.mic]);assert.deepEqual(s.recorders[1].stream.getTracks(),[s.cam,s.mic]);assert.equal(s.recorders[0].interval,CHUNK_INTERVAL_MS);}finally{s.capture.dispose();}});
test("speech clone stops independently",async()=>{const s=await started();try{const clone=s.capture.cloneMicrophone().getAudioTracks()[0];assert.notEqual(clone,s.mic);clone.stop();assert.equal(s.mic.readyState,"live");}finally{s.capture.dispose();}});
test("speech unavailable before capture",()=>assert.throws(()=>setup().capture.cloneMicrophone()));
test("duplicate start does not reacquire",async()=>{const s=await started();try{await s.capture.start(null,null);assert.equal(s.acquisitions(),1);}finally{s.capture.dispose();}});
for (const reason of ["answered","terminated"]) test(`finalize both recordings on ${reason}`,async()=>{const s=await started();try{const [a,v]=s.recorders;a.data("a");v.data("v");s.capture.stop(reason);a.data("b");a.stopped();assert.equal(s.capture.state.phase,"stopping");assert.equal(s.capture.completed,null);v.data("w");v.stopped();assert.equal(s.capture.state.phase,"ready");assert.equal(s.capture.completed.reason,reason);assert.equal(await s.capture.completed.audio.blob.text(),"ab");assert.equal(await s.capture.completed.video.blob.text(),"vw");assert.equal(s.capture.completed.audio.contentType,"audio/webm");assert.equal(s.mic.readyState,"ended");assert.equal(s.cam.readyState,"ended");}finally{s.capture.dispose();}});
test("empty recording rejected",async()=>{const s=await started();try{s.recorders[0].data("a");s.capture.stop("answered");s.recorders.forEach(r=>r.stopped());assert.equal(s.capture.state.phase,"failed");assert.equal(s.capture.completed,null);}finally{s.capture.dispose();}});
test("manual interruption discards",async()=>{const s=await started();s.recorders[0].data("a");s.capture.interrupt();assert.equal(s.capture.state.phase,"failed");assert.equal(s.capture.completed,null);assert.equal(s.mic.readyState,"ended");});
test("unexpected stop discards",async()=>{const s=await started();s.recorders[0].stopped();assert.equal(s.capture.state.phase,"failed");assert.equal(s.cam.readyState,"ended");});
test("recorder error releases both devices",async()=>{const s=await started();s.recorders[1].onerror();assert.equal(s.capture.state.phase,"failed");assert.equal(s.mic.readyState,"ended");assert.equal(s.cam.readyState,"ended");});
test("device disconnect fails closed",async()=>{const s=await started();s.cam.disconnect();assert.equal(s.capture.state.phase,"failed");assert.equal(s.mic.readyState,"ended");});
test("audio size limit fails without large allocation",async()=>{const s=await started();s.recorders[0].ondataavailable({data:{size:MAX_AUDIO_BYTES+1,type:"audio/webm"}});assert.equal(s.capture.state.phase,"failed");assert.equal(s.capture.completed,null);});
test("video size limit fails without large allocation",async()=>{const s=await started();s.recorders[1].ondataavailable({data:{size:MAX_VIDEO_BYTES+1,type:"video/webm"}});assert.equal(s.capture.state.phase,"failed");});
test("unexpected chunk MIME rejected",async()=>{const s=await started();s.recorders[0].data("a","audio/wav");assert.equal(s.capture.state.phase,"failed");});
test("empty chunk ignored",async()=>{const s=await started();try{s.recorders[0].data("");assert.equal(s.capture.state.audioBytes,0);assert.equal(s.capture.state.phase,"recording");}finally{s.capture.dispose();}});
test("permission failure reported without raw error",async()=>{const s=await started({acquire:async()=>{throw new Error("sensitive device name");}});assert.equal(s.capture.state.phase,"failed");assert.ok(!s.capture.state.error.includes("sensitive"));});
test("late permission stream released after cancellation",async()=>{let resolve;const s=setup({acquire:()=>new Promise(r=>resolve=r)});const pending=s.capture.start(null,null);s.capture.cancelAcquisition();resolve(s.source);await pending;assert.equal(s.capture.state.phase,"idle");assert.equal(s.mic.readyState,"ended");assert.equal(s.recorders.length,0);});
test("late permission stream released after dispose",async()=>{let resolve;const s=setup({acquire:()=>new Promise(r=>resolve=r)});const pending=s.capture.start(null,null);s.capture.dispose();resolve(s.source);await pending;assert.equal(s.cam.readyState,"ended");assert.equal(s.capture.state.phase,"idle");});
test("start failure releases devices",async()=>{const s=await started({recorder:()=>{throw new Error("failed");}});assert.equal(s.capture.state.phase,"failed");assert.equal(s.mic.readyState,"ended");});
test("no supported formats does not acquire",async()=>{const s=await started({supports:()=>false});assert.equal(s.capture.state.phase,"failed");assert.equal(s.acquisitions(),0);});
test("dispose drops finalized blobs",async()=>{const s=await started();s.recorders.forEach(r=>r.data("x"));s.capture.stop("answered");s.recorders.forEach(r=>r.stopped());assert.ok(s.capture.completed);s.capture.dispose();assert.equal(s.capture.completed,null);});
test("cannot restart after interruption",async()=>{const s=await started();s.capture.interrupt();await s.capture.start(null,null);assert.equal(s.acquisitions(),1);});
test("stop is idempotent while finalizing",async()=>{const s=await started();try{s.recorders.forEach(r=>r.data("x"));s.capture.stop("answered");s.capture.stop("terminated");s.recorders.forEach(r=>r.stopped());assert.equal(s.capture.completed.reason,"answered");}finally{s.capture.dispose();}});

test("interrupt also stops outstanding speech clone",async()=>{const s=await started();const clone=s.capture.cloneMicrophone().getAudioTracks()[0];s.capture.interrupt();assert.equal(clone.readyState,"ended");assert.equal(s.mic.readyState,"ended");});
test("release uploaded recording data after verification",async()=>{const s=await started();s.recorders.forEach(r=>r.data("x"));s.capture.stop("answered");s.recorders.forEach(r=>r.stopped());assert.ok(s.capture.completed);s.capture.releaseUploaded();assert.equal(s.capture.completed,null);assert.equal(s.capture.state.phase,"uploaded");await s.capture.start(null,null);assert.equal(s.acquisitions(),1);});
test("release operation does not interrupt active recording",async()=>{const s=await started();try{s.capture.releaseUploaded();assert.equal(s.capture.state.phase,"recording");assert.equal(s.mic.readyState,"live");}finally{s.capture.dispose();}});
