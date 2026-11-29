import { useCallback, useEffect, useRef, useState } from "react";

type CameraStatus = "idle" | "requesting" | "testing";

/** Local-only preview. No MediaRecorder or network upload. */
export function useCameraTest() {
    const [status, setStatus] = useState<CameraStatus>("idle");
    const [error, setError] = useState("");
    const [devices, setDevices] = useState<MediaDeviceInfo[]>([]);
    const [deviceId, setDeviceId] = useState("");
    const videoRef = useRef<HTMLVideoElement>(null);
    const streamRef = useRef<MediaStream | null>(null);
    const generation = useRef(0);

    const release = useCallback(() => {
        generation.current++;
        const stream = streamRef.current;
        streamRef.current = null;
        stream?.getTracks().forEach(track => { track.onended = null; track.stop(); });
        if (videoRef.current) videoRef.current.srcObject = null;
    }, []);
    const stop = useCallback(() => { release(); setStatus("idle"); }, [release]);
    useEffect(() => release, [release]);

    function selectDevice(id: string) {
        stop(); setDeviceId(id); setError("");
    }

    async function start() {
        release();
        const attempt = generation.current;
        setStatus("requesting"); setError("");
        try {
            if (!navigator.mediaDevices?.getUserMedia) throw new Error("Unavailable");
            const stream = await navigator.mediaDevices.getUserMedia({ audio: false,
                video: deviceId ? { deviceId: { exact: deviceId } } : true });
            if (attempt !== generation.current) { stream.getTracks().forEach(t => t.stop()); return; }
            streamRef.current = stream;
            const tracks = stream.getVideoTracks();
            if (!tracks.length || tracks.some(t => t.readyState !== "live") || !videoRef.current) throw new Error("Unavailable");
            for (const track of tracks) track.onended = () => {
                if (attempt !== generation.current) return;
                stop(); setError("Camera disconnected. Reconnect it and test again.");
            };
            videoRef.current.srcObject = stream;
            await videoRef.current.play();
            if (attempt !== generation.current) return;
            setStatus("testing");
            void navigator.mediaDevices.enumerateDevices().then(all => {
                if (attempt === generation.current) setDevices(all.filter(d => d.kind === "videoinput"));
            }).catch(() => {});
        } catch (cause) {
            if (attempt !== generation.current) return;
            stop();
            const name = cause instanceof Error ? cause.name : "";
            setError(name === "NotAllowedError" ? "Camera permission was denied. Allow access and test again."
                : name === "NotFoundError" ? "No camera was found. Connect a camera and test again."
                    : name === "OverconstrainedError" ? "The selected camera is unavailable. Select another device."
                        : "Unable to preview the camera. Check permissions, HTTPS and whether another app is using it.");
        }
    }
    return { status, error, devices, deviceId, videoRef, start, stop, selectDevice };
}
