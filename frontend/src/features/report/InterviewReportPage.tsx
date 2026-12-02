import { useId, useState } from "react";
import { Link } from "react-router";
import InterviewHeader from "../../components/layout/InterviewHeader";
import DownloadEvaluationPdfButton from "./DownloadEvaluationPdfButton";
import { scoreText, type ReportModel, type ReportQuestion, type ScoreItem } from "./interviewReportModel";
import "./interview-report.css";
import {useCandidateSession} from "../../hooks/useCandidateSession";
import type {ReportSkillGroup} from "./interviewReportModel";

const card = "rounded-xl border border-[#d9ddff] bg-white p-5 sm:p-6";
const copy = "whitespace-pre-wrap break-words text-sm leading-7 text-[#495c84]";
function ScoreBar({ label, score, color = "#534db6" }: ScoreItem & { color?: string }) {
  return <div className="mt-4">
    <div className="mb-2 flex justify-between gap-3 font-semibold"><span className="min-w-0 break-words text-[#495c84]">{label}</span><span className="shrink-0">{scoreText(score)}</span></div>
    <div role="meter" aria-label={label} aria-valuemin={0} aria-valuemax={100} aria-valuenow={score} className="h-3 overflow-hidden rounded-full bg-slate-100"><div style={{ width: `${score}%`, backgroundColor: color }} className="h-full rounded-full" /></div>
  </div>;
}
function Radar({ items }: { items: ScoreItem[] }) {
  const id = useId();
  const point = (i: number, value: number) => { const a = -Math.PI / 2 + i * Math.PI * 2 / items.length; return [180 + Math.cos(a) * value, 140 + Math.sin(a) * value]; };
  const points = (value: number) => items.map((_, i) => point(i, value).join(",")).join(" ");
  return <><svg viewBox="0 0 360 280" role="img" aria-labelledby={id} className="mx-auto w-full max-w-sm">
    <title id={id}>{items.map(x => `${x.label}: ${scoreText(x.score)}`).join("; ")}</title>
    {[25, 50, 75, 100].map(n => <polygon key={n} points={points(n)} fill="none" stroke="#d3dced" />)}
    {items.map((item, i) => { const [x, y] = point(i, 100); return <line key={item.label} x1={180} y1={140} x2={x} y2={y} stroke="#d3dced" />; })}
    <polygon points={items.map((x, i) => point(i, x.score).join(",")).join(" ")} fill="#534db6" fillOpacity=".16" stroke="#534db6" strokeWidth={2} />
    {items.map((item, i) => { const [x, y] = point(i, item.score); return <circle key={item.label} cx={x} cy={y} r={4} fill="#534db6" />; })}
    {items.map((item, i) => { const [x, y] = point(i, 118); return <text key={item.label} x={x} y={y} fill="#495c84" fontSize={11} textAnchor="middle">{item.label} {item.score}</text>; })}
  </svg><ul className="grid grid-cols-2 gap-2 text-xs text-[#495c84]">{items.map(item => <li key={item.label}>{item.label}: {scoreText(item.score)}</li>)}</ul></>;
}
function QuestionReview({ question: q }: { question: ReportQuestion }) {
  const id = useId();
  const [expanded, setExpanded] = useState(q.number === 1);
  return <article className="report-question rounded-3xl border border-[#d9ddff]">
    <h3><button type="button" aria-expanded={expanded} aria-controls={id} onClick={() => setExpanded(v => !v)} className="flex w-full items-start gap-4 rounded-t-3xl bg-[#fafaff] p-5 text-left focus-visible:outline-2 focus-visible:outline-brand sm:p-8">
      <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-violet-100 font-semibold text-brand">{q.number}</span>
      <span className="min-w-0 flex-1"><span className="mb-2 block text-xs font-medium text-[#495c84]">{q.skills.join(" · ") || q.category}</span><span className="break-words font-semibold leading-7">{q.question}</span></span>
      <span className={`shrink-0 rounded-lg px-3 py-1 text-sm font-bold ${q.score >= 70 ? "bg-emerald-50 text-emerald-700" : "bg-amber-50 text-amber-700"}`}>{scoreText(q.score)}</span>
      <span aria-hidden="true" className="report-no-print shrink-0 text-xl">{expanded ? "−" : "+"}</span>
    </button></h3>
    <div id={id} hidden={!expanded} className="report-answer-content space-y-5 border-t border-[#d9ddff] p-5 sm:p-8">
      {q.skills.length > 0 && <p className={copy}><strong>Skills:</strong> {q.skills.join(", ")}</p>}
      <div className="report-grid grid gap-5 lg:grid-cols-2">
        <section className="rounded-xl border border-[#d9ddff] bg-[#f9f9ff] p-5"><h4 className="mb-3 text-xs font-bold uppercase text-brand">Your transcript &amp; response</h4><p className={copy}>{q.answer.trim() || "Not answered"}</p></section>
        {q.details.filter(d => d.label === "Benchmark ideal answer").map(d => <section key={d.label} className="rounded-xl border border-teal-100 bg-[#f4faf9] p-5"><h4 className="mb-3 text-xs font-bold uppercase text-cyan-800">{d.label}</h4><p className={copy}>{d.text}</p></section>)}
      </div>
      {q.details.filter(d => d.label !== "Benchmark ideal answer").map(d => <section key={d.label} className={d.label === "Common mistake" ? "rounded-lg bg-amber-50 p-3 text-amber-800" : "text-[#495c84]"}><h4 className="mb-2 text-xs font-bold">{d.label}</h4><p className={copy}>{d.text}</p></section>)}
      {!q.details.length && <p className="text-sm text-[#495c84]">No additional detail provided for this question.</p>}
    </div>
  </article>;
}
function SkillsCard({group, level}: {group: ReportSkillGroup; level: string}) {
  const [expanded, setExpanded] = useState(false);
  const filtered = group.skills.filter(s => level === "All levels" || s.level === level);
  const visible = expanded ? filtered : filtered.slice(0, 6);
  return <article className={card}>
    <h3 className="font-bold">{group.title} <span className="font-normal text-slate-500">({group.skills.length})</span></h3>
    <p className="mt-2 text-xs text-slate-500">Interview skill scores and proficiency levels.</p>
    <ul className="mt-5 space-y-5">{visible.map((s, i) => <li key={`${s.skill}:${i}`}>
      <div className="mb-2 flex items-center gap-2 text-xs"><span className="flex-1 font-semibold">{s.skill}</span><span>{s.score}%</span><span className="rounded-full bg-indigo-50 px-2 py-1 text-indigo-700">{s.level}</span></div>
      <div role="meter" aria-label={s.skill} aria-valuenow={s.score} aria-valuemin={0} aria-valuemax={100} className="h-1.5 rounded bg-slate-100"><div className="h-full rounded" style={{width: `${s.score}%`, background: group.title === "Behavioral skills" ? "#10b981" : group.title === "Soft skills" ? "#f59e0b" : "#6155ff"}}/></div>
    </li>)}</ul>
    {!filtered.length && <p className="mt-5 text-sm text-slate-500">No skills at this level.</p>}
    {filtered.length > 6 && <button className="report-no-print mt-6 w-full border-t border-indigo-50 pt-4 text-sm text-brand" onClick={() => setExpanded(v => !v)}>{expanded ? "Show fewer skills" : `+ ${filtered.length - 6} more skills`}</button>}
  </article>;
}
export default function InterviewReportPage({ model, subject }: { model: ReportModel; subject: string }) {
  const {user} = useCandidateSession();
  const [level, setLevel] = useState("All levels");
  const levels = [...new Set(model.skillGroups.flatMap(g => g.skills.map(s => s.level)))];
  const topics = [...model.skillGroups.flatMap(g => g.skills)].sort((a,b) => a.score - b.score).filter((s,i,all) => all.findIndex(x => x.skill === s.skill) === i).slice(0,3);
  return <div className="interview-report min-h-screen bg-white text-[#1e1b55]">
    <div className="report-no-print"><InterviewHeader /></div>
    <main className="report-canvas mx-auto max-w-[1280px] px-5 py-10 sm:px-8">
      <p className="mb-8 inline-block rounded-full bg-indigo-50 px-3 py-1 text-xs font-semibold text-brand">● Interview report ready</p>
      <div className="report-grid grid items-start gap-8 lg:grid-cols-[minmax(0,1fr)_330px]">
        <section className="min-w-0"><p className="text-xs font-semibold text-cyan-700">Interview Feedback &amp; Scorecard</p><div className="mt-3 flex flex-wrap items-center gap-3"><h1 className="text-3xl font-bold tracking-tight">{user?.name || model.title}</h1><span className="rounded-full bg-indigo-50 px-3 py-1 text-xs font-semibold text-brand">{model.context}</span></div>
          <dl className="mt-5 space-y-2 text-sm leading-6 text-[#495c84]">{model.metadata.map(line => <div key={line.label} className="break-words"><dt className="inline font-semibold">{line.label}: </dt><dd className="inline">{line.text}</dd></div>)}</dl>
          <div className="mt-5 flex flex-wrap items-center gap-3"><DownloadEvaluationPdfButton model={model} subject={subject} /><Link to="/interview/setup" className="report-no-print inline-block rounded-full border border-indigo-100 px-4 py-2 text-xs font-semibold text-brand">↻ Retake mock interview</Link></div>
        </section>
        <aside className={card}><p className="text-sm font-semibold uppercase text-[#495c84]">Interview performance</p><div className="mt-4 text-4xl font-bold">{scoreText(model.overallScore)}</div><p className="mt-3 break-words font-semibold text-brand">{model.performanceLevel}</p><ScoreBar label="Overall score" score={model.overallScore} /></aside>
      </div>
      <section className="mt-10"><h2 className="mb-4 text-xl font-bold">Summary</h2><div className={`${card} flex items-start gap-4`}><span className="rounded-full bg-indigo-50 px-3 py-1 text-xs text-brand">VERDICT</span><p className={copy}>{model.verdict}</p></div></section>
      <section className="mt-10"><h2 className="mb-2 text-xl font-bold">Performance at a glance</h2><p className="mb-5 text-sm text-slate-500">Where you stand today, based on your interview responses.</p><div className={card}><h3 className="font-bold">Interview scores</h3>{model.glance.map((g,i) => <ScoreBar key={g.label} {...g} color={i === 0 ? "#1e1b55" : "#008399"} />)}<div className="mt-4 flex justify-between text-xs text-slate-400">{[0,25,50,75,100].map(n => <span key={n}>{n}</span>)}</div></div></section>
      <section className="mt-10"><h2 className="mb-2 text-xl font-bold">Criteria &amp; Skills Analysis</h2><p className="mb-5 text-sm text-slate-500">Your skills, performance, and proficiency levels.</p><div className="report-grid grid gap-5 lg:grid-cols-2"><div className={card}><h3 className="font-bold">Overall Analysis</h3><Radar items={model.radar.filter(s => s.label !== "Domain knowledge")} /></div><div className={`${card} flex flex-col justify-between`}><h3 className="font-bold">Skills Overview</h3><div className="my-8 grid grid-cols-2 gap-3 sm:grid-cols-4">{[{title: "Total Skills", count: model.skillGroups.reduce((n,g) => n + g.skills.length, 0)}, ...model.skillGroups.map(g => ({title:g.title,count:g.skills.length}))].map(g => <div key={g.title} className="rounded-xl border border-indigo-50 bg-[#fafaff] px-2 py-6 text-center"><p className="text-xs text-slate-500">{g.title}</p><p className="mt-3 text-2xl font-bold">{g.count}</p></div>)}</div><p className="text-xs text-slate-400">Calculated from the skills evaluated in this interview.</p></div></div></section>
      <section className="mt-10"><div className="mb-5 flex flex-wrap items-center justify-between gap-3"><div><h2 className="text-xl font-bold">Skills Breakdown</h2><p className="mt-2 text-xs text-slate-500">Detailed scores and proficiency levels from your assessment.</p></div><select aria-label="Filter skills by proficiency level" value={level} onChange={e => setLevel(e.target.value)} className="report-no-print rounded-full border border-indigo-100 bg-white px-4 py-2 text-xs"><option>All levels</option>{levels.map(l => <option key={l}>{l}</option>)}</select></div><div className="report-grid grid items-start gap-5 lg:grid-cols-3">{model.skillGroups.map(g => <SkillsCard key={g.title} group={g} level={level}/>)}</div></section>
      <section aria-label="Interview feedback" className="report-grid mt-10 grid gap-6 lg:grid-cols-2">{model.feedback.map(g => <article key={g.title} className={card}><h2 className="text-xl font-bold">{g.title}</h2>{g.items.length ? <ul className="mt-4 space-y-5">{g.items.map((f,i) => <li key={i}><h3 className="mb-2 break-words font-semibold">{f.title}</h3><p className={copy}>{f.description}</p></li>)}</ul> : <p className="mt-4 text-sm text-[#495c84]">No feedback provided.</p>}</article>)}</section>
      <section className="mt-10"><h2 className="text-2xl font-bold">Question-by-question review</h2><p className="mt-2 text-sm text-[#495c84]">{model.questions.length} main questions evaluated</p><div className="mt-6 space-y-5">{model.questions.map(q => <QuestionReview key={q.number} question={q} />)}</div></section>
      {!!topics.length && <section className="report-no-print mt-10"><h2 className="text-xl font-bold">Recommended interview topics</h2><p className="mt-2 text-sm text-slate-500">Practice the lowest-scoring skills from this interview.</p><div className={`${card} mt-5 grid gap-6 sm:grid-cols-3`}>{topics.map(s => <article key={s.skill}><p className="text-xs text-brand">FOCUSED PRACTICE</p><h3 className="mt-2 font-bold">{s.skill}</h3><p className="mt-2 text-sm text-slate-500">Current score: {scoreText(s.score)}</p><Link to={`/interview/setup?practiceSkill=${encodeURIComponent(s.skill)}`} className="mt-3 inline-block text-sm font-semibold text-brand">Start interview →</Link></article>)}</div></section>}
      <footer className="mt-12 border-t border-slate-100 pt-7 text-xs text-[#495c84]">WelHire · Interview feedback &amp; scorecard</footer>
    </main>
  </div>;
}
