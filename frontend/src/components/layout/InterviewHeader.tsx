import Header from "../../features/landing/LandingComponents/Header";
import {useRef, useState} from "react";

type InterviewHeaderProps = {
    onBack?: () => void;
    onRefer?: () => void;
    guardLogout?: boolean;
};

/** Keep interview screens on the shared application header and auth menu. */
export default function InterviewHeader({ onRefer, guardLogout = false }: InterviewHeaderProps) {
    const [confirmLogout, setConfirmLogout] = useState(false);
    const decision = useRef<((leave: boolean) => void) | null>(null);
    const choose = (leave: boolean) => {
        decision.current?.(leave);
        decision.current = null;
        setConfirmLogout(false);
    };
    return <><Header beforeLogout={guardLogout ? () => new Promise<boolean>(resolve => {
        decision.current = resolve;
        setConfirmLogout(true);
    }) : undefined} onAction={(title) => {
        if (title === "Refer & earn") onRefer?.();
    }} />{confirmLogout && <div className="fixed inset-0 z-[100] grid place-items-center bg-black/40 p-4" role="dialog" aria-modal="true" aria-labelledby="logout-interview-title">
        <section className="w-full max-w-md rounded-2xl bg-white p-6 text-[#202052] shadow-xl">
            <h2 id="logout-interview-title" className="text-xl font-bold">Leave your interview?</h2>
            <p className="my-4 text-sm">Logging out stops recording. Unuploaded recordings will be lost. Your saved answers stay with your interview.</p>
            <div className="flex gap-3"><button autoFocus className="rounded-xl bg-[#534db6] px-4 py-3 font-semibold text-white" onClick={() => choose(false)}>Continue interview</button><button className="rounded-xl border border-indigo-200 px-4 py-3 font-semibold" onClick={() => choose(true)}>Log out and return home</button></div>
        </section>
    </div>}</>;
}
