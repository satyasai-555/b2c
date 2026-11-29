import { useEffect, useState } from "react";
import { InterviewCapture } from "./interviewCapture";
import type { CaptureState } from "./interviewCapture";

export function useInterviewCapture() {
    const [state, setState] = useState<CaptureState>({ phase: "idle", error: "", audioBytes: 0, videoBytes: 0, preview: null });
    const [capture] = useState(() => new InterviewCapture(setState));
    useEffect(() => () => capture.dispose(), [capture]);
    return { capture, state };
}
