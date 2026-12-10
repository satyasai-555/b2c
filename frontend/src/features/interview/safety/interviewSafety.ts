import type { CapturePhase } from "../recording/interviewCapture";

export type LockState = "checking" | "held" | "busy" | "unavailable";
export type SessionLease = { release: () => Promise<void>; held: () => boolean };

/** Exclusive, non-queued same-origin lease. No token or user identity is stored. */
export function acquireSessionLease(manager: Pick<LockManager, "request"> | undefined, id: string, notify: (state: LockState) => void): SessionLease {
    let released = false, owns = false;
    let unlock!: () => void;
    const hold = new Promise<void>(resolve => { unlock = resolve; });
    const name = `welhire:interview:${id.toLowerCase()}`;
    const channel = typeof BroadcastChannel !== "undefined" ? new BroadcastChannel(name) : null;
    channel?.addEventListener("message", event => {
        if (event.data?.type === "request-control" && owns) {
            released = true;
            owns = false;
            unlock();
        }
    });
    let done: Promise<unknown> = Promise.resolve();
    const publish = (state: LockState) => { if (!released) notify(state); };
    if (!manager) publish("unavailable");
    else {
        publish("checking");
        try {
            done = manager.request(name, { mode: "exclusive", ifAvailable: true }, async lock => {
                if (released) return;
                if (!lock) { publish("busy"); return; }
                owns = true; publish("held");
                await hold;
                owns = false;
            }).catch(() => { owns = false; publish("unavailable"); });
        } catch { publish("unavailable"); }
    }
    return {
        held: () => owns && !released,
        release: async () => { released = true; owns = false; unlock(); await done; },
    };
}

export function executionNavigationRisk(input: { active: boolean; requestPending: boolean; unresolved: boolean; speechBusy: boolean; uploadBusy: boolean; phase: CapturePhase }): boolean {
    return input.active || input.requestPending || input.unresolved || input.speechBusy || input.uploadBusy
        || ["acquiring", "recording", "paused", "stopping", "ready"].includes(input.phase);
}

/** Only the exact expected successful handoff may bypass a navigation warning. */
export function permitNavigation(expected: string | null, pathname: string, search: string, hash: string): boolean {
    return expected !== null && expected === `${pathname}${search}${hash}`;
}
