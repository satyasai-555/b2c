import { useEffect, useRef, useState } from "react";
import { acquireSessionLease, type LockState, type SessionLease } from "./interviewSafety";

export function useSessionLease(id: string) {
    const [status, setStatus] = useState<LockState>("checking");
    const [attempt, setAttempt] = useState(0);
    const lease = useRef<SessionLease | null>(null);
    useEffect(() => {
        const current = acquireSessionLease(navigator.locks, id, setStatus);
        lease.current = current;
        return () => { lease.current = null; void current.release(); };
    }, [id, attempt]);
    const held = () => lease.current?.held() === true;
    async function release() {
        const current = lease.current;
        lease.current = null;
        setStatus("checking");
        await current?.release();
    }
    function retry() { if (!held()) { setStatus("checking"); setAttempt(n => n + 1); } }
    return { status, held, release, retry };
}
