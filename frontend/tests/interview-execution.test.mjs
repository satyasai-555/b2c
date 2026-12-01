import test from 'node:test';
import assert from 'node:assert/strict';
import {createRequire} from 'node:module';
import {dirname, join} from 'node:path';

const require = createRequire(import.meta.url);
const path = process.env.INTERVIEW_EXECUTION_COMPILED;
const {
    verifiedProgress,
    buildAnswer,
    sameQuestion,
    submissionResolved,
    verifiedSubmission,
    elapsedLabel,
    loadExecution,
    sendAnswer,
    endExecution,
    canTerminate
} = require(path);
const {
    prepareExecutionHandoff,
    readExecutionHandoff,
    clearExecutionHandoff
} = require(join(dirname(path), 'executionHandoff.js'));
const id = '123456781234432187651234';
const cv = '223456781234432187651234';
const qid = '323456781234432187651234';
const token = '42345678-1234-4321-8765-123456789abc';
const token2 = '52345678-1234-4321-8765-123456789abc';
const token3 = '62345678-1234-4321-8765-123456789abc';
const qid2 = '723456781234432187651234';
const session = {
    interviewSessionId: id,
    cvId: cv,
    jdId: null,
    interviewType: 'ROLE_BASED',
    targetRole: 'Java Developer',
    minExperience: 3,
    maxExperience: 5,
    selectedSkills: ['Java'],
    status: 'STARTED',
    totalQuestions: 2,
    createdAt: '2026-11-29T00:00:00Z',
    updatedAt: '2026-11-29T00:01:00Z',
    startedAt: '2026-11-29T00:01:00Z',
    completedAt: null,
    terminatedAt: null,
    interviewEvaluationStatus: 'NOT_STARTED'
};
const q = {
    questionId: qid,
    sequenceNumber: 1,
    category: 'TECHNICAL_SKILL',
    question: 'Explain dependency injection.',
    skills: ['Java'],
    followUp: false,
    answerToken: token
};
const p = {
    interviewSessionId: id,
    status: 'STARTED',
    totalQuestions: 2,
    answeredQuestions: 0,
    allQuestionsAnswered: false,
    currentQuestion: q,
    nextQuestionDecisionPending: false
};
const f1 = {
    ...p,
    status: 'IN_PROGRESS',
    currentQuestion: {...q, followUp: true, answerToken: token2, question: 'Explain constructor injection.'}
};
const f2 = {...f1, currentQuestion: {...f1.currentQuestion, answerToken: token3, question: 'How would you test it?'}};
const next = {
    ...p,
    status: 'IN_PROGRESS',
    answeredQuestions: 1,
    currentQuestion: {...q, questionId: qid2, sequenceNumber: 2, answerToken: '82345678-1234-4321-8765-123456789abc'}
};
const terminal = {...p, status: 'IN_PROGRESS', answeredQuestions: 2, allQuestionsAnswered: true, currentQuestion: null};
const pending = {...p, status: 'IN_PROGRESS', nextQuestionDecisionPending: true};
const snap = {session, progress: p};
const sent = buildAnswer(p, '  My answer  ');
const makeApi = (overrides = {}) => {
    const calls = [];
    const api = {
        getSession: async (...args) => {
            calls.push(['getSession', ...args]);
            return session;
        }, getCurrentQuestion: async (...args) => {
            calls.push(['getCurrentQuestion', ...args]);
            return p;
        }, submitAnswer: async (...args) => {
            calls.push(['submitAnswer', ...args]);
            return f1;
        }, terminateSession: async (...args) => {
            calls.push(['terminateSession', ...args]);
            return {...session, status: 'TERMINATED'};
        }, ...overrides
    };
    return {api, calls};
};
for (const [name, value] of Object.entries({
    main: p,
    followup: f1,
    secondFollowup: f2,
    nextMain: next,
    terminal,
    pending,
    pendingWithoutQuestion: {...pending, currentQuestion: null}
})) test(`accept ${name} progress`, () => assert.equal(verifiedProgress(value, session), value));
for (const [name, value] of Object.entries({
    wrongSession: {...p, interviewSessionId: cv},
    invalidStatus: {...p, status: 'COMPLETED'},
    wrongTotal: {...p, totalQuestions: 3},
    tooManyAnswers: {...p, answeredQuestions: 3},
    negativeAnswers: {...p, answeredQuestions: -1},
    missingFlag: {...p, allQuestionsAnswered: undefined},
    missingPendingFlag: {...p, nextQuestionDecisionPending: undefined},
    missingQuestion: {...p, currentQuestion: null},
    terminalStillPending: {...terminal, nextQuestionDecisionPending: true},
    terminalStillQuestion: {...terminal, currentQuestion: q},
    terminalWrongCount: {...terminal, answeredQuestions: 1},
    terminalWrongStatus: {...terminal, status: 'STARTED'},
    blankQuestion: {...p, currentQuestion: {...q, question: ' '}},
    badToken: {...p, currentQuestion: {...q, answerToken: 'bad'}},
    badQuestionId: {...p, currentQuestion: {...q, questionId: 'bad'}},
    badSequence: {...p, currentQuestion: {...q, sequenceNumber: 3}},
    badCategory: {...p, currentQuestion: {...q, category: 'OTHER'}},
    badFollowupFlag: {...p, currentQuestion: {...q, followUp: 'false'}},
    badSkills: {...p, currentQuestion: {...q, skills: [null]}}
})) test(`reject ${name}`, () => assert.throws(() => verifiedProgress(value, session)));
test('answer preserves original question id and token', () => assert.deepEqual(sent, {
    questionId: qid,
    answerToken: token,
    answerText: 'My answer'
}));
test('second followup uses same parent id and distinct answer token', () => assert.deepEqual(buildAnswer(f2, 'Answer'), {
    questionId: qid,
    answerToken: token3,
    answerText: 'Answer'
}));
for (const [name, progress, text] of [
    ['null', p, null],
    ['undefined', p, undefined],
    ['non-string', p, 123],
    ['oversized', p, 'x'.repeat(20001)],
    ['pending', pending, 'Answer'],
    ['terminal', terminal, 'Answer'],
    ['missing', null, 'Answer']
]) test(`block ${name} answer`, () =>
    assert.equal(buildAnswer(progress, text), null)
);
test('accept maximum answer length', () => assert.equal(buildAnswer(p, 'x'.repeat(20000)).answerText.length, 20000));
test('token distinguishes followups even with same parent id', () => {
    assert.equal(sameQuestion(q, {...q}), true);
    assert.equal(sameQuestion(f1.currentQuestion, f2.currentQuestion), false);
});
test('only new token or terminal resolves submitted answer', () => {
    assert.equal(submissionResolved(p, sent), false);
    assert.equal(submissionResolved(pending, sent), false);
    assert.equal(submissionResolved(f1, sent), true);
    assert.equal(submissionResolved(terminal, sent), true);
});
test('all main answers counted is insufficient if followup remains', () => {
    const last = {...f1, answeredQuestions: 2};
    assert.ok(buildAnswer(last, 'Answer'));
    assert.equal(last.allQuestionsAnswered, false);
});
test('reject unadvanced successful response', () => assert.throws(() => verifiedSubmission({
    ...p,
    status: 'IN_PROGRESS'
}, session, p, sent)));
test('reject backward progress', () => assert.throws(() => verifiedSubmission(f1, session, next, buildAnswer(next, 'Answer'))));
test('timer uses backend start and clamps negative time', () => {
    assert.equal(elapsedLabel(session.startedAt, Date.parse(session.startedAt) + 65000), '01:05');
    assert.equal(elapsedLabel(session.startedAt, 0), '00:00');
    assert.equal(elapsedLabel(null, 0), 'Unavailable');
});
test('fresh handoff bound to subject and session, then cleared', () => {
    prepareExecutionHandoff('subject', id, {session, firstQuestion: q}, 'mic', 'camera');
    assert.equal(readExecutionHandoff('other', id), null);
    assert.equal(readExecutionHandoff('subject', cv), null);
    const value = readExecutionHandoff('subject', id);
    assert.equal(value.cameraDeviceId, 'camera');
    clearExecutionHandoff(value);
    assert.equal(readExecutionHandoff('subject', id), null);
});
test('reject invalid handoff and do not enable when subject missing', () => {
    assert.throws(() => prepareExecutionHandoff('subject', id, {
        session,
        firstQuestion: {...q, followUp: true}
    }, null, null));
    prepareExecutionHandoff('', id, {session, firstQuestion: q}, null, null);
    assert.equal(readExecutionHandoff('', id), null);
});
test('initial state uses two owner-scoped GET requests', async () => {
    const {api, calls} = makeApi();
    assert.deepEqual(await loadExecution(api, id), snap);
    assert.deepEqual(calls.map(c => c[0]), ['getSession', 'getCurrentQuestion']);
});
for (const status of ['COMPLETED', 'TERMINATED', 'CONFIGURED', 'STARTING', 'START_FAILED']) test(`no question GET in ${status}`, async () => {
    const {api, calls} = makeApi({getSession: async () => ({...session, status})});
    assert.equal((await loadExecution(api, id)).progress, null);
    assert.equal(calls.length, 0);
});
test('wrong owner/session response stops question request', async () => {
    const {api, calls} = makeApi({getSession: async () => ({...session, interviewSessionId: cv})});
    await assert.rejects(loadExecution(api, id));
    assert.equal(calls.length, 0);
});
test('single answer request with exact token and signal', async () => {
    const {api, calls} = makeApi();
    const signal = new AbortController().signal;
    assert.equal(await sendAnswer(api, snap, ' My answer ', signal), f1);
    assert.deepEqual(calls, [['submitAnswer', id, sent, signal]]);
});
test('no request for invalid answer', async () => {
    const { api, calls } = makeApi();

    await assert.rejects(
        sendAnswer(api, snap, 'x'.repeat(20001))
    );

    assert.equal(calls.length, 0);
});
test('no retry after network failure', async () => {
    let count = 0;
    const {api} = makeApi({
        submitAnswer: async () => {
            count++;
            throw new Error('network');
        }
    });
    await assert.rejects(sendAnswer(api, snap, 'Answer'));
    assert.equal(count, 1);
});
test('no answer POST after cancellation', async () => {
    const {api, calls} = makeApi();
    const c = new AbortController();
    c.abort();
    await assert.rejects(sendAnswer(api, snap, 'Answer', c.signal));
    assert.equal(calls.length, 0);
});
test('single termination request and no evaluation', async () => {
    const {api, calls} = makeApi();
    const result = await endExecution(api, snap);
    assert.equal(result.session.status, 'TERMINATED');
    assert.equal(result.progress, null);
    assert.deepEqual(calls.map(c => c[0]), ['terminateSession']);
});
test('reject nonterminal termination response', async () => {
    const {api} = makeApi({terminateSession: async () => session});
    await assert.rejects(endExecution(api, snap));
});
test('block termination of completed or starting interview', async () => {
    const {api, calls} = makeApi();
    for (const status of ['COMPLETED', 'STARTING', 'TERMINATED']) {
        assert.equal(canTerminate(status), false);
        await assert.rejects(endExecution(api, {session: {...session, status}, progress: null}));
    }
    assert.equal(calls.length, 0);
});

test('same question still requires the same UUID answer token', () => {
    assert.equal(sameQuestion(q, {...q, answerToken: qid}), false);
    assert.equal(sameQuestion(q, {...q, answerToken: token.toUpperCase()}), true);
    assert.equal(submissionResolved(p, {...sent, answerToken: token.toUpperCase()}), false);
});
test('cannot construct answer with mixed identifier formats', () => {
    assert.equal(buildAnswer({...p, currentQuestion: {...q, questionId: token}}, 'Answer'), null);
    assert.equal(buildAnswer({...p, currentQuestion: {...q, answerToken: qid}}, 'Answer'), null);
});
test('accept empty main question answer', () => {
    assert.deepEqual(
        buildAnswer(p, ''),
        {
            questionId: qid,
            answerToken: token,
            answerText: ''
        }
    );
});

test('normalize whitespace-only answer to empty string', () => {
    assert.deepEqual(
        buildAnswer(p, '   \n\t  '),
        {
            questionId: qid,
            answerToken: token,
            answerText: ''
        }
    );
});

test('accept empty follow-up answer', () => {
    assert.deepEqual(
        buildAnswer(f1, ''),
        {
            questionId: qid,
            answerToken: token2,
            answerText: ''
        }
    );
});

test('accept empty second follow-up answer', () => {
    assert.deepEqual(
        buildAnswer(f2, ''),
        {
            questionId: qid,
            answerToken: token3,
            answerText: ''
        }
    );
});

test('submit empty answer and advance to next main question', async () => {
    const { api, calls } = makeApi();

    api.submitAnswer = async (...args) => {
        calls.push(['submitAnswer', ...args]);
        return next;
    };

    const signal = new AbortController().signal;

    const result = await sendAnswer(
        api,
        snap,
        '',
        signal
    );

    assert.equal(result, next);

    assert.deepEqual(calls, [
        [
            'submitAnswer',
            id,
            {
                questionId: qid,
                answerToken: token,
                answerText: ''
            },
            signal
        ]
    ]);
});

test('submit whitespace-only answer as empty string', async () => {
    const { api, calls } = makeApi();

    api.submitAnswer = async (...args) => {
        calls.push(['submitAnswer', ...args]);
        return next;
    };

    await sendAnswer(api, snap, '   \n\t');

    assert.equal(calls.length, 1);
    assert.equal(calls[0][2].answerText, '');
});

test('submit empty follow-up answer', async () => {
    const { api, calls } = makeApi();

    api.submitAnswer = async (...args) => {
        calls.push(['submitAnswer', ...args]);
        return next;
    };

    const result = await sendAnswer(
        api,
        { session, progress: f1 },
        ''
    );

    assert.equal(result, next);
    assert.equal(calls.length, 1);

    assert.deepEqual(calls[0][2], {
        questionId: qid,
        answerToken: token2,
        answerText: ''
    });
});

test('empty answer cannot bypass pending AI decision', async () => {
    const { api, calls } = makeApi();

    await assert.rejects(
        sendAnswer(
            api,
            { session, progress: pending },
            ''
        )
    );

    assert.equal(calls.length, 0);
});

test('empty final answer can complete question execution', async () => {
    const { api } = makeApi({
        submitAnswer: async () => terminal
    });

    const result = await sendAnswer(
        api,
        { session, progress: next },
        ''
    );

    assert.equal(result.allQuestionsAnswered, true);
    assert.equal(result.currentQuestion, null);
    assert.equal(result.answeredQuestions, 2);
    assert.equal(result.nextQuestionDecisionPending, false);
});
