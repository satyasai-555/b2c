import test from 'node:test';
import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {
    completionReady,
    captureSettled,
    verifiedCompleted,
    completeInterview,
    verifiedEvaluation,
    evaluationAction,
    readEvaluation,
    generateEvaluation,
    evaluationUrl
} = require(process.env.INTERVIEW_COMPLETION_COMPILED);
const id = '123456781234432187651234';
const cv = '223456781234432187651234';
const qid = '323456781234432187651234';
const ts = '2026-11-29T00:01:00Z';
const session = {
    interviewSessionId: id,
    cvId: cv,
    jdId: null,
    interviewType: 'ROLE_BASED',
    targetRole: 'Java Developer',
    minExperience: 3,
    maxExperience: 5,
    selectedSkills: ['Java'],
    status: 'IN_PROGRESS',
    totalQuestions: 1,
    createdAt: ts,
    updatedAt: ts,
    startedAt: ts,
    completedAt: null,
    terminatedAt: null,
    interviewEvaluationStatus: 'NOT_STARTED'
};
const done = {...session, status: 'COMPLETED', completedAt: ts};
const progress = {
    interviewSessionId: id,
    status: 'IN_PROGRESS',
    totalQuestions: 1,
    answeredQuestions: 1,
    allQuestionsAnswered: true,
    currentQuestion: null,
    nextQuestionDecisionPending: false
};
const snap = {session, progress};
const report = {
    evaluatedAt: ts,
    interviewPerformance: {overallScore: 65, performanceLevel: 'Average'},
    summary: {verdict: 'Practice.'},
    performanceAtAGlance: {overallInterview: {score: 65}, domainKnowledge: {score: 70}},
    hardSkills: {totalScore: 90, skills: [{skill: 'Java', score: 85, level: 'Advanced'}]},
    softSkills: {totalScore: 0, skills: []},
    behavioralSkills: {totalScore: 0, skills: []},
    whatsWorking: [{title: 'Knowledge', description: 'Good.'}],
    whatToImprove: [],
    questionByQuestionReview: {
        totalQuestionsAnalyzed: 1,
        questions: [{
            questionId: qid,
            category: 'TECHNICAL_SKILL',
            skills: ['Java'],
            question: 'Explain Java.',
            answerText: 'My answer.',
            score: 70,
            benchmarkIdealAnswer: null,
            keyCriterionChecklistMapped: null,
            commonMistake: null,
            conceptsMissed: null
        }]
    }
};
const state = (status = 'NOT_STARTED', lifecycle = 'COMPLETED') => ({
    session: {
        ...done,
        status: lifecycle,
        interviewEvaluationStatus: status
    }, report: status === 'COMPLETED' ? structuredClone(report) : null
});
const api = () => {
    const calls = [];
    return {
        calls, completeSession: async (...args) => {
            calls.push(['complete', ...args]);
            return done;
        }, getEvaluation: async (...args) => {
            calls.push(['get', ...args]);
            return state();
        }, generateEvaluation: async (...args) => {
            calls.push(['post', ...args]);
            return state('COMPLETED');
        }
    };
};
test('authoritative terminal progress enables completion', () => assert.equal(completionReady(snap), true));
for (const [name, p] of Object.entries({
    missing: null,
    pending: {...progress, nextQuestionDecisionPending: true},
    incomplete: {...progress, answeredQuestions: 0},
    flagFalse: {...progress, allQuestionsAnswered: false},
    question: {...progress, currentQuestion: {}},
    wrongId: {...progress, interviewSessionId: cv},
    wrongStatus: {...progress, status: 'STARTED'},
    wrongCount: {...progress, totalQuestions: 2}
})) test(`block completion: ${name}`, () => assert.equal(completionReady({...snap, progress: p}), false));
test('terminal session cannot be completed through stale progress', () => assert.equal(completionReady({
    ...snap,
    session: done
}), false));
test('capture still acquiring, recording or stopping blocks completion', () => {
    for (const phase of ['acquiring', 'recording', 'stopping']) assert.equal(captureSettled(phase), false);
});
test('settled capture can proceed with explicit missing-recording warning in UI', () => {
    for (const phase of ['idle', 'failed', 'ready', 'uploaded']) assert.equal(captureSettled(phase), true);
});
test('single complete call, no evaluation invocation', async () => {
    const a = api();
    const signal = new AbortController().signal;
    assert.deepEqual(await completeInterview(a, snap, signal), {session: done, progress: null});
    assert.deepEqual(a.calls, [['complete', id, signal]]);
});
test('invalid completion never invokes Java', async () => {
    const a = api();
    await assert.rejects(completeInterview(a, {...snap, progress: null}));
    assert.equal(a.calls.length, 0);
});
test('cancelled completion never invokes Java', async () => {
    const a = api();
    const c = new AbortController();
    c.abort();
    await assert.rejects(completeInterview(a, snap, c.signal));
    assert.equal(a.calls.length, 0);
});
test('no automatic retry on completion failure', async () => {
    let count = 0;
    await assert.rejects(completeInterview({
        completeSession: async () => {
            count++;
            throw Error('network');
        }
    }, snap));
    assert.equal(count, 1);
});
for (const [name, s] of Object.entries({
    wrongId: {...done, interviewSessionId: cv},
    wrongStatus: {...done, status: 'TERMINATED'},
    noDate: {...done, completedAt: null},
    badDate: {...done, completedAt: 'invalid'},
    noStart: {...done, startedAt: null}
})) test(`reject completion response: ${name}`, () => assert.throws(() => verifiedCompleted(s, id)));
for (const status of ['NOT_STARTED', 'PROCESSING', 'FAILED', 'COMPLETED']) test(`valid evaluation state ${status}`, () => {
    const v = state(status);
    assert.equal(verifiedEvaluation(v, id), v);
});
test('noncompleted interview allows GET status only', () => {
    const v = state('NOT_STARTED', 'TERMINATED');
    assert.equal(verifiedEvaluation(v, id), v);
    assert.equal(evaluationAction(v), null);
});
for (const [status, label] of [['NOT_STARTED', 'Generate evaluation'], ['PROCESSING', 'Recover persisted evaluation'], ['FAILED', 'Retry evaluation'], ['COMPLETED', null]]) test(`explicit action: ${status}`, () => assert.equal(evaluationAction(state(status)), label));
for (const [name, modify] of Object.entries({
    wrongSession: v => v.session.interviewSessionId = cv,
    invalidLifecycle: v => v.session.status = 'TERMINATED',
    missingReport: v => v.report = null,
    badDate: v => v.report.evaluatedAt = 'bad',
    badOverall: v => v.report.interviewPerformance.overallScore = 101,
    blankVerdict: v => v.report.summary.verdict = ' ',
    missingDomain: v => delete v.report.performanceAtAGlance.domainKnowledge,
    negativeSkill: v => v.report.hardSkills.skills[0].score = -1,
    missingSkills: v => v.report.softSkills.skills = null,
    invalidFeedback: v => v.report.whatsWorking = [null],
    invalidCount: v => v.report.questionByQuestionReview.totalQuestionsAnalyzed = 2,
    wrongCoverage: v => v.session.totalQuestions = 2,
    invalidQuestionId: v => v.report.questionByQuestionReview.questions[0].questionId = 'bad',
    badCategory: v => v.report.questionByQuestionReview.questions[0].category = 'OTHER',
    nullAnswer: v =>
        v.report.questionByQuestionReview.questions[0].answerText = null,

    missingAnswer: v =>
        delete v.report.questionByQuestionReview.questions[0].answerText,

    invalidAnswerType: v =>
        v.report.questionByQuestionReview.questions[0].answerText = 123,
    badOptional: v => v.report.questionByQuestionReview.questions[0].conceptsMissed = [1],
    duplicateQuestions: v => {
        v.session.totalQuestions = 2;
        v.report.questionByQuestionReview.totalQuestionsAnalyzed = 2;
        v.report.questionByQuestionReview.questions.push({...v.report.questionByQuestionReview.questions[0]});
    }
})) test(`reject report: ${name}`, () => {
    const v = state('COMPLETED');
    modify(v);
    assert.throws(() => verifiedEvaluation(v, id));
});
test('reject report before evaluation completed', () => {
    const v = state('PROCESSING');
    v.report = report;
    assert.throws(() => verifiedEvaluation(v, id));
});
test('optional detailed review fields may be omitted', () => {
    const v = state('COMPLETED');
    delete v.report.questionByQuestionReview.questions[0].commonMistake;
    assert.equal(verifiedEvaluation(v, id), v);
});
test('read evaluation is GET only', async () => {
    const a = api();
    const signal = new AbortController().signal;
    await readEvaluation(a, id, signal);
    assert.deepEqual(a.calls, [['get', id, signal]]);
});
for (const status of ['NOT_STARTED', 'FAILED', 'PROCESSING']) test(`one explicit POST for ${status}`, async () => {
    const a = api();
    const signal = new AbortController().signal;
    const v = await generateEvaluation(a, state(status), id, signal);
    assert.equal(v.session.interviewEvaluationStatus, 'COMPLETED');
    assert.deepEqual(a.calls, [['post', id, signal]]);
});
test('never POST for completed evaluation or terminated interview', async () => {
    const a = api();
    await assert.rejects(generateEvaluation(a, state('COMPLETED'), id));
    await assert.rejects(generateEvaluation(a, state('NOT_STARTED', 'TERMINATED'), id));
    assert.equal(a.calls.length, 0);
});
test('POST failure never automatically retries or GETs', async () => {
    const a = api();
    a.generateEvaluation = async () => {
        a.calls.push(['post']);
        throw Error('network');
    };
    await assert.rejects(generateEvaluation(a, state(), id));
    assert.deepEqual(a.calls, [['post']]);
});
test('POST must return completed report', async () => {
    const a = api();
    a.generateEvaluation = async () => state('PROCESSING');
    await assert.rejects(generateEvaluation(a, state(), id));
});
test('pre-cancelled evaluation never calls API', async () => {
    const a = api();
    const c = new AbortController();
    c.abort();
    await assert.rejects(readEvaluation(a, id, c.signal));
    await assert.rejects(generateEvaluation(a, state(), id, c.signal));
    assert.equal(a.calls.length, 0);
});
test('evaluation route validates ObjectId', () => {
    assert.equal(evaluationUrl(id), `/interview/evaluation?interviewSessionId=${id}`);
    assert.throws(() => evaluationUrl('bad'));
});

test('legacy UUID cannot identify a question in a completed report', () => {
    const v = state('COMPLETED');
    v.report.questionByQuestionReview.questions[0].questionId = '12345678-1234-4321-8765-123456789abc';
    assert.throws(() => verifiedEvaluation(v, id));
});
test('evaluation report accepts empty answer', () => {
    const v = state('COMPLETED');

    const question =
        v.report.questionByQuestionReview.questions[0];

    question.answerText = '';
    question.score = 0;

    assert.equal(verifiedEvaluation(v, id), v);
    assert.equal(question.answerText, '');
    assert.equal(question.score, 0);
});

test('evaluation report accepts whitespace-only answer', () => {
    const v = state('COMPLETED');

    const question =
        v.report.questionByQuestionReview.questions[0];

    question.answerText = ' ';

    assert.equal(verifiedEvaluation(v, id), v);
});

test('evaluation includes answered and skipped questions', () => {
    const v = state('COMPLETED');

    v.session.totalQuestions = 2;

    const review = v.report.questionByQuestionReview;

    review.totalQuestionsAnalyzed = 2;

    review.questions.push({
        ...review.questions[0],
        questionId: '723456781234432187651234',
        question: 'Explain Spring Boot.',
        answerText: '',
        score: 0
    });

    assert.equal(verifiedEvaluation(v, id), v);
    assert.equal(review.questions.length, 2);
    assert.equal(review.questions[1].answerText, '');
});

test('evaluation report accepts all answers as empty strings', () => {
    const v = state('COMPLETED');

    v.session.totalQuestions = 2;

    const review = v.report.questionByQuestionReview;

    review.totalQuestionsAnalyzed = 2;

    review.questions[0].answerText = '';
    review.questions[0].score = 0;

    review.questions.push({
        ...review.questions[0],
        questionId: '723456781234432187651234',
        question: 'Explain Spring Boot.'
    });

    assert.equal(verifiedEvaluation(v, id), v);

    assert.ok(
        review.questions.every(
            question => question.answerText === ''
        )
    );
});

test('evaluation cannot omit a submitted unanswered question', () => {
    const v = state('COMPLETED');

    v.session.totalQuestions = 2;

    assert.throws(
        () => verifiedEvaluation(v, id)
    );
});
