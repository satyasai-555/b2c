import { useEffect, useRef, type RefObject } from "react";
import { useBlocker } from "react-router";
import { permitNavigation } from "./interviewSafety";

/** Mounted once per interview route; protects SPA navigation and document unload separately. */
export default function InterviewNavigationGuard({ active, allow }: { active: boolean; allow?: RefObject<string | null> }) {
    const blocker = useBlocker(({ nextLocation }) => {
        if (allow && permitNavigation(allow.current, nextLocation.pathname, nextLocation.search, nextLocation.hash)) {
            allow.current = null;
            return false;
        }
        return active;
    });
    const dialog = useRef<HTMLDialogElement>(null);
    useEffect(() => {
        if (!active) return;
        const warn = (event: BeforeUnloadEvent) => { event.preventDefault(); event.returnValue = ""; };
        window.addEventListener("beforeunload", warn);
        return () => window.removeEventListener("beforeunload", warn);
    }, [active]);
    useEffect(() => {
        if (blocker.state === "blocked") { if (!dialog.current?.open) dialog.current?.showModal(); }
        else dialog.current?.close();
    }, [blocker.state]);
    return <dialog ref={dialog} aria-labelledby="interview-leave-title" onCancel={event => { event.preventDefault(); if (blocker.state === "blocked") blocker.reset(); }} className="m-auto max-w-md rounded-2xl bg-white p-6 text-[#202052] shadow-xl backdrop:bg-black/40">
        <h2 id="interview-leave-title" className="text-xl font-bold">Leave this interview page?</h2>
        <p className="my-4 text-sm">An interview or request may still be active. Leaving stops local media capture and may discard unuploaded recordings. It does not cancel server-side processing or terminate the interview.</p>
        <div className="flex flex-wrap justify-end gap-3">
            <button type="button" autoFocus className="rounded-xl bg-[#534db6] px-5 py-3 font-semibold text-white" onClick={() => { if (blocker.state === "blocked") blocker.reset(); }}>Stay here</button>
            <button type="button" className="rounded-xl border border-red-200 px-5 py-3 font-semibold text-red-800" onClick={() => { if (blocker.state === "blocked") blocker.proceed(); }}>Leave page</button>
        </div>
    </dialog>;
}
