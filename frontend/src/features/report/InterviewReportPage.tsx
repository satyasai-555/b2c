import { useId, useState } from "react";
import { Link } from "react-router";
import InterviewHeader from "../../components/layout/InterviewHeader";
import DownloadEvaluationPdfButton from "./DownloadEvaluationPdfButton";
import { scoreText, type ReportModel, type ReportQuestion, type ScoreItem } from "./interviewReportModel";
import "./interview-report.css";

const card = "rounded-3xl border border-[#d9ddff] bg-white p-6 sm:p-8";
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
    {items.map((item, i) => { const [x, y] = point(i, 118); return <text key={item.label} x={x} y={y} fill="#495c84" fontSize={11} textAnchor="middle">{["Domain", "Hard", "Soft", "Behavioral"][i]} {item.score}</text>; })}
  </svg><ul className="grid grid-cols-2 gap-2 text-xs text-[#495c84]">{items.map(item => <li key={item.label}>{item.label}: {scoreText(item.score)}</li>)}</ul></>;
}
function QuestionReview({ question: q }: { question: ReportQuestion }) {
  const id = useId();
  const [expanded, setExpanded] = useState(q.number === 1);
  return <article className="report-question rounded-3xl border border-[#d9ddff]">
    <h3><button type="button" aria-expanded={expanded} aria-controls={id} onClick={() => setExpanded(v => !v)} className="flex w-full items-start gap-4 rounded-t-3xl bg-[#fafaff] p-5 text-left focus-visible:outline-2 focus-visible:outline-brand sm:p-8">
      <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-violet-100 font-semibold text-brand">{q.number}</span>
      <span className="min-w-0 flex-1"><span className="mb-2 block text-xs font-medium uppercase tracking-wide text-[#495c84]">{q.category}</span><span className="break-words font-semibold leading-7">{q.question}</span><span className="mt-2 block text-xs font-bold text-brand">Score: {scoreText(q.score)}</span></span>
      <span aria-hidden="true" className="report-no-print shrink-0 text-xl">{expanded ? "−" : "+"}</span>
    </button></h3>
    <div id={id} hidden={!expanded} className="report-answer-content space-y-5 border-t border-[#d9ddff] p-5 sm:p-8">
      {q.skills.length > 0 && <p className={copy}><strong>Skills:</strong> {q.skills.join(", ")}</p>}
      <div className="report-grid grid gap-5 lg:grid-cols-2">
        <section className="rounded-xl border border-[#d9ddff] bg-[#f9f9ff] p-5"><h4 className="mb-3 font-bold text-brand">Your answer</h4><p className={copy}>{q.answer}</p></section>
        {q.details.map(d => <section key={d.label} className="rounded-xl border border-teal-100 bg-[#f4faf9] p-5"><h4 className="mb-3 font-bold text-cyan-800">{d.label}</h4><p className={copy}>{d.text}</p></section>)}
      </div>
      {!q.details.length && <p className="text-sm text-[#495c84]">No additional detail provided for this question.</p>}
    </div>
  </article>;
}
export default function InterviewReportPage({ model, subject }: { model: ReportModel; subject: string }) {
  return <div className="interview-report min-h-screen bg-white text-[#1e1b55]">
    <div className="report-no-print"><InterviewHeader /></div>
    <main className="wrap py-10 sm:py-14">
      <div className="report-grid grid items-start gap-8 lg:grid-cols-[minmax(0,1fr)_330px]">
        <section className="min-w-0"><p className="text-sm font-semibold text-cyan-700">WelHire · Private practice assessment</p><h1 className="mt-4 text-3xl font-bold tracking-tight sm:text-4xl">{model.title}</h1><p className="mt-3 break-words text-lg font-semibold text-brand">{model.context}</p>
          <dl className="mt-5 space-y-2 text-sm leading-6 text-[#495c84]">{model.metadata.map(line => <div key={line.label} className="break-words"><dt className="inline font-semibold">{line.label}: </dt><dd className="inline">{line.text}</dd></div>)}</dl>
          <div className="mt-5"><DownloadEvaluationPdfButton model={model} subject={subject} /></div><Link to="/interview/setup" className="report-no-print mt-4 inline-block font-semibold text-brand underline">Start another practice interview</Link>
        </section>
        <aside className={card}><p className="text-sm font-semibold uppercase text-[#495c84]">Interview performance</p><div className="mt-4 text-4xl font-bold">{scoreText(model.overallScore)}</div><p className="mt-3 break-words font-semibold text-brand">{model.performanceLevel}</p><ScoreBar label="Overall score" score={model.overallScore} /></aside>
      </div>
      <section className="mt-10"><h2 className="mb-4 text-2xl font-bold">Summary</h2><div className={card}><p className={copy}>{model.verdict}</p></div></section>
      <section className="mt-10"><h2 className="mb-5 text-2xl font-bold">Performance at a glance</h2><div className="report-grid grid gap-6 lg:grid-cols-2"><div className={card}><h3 className="text-xl font-bold">Interview and domain scores</h3>{model.glance.map(g => <ScoreBar key={g.label} {...g} />)}</div><div className={card}><h3 className="text-xl font-bold">Skill and domain radar</h3><Radar items={model.radar} /></div></div></section>
      <section className="mt-10"><h2 className="mb-5 text-2xl font-bold">Skills analysis</h2><div className="report-grid grid gap-5 lg:grid-cols-3">{model.skillGroups.map(g => <article key={g.title} className={card}><h3 className="text-xl font-bold">{g.title}</h3><ScoreBar label="Total score" score={g.totalScore} />{g.skills.length ? <ul className="mt-4 divide-y divide-indigo-100">{g.skills.map((s,i) => <li key={i} className="py-3"><ScoreBar label={s.skill} score={s.score} /><p className="mt-2 break-words text-xs font-semibold text-[#495c84]">{s.level}</p></li>)}</ul> : <p className="mt-4 text-sm text-[#495c84]">No individual skill feedback provided.</p>}</article>)}</div></section>
      <section aria-label="Interview feedback" className="report-grid mt-10 grid gap-6 lg:grid-cols-2">{model.feedback.map(g => <article key={g.title} className={card}><h2 className="text-xl font-bold">{g.title}</h2>{g.items.length ? <ul className="mt-4 space-y-5">{g.items.map((f,i) => <li key={i}><h3 className="mb-2 break-words font-semibold">{f.title}</h3><p className={copy}>{f.description}</p></li>)}</ul> : <p className="mt-4 text-sm text-[#495c84]">No feedback provided.</p>}</article>)}</section>
      <section className="mt-10"><h2 className="text-2xl font-bold">Question-by-question review</h2><p className="mt-2 text-sm text-[#495c84]">{model.questions.length} main questions evaluated</p><div className="mt-6 space-y-5">{model.questions.map(q => <QuestionReview key={q.number} question={q} />)}</div></section>
      <footer className="mt-12 border-t border-slate-100 pt-7 text-xs text-[#495c84]">WelHire · AI-generated practice feedback, not a certified assessment.</footer>
    </main>
  </div>;
}
