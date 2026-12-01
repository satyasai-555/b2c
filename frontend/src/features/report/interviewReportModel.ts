import {verifiedEvaluation} from "../interview/interviewCompletion";
import type {InterviewEvaluationResponse} from "../interview/types/interviewEvaluation";
import type {QuestionCategory} from "../interview/types/interviewSession";

export type ReportLine = { label: string; text: string };
export type ScoreItem = { label: string; score: number };
export type ReportSkillGroup = {
    title: string;
    totalScore: number;
    skills: { skill: string; score: number; level: string }[]
};
export type ReportFeedbackGroup = { title: string; items: { title: string; description: string }[] };
export type ReportQuestion = {
    number: number;
    category: string;
    question: string;
    score: number;
    skills: string[];
    answer: string;
    details: ReportLine[]
};
export type ReportModel = {
    title: string; context: string; metadata: ReportLine[];
    overallScore: number; performanceLevel: string; verdict: string;
    glance: ScoreItem[]; radar: ScoreItem[]; skillGroups: ReportSkillGroup[];
    feedback: ReportFeedbackGroup[]; questions: ReportQuestion[];
};
export type PdfSection = { title: string; lines: ReportLine[] };
const categoryLabels: Record<QuestionCategory, string> = {
    TECHNICAL_SKILL: "Technical skill", SOFT_SKILL: "Soft skill", BEHAVIORAL_COMPETENCY: "Behavioral competency"
};

export function durationLabel(start: string | null, end: string | null): string | null {
    if (!start || !end) return null;
    const a = Date.parse(start), b = Date.parse(end);
    if (!Number.isFinite(a) || !Number.isFinite(b) || b < a) return null;
    const seconds = Math.floor((b - a) / 1000);
    return `${Math.floor(seconds / 60)} min ${seconds % 60} sec`;
}

const displayDate = (s: string) => new Date(s).toISOString().slice(0, 19).replace("T", " ") + " UTC";
const textLine = (label: string, value: string | null | undefined): ReportLine[] => typeof value === "string" && value.trim() ? [{
    label,
    text: value
}] : [];
const listLine = (label: string, value: string[] | null | undefined): ReportLine[] => value?.length ? [{
    label,
    text: value.map((item, i) => `${i + 1}. ${item}`).join("\n")
}] : [];

// Only explicitly selected, candidate-facing values are copied. No raw DTO is passed to the PDF.
export function buildReportModel(value: InterviewEvaluationResponse, id: string): ReportModel {
    const {session: s, report: r} = verifiedEvaluation(value, id);
    if (s.status !== "COMPLETED" || s.interviewEvaluationStatus !== "COMPLETED" || !r) throw new Error("Completed evaluation required.");
    const role = s.interviewType === "ROLE_BASED";
    const metadata: ReportLine[] = [
        {label: "Interview type", text: role ? "Role based" : "JD based"},
        ...textLine("Target role", role ? s.targetRole : null),
        {label: "Selected skills", text: s.selectedSkills.join(", ")},
        {label: "Main questions evaluated", text: String(r.questionByQuestionReview.totalQuestionsAnalyzed)},
        {label: "Evaluated at", text: displayDate(r.evaluatedAt)}
    ];
    if (role && s.minExperience !== null && s.maxExperience !== null && Number.isSafeInteger(s.minExperience) && Number.isSafeInteger(s.maxExperience) && s.minExperience >= 0 && s.maxExperience >= s.minExperience) {
        metadata.splice(2, 0, {label: "Target experience", text: `${s.minExperience} - ${s.maxExperience} years`});
    }
    const duration = durationLabel(s.startedAt, s.completedAt);
    if (duration !== null) metadata.push({label: "Interview duration", text: duration});
    const skillGroups = ([["Hard skills", r.hardSkills], ["Soft skills", r.softSkills], ["Behavioral skills", r.behavioralSkills]] as const).map(([title, group]) => ({
        title,
        totalScore: group.totalScore,
        skills: group.skills.map(({skill, score, level}) => ({skill, score, level}))
    }));
    const glance = [{
        label: "Overall interview",
        score: r.performanceAtAGlance.overallInterview.score
    }, {label: "Domain knowledge", score: r.performanceAtAGlance.domainKnowledge.score}];
    const feedback = ([["What's working", r.whatsWorking], ["What to improve", r.whatToImprove]] as const).map(([title, items]) => ({
        title,
        items: items.map(({title, description}) => ({title, description}))
    }));
    return {
        title: "Interview Feedback & Scorecard",
        context: role ? s.targetRole! : "Job description based interview",
        metadata,
        overallScore: r.interviewPerformance.overallScore,
        performanceLevel: r.interviewPerformance.performanceLevel,
        verdict: r.summary.verdict,
        glance,
        radar: [glance[1], ...skillGroups.map(g => ({label: g.title, score: g.totalScore}))],
        skillGroups,
        feedback,
        questions: r.questionByQuestionReview.questions.map((q, i) => ({
            number: i + 1,
            category: categoryLabels[q.category],
            question: q.question,
            score: q.score,
            skills: [...q.skills],
            answer: q.answerText,
            details: [...textLine("Benchmark ideal answer", q.benchmarkIdealAnswer), ...listLine("Key criterion checklist", q.keyCriterionChecklistMapped), ...textLine("Common mistake", q.commonMistake), ...listLine("Concepts missed", q.conceptsMissed)]
        }))
    };
}

export const scoreText = (score: number) => `${score} / 100`;

export function pdfSections(m: ReportModel): PdfSection[] {
    return [
        {title: "Interview overview", lines: m.metadata},
        {
            title: "Overall interview performance",
            lines: [{label: "Score", text: scoreText(m.overallScore)}, {
                label: "Performance level",
                text: m.performanceLevel
            }]
        },
        {title: "Summary", lines: [{label: "AI verdict", text: m.verdict}]},
        {title: "Performance at a glance", lines: m.glance.map(g => ({label: g.label, text: scoreText(g.score)}))},
        ...m.skillGroups.map(g => ({
            title: g.title,
            lines: [{label: "Total score", text: scoreText(g.totalScore)}, ...g.skills.map(s => ({
                label: s.skill,
                text: `${scoreText(s.score)} - ${s.level}`
            })), ...(g.skills.length ? [] : [{
                label: "Individual skills",
                text: "No individual skill feedback provided."
            }])]
        })),
        ...m.feedback.map(g => ({
            title: g.title,
            lines: g.items.length ? g.items.map(f => ({label: f.title, text: f.description})) : [{
                label: "Feedback",
                text: "No feedback provided."
            }]
        })),
        ...m.questions.map(q => ({
            title: `Question ${q.number} - ${q.category}`, lines: [
                {label: "Question", text: q.question}, {
                    label: "Score",
                    text: scoreText(q.score)
                }, ...listLine("Skills", q.skills), {
                    label: "Your answer",
                    text: q.answer.trim() === ""
                        ? "Not answered"
                        : q.answer
                }, ...q.details,
                ...(q.details.length ? [] : [{label: "Detailed review", text: "No additional detail provided."}])
            ]
        }))
    ];
}

export const MAX_PDF_TEXT_CHARS = 200_000;
// Standard Helvetica is not a universal Unicode font. Never silently drop unsupported text.
// Print remains available using the browser's own font fallback, without sending report data anywhere.
export function directPdfIssue(m: ReportModel): string | null {
    const text = [m.title, m.context, ...pdfSections(m).flatMap(s => [s.title, ...s.lines.flatMap(l => [l.label, l.text])])].join("\n");
    if (text.length > MAX_PDF_TEXT_CHARS || /\S{180,}/u.test(text)) return "This report is too large or contains a very long unbroken string for direct PDF export. Use Print / Save as PDF.";
    if (/[^\x20-\x7e\r\n\t\u00a0-\u00ff\u2013\u2014\u2018\u2019\u201c\u201d\u2022\u2026\u20ac]/u.test(text)) return "This report contains characters outside the direct PDF font. Use Print / Save as PDF to preserve the original text.";
    return null;
}
