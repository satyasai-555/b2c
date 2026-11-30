import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { readSessionId, verifiedSession, startAction, canStart, verifiedStart, sessionUrl, questionCountLabel } = require(process.env.INTERVIEW_READY_COMPILED);
const id = 'a23456781234432187651234';
const cv = '223456781234432187651234';
const qid = '323456781234432187651234';
const token = '42345678-1234-4321-8765-123456789abc';
const session = {interviewSessionId:id, cvId:cv, jdId:null, interviewType:'ROLE_BASED', targetRole:'Java Developer', minExperience:3, maxExperience:5, selectedSkills:['Java'], status:'CONFIGURED', totalQuestions:null, createdAt:'2026-11-29T00:00:00Z', updatedAt:'2026-11-29T00:00:00Z', startedAt:null, completedAt:null, terminatedAt:null, interviewEvaluationStatus:'NOT_STARTED'};
const started = {...session, status:'STARTED', totalQuestions:3, startedAt:'2026-11-29T00:01:00Z'};
const firstQuestion = {questionId:qid, sequenceNumber:1, category:'TECHNICAL_SKILL', question:'Explain dependency injection.', skills:['Java'], followUp:false, answerToken:token};
test('read a valid URL identifier',()=>assert.equal(readSessionId(`?interviewSessionId=${id}`),id));
for(const search of ['', '?interviewSessionId=bad', `?interviewSessionId=${id}&interviewSessionId=${id}`]) test(`reject malformed or ambiguous session URL: ${search || 'empty'}`,()=>assert.equal(readSessionId(search),null));
test('verify configured role session',()=>assert.equal(verifiedSession(session,id),session));
test('verify JD session without target role',()=>{const s={...session,interviewType:'JD_BASED',jdId:qid,targetRole:null};assert.equal(verifiedSession(s,id),s);});
for(const [label,override] of Object.entries({'unrelated session':{interviewSessionId:cv},'unknown status':{status:'OTHER'},'empty skills':{selectedSkills:[]},'invalid count':{totalQuestions:0},'missing role':{targetRole:null},'missing JD':{interviewType:'JD_BASED',targetRole:null}})) test(`reject ${label}`,()=>assert.throws(()=>verifiedSession({...session,...override},id)));
for(const [status,action] of Object.entries({CONFIGURED:'Start Interview',STARTING:'Recover Start',STARTED:'Recover Start',START_FAILED:null,IN_PROGRESS:null,COMPLETED:null,TERMINATED:null})) test(`explicit start eligibility: ${status}`,()=>assert.equal(startAction(status),action));
test('start only when both devices are ready',()=>{assert.equal(canStart('CONFIGURED',true,true,false,false),true);assert.equal(canStart('CONFIGURED',false,true,false,false),false);assert.equal(canStart('CONFIGURED',true,false,false,false),false);});
test('block pending request or unresolved failure',()=>{assert.equal(canStart('CONFIGURED',true,true,true,false),false);assert.equal(canStart('CONFIGURED',true,true,false,true),false);});
test('verify actual first question and retain answer token',()=>assert.equal(verifiedStart({session:started,firstQuestion},id).firstQuestion.answerToken,token));
for(const [label,override] of Object.entries({'blank question':{question:' '},'invalid token':{answerToken:'bad'},'follow-up first question':{followUp:true},'unknown category':{category:'OTHER'},'out of range sequence':{sequenceNumber:4}})) test(`reject ${label}`,()=>assert.throws(()=>verifiedStart({session:started,firstQuestion:{...firstQuestion,...override}},id)));
test('reject response with non-started session',()=>assert.throws(()=>verifiedStart({session,firstQuestion},id)));
test('show actual question count or unknown',()=>{assert.equal(questionCountLabel(null),'Generated at start');assert.equal(questionCountLabel(1),'1 main question');assert.equal(questionCountLabel(3),'3 main questions');});
test('session URL preserves id, rejects invalid values',()=>{assert.equal(sessionUrl(id),`/interview/session?interviewSessionId=${id}`);assert.throws(()=>sessionUrl('bad'));});

test('reject legacy UUID and uppercase ObjectId in session route',()=>{
    assert.equal(readSessionId(`?interviewSessionId=${token}`),null);
    assert.equal(readSessionId(`?interviewSessionId=${id.toUpperCase()}`),null);
});
test('reject UUID CV reference in session response',()=>assert.throws(()=>verifiedSession({...session,cvId:token},id)));
test('reject UUID question and ObjectId answer token in start response',()=>{
    assert.throws(()=>verifiedStart({session:started,firstQuestion:{...firstQuestion,questionId:token}},id));
    assert.throws(()=>verifiedStart({session:started,firstQuestion:{...firstQuestion,answerToken:qid}},id));
});
