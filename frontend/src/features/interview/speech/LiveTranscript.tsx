import {useEffect, useRef, useState} from "react";
import {Mic} from "lucide-react";
import {interviewApiClient} from "../../../services/interviewApiClient";
import {verifySpeechToken, renewalDelay, withDeadline} from "./speechSession";

type Props = {sessionId: string; acquire: () => MediaStream; answer: string; onAnswer: (text: string) => void; prepare: {current: (() => Promise<string>) | null}};
export default function LiveTranscript({sessionId, acquire, answer, onAnswer, prepare}: Props) {
    const [partial, setPartial] = useState("");
    const [status, setStatus] = useState("Connecting live transcription…");
    const [seconds, setSeconds] = useState(0);
    const latest = useRef(answer);
    latest.current = answer;
    const callbacks = useRef({acquire, onAnswer});
    callbacks.current = {acquire, onAnswer};
    useEffect(() => {
        let disposed = false;
        let close = () => {};
        let stop: (() => Promise<void>) | null = null;
        const controller = new AbortController();
        let renewal: ReturnType<typeof setTimeout> | undefined;
        const timer = setInterval(() => setSeconds(n => n + 1), 1000);
        let flush: Promise<string> | null = null;
        const ready = (async () => {
            try {
                const sdk = await import("microsoft-cognitiveservices-speech-sdk");
                let credentials = verifySpeechToken(await withDeadline(interviewApiClient.getSpeechToken(sessionId, controller.signal), controller.signal, 20000));
                if (disposed) return;
                const stream = callbacks.current.acquire();
                close = () => stream.getTracks().forEach(t => t.stop());
                const config = sdk.SpeechConfig.fromAuthorizationToken(credentials.token, credentials.region);
                config.speechRecognitionLanguage = "en-US";
                const audio = sdk.AudioConfig.fromStreamInput(stream);
                const recognizer = new sdk.SpeechRecognizer(config, audio);
                close = () => { recognizer.close(); audio.close(); stream.getTracks().forEach(t => t.stop()); };
                recognizer.recognizing = (_, event) => { if (!disposed) setPartial(event.result.text); };
                recognizer.recognized = (_, event) => {
                    if (disposed || event.result.reason !== sdk.ResultReason.RecognizedSpeech) return;
                    latest.current = `${latest.current} ${event.result.text}`.trim().slice(0, 20000);
                    callbacks.current.onAnswer(latest.current);
                    setPartial("");
                };
                recognizer.canceled = () => { if (!disposed) setStatus("Live transcription unavailable. Your audio and video recording continues."); };
                stop = () => new Promise<void>((resolve, reject) => {
                    recognizer.stopContinuousRecognitionAsync(resolve, () => reject(new Error("Unable to finalize transcript.")));
                });
                await withDeadline(new Promise<void>((resolve, reject) => recognizer.startContinuousRecognitionAsync(resolve, reject)), controller.signal, 20000);
                if (disposed) return;
                setStatus("Microphone on · Your answer is being captured.");
                const renew = () => { renewal = setTimeout(async () => {
                    try {
                        const next = verifySpeechToken(await interviewApiClient.getSpeechToken(sessionId, controller.signal));
                        if (disposed) return;
                        recognizer.authorizationToken = next.token;
                        credentials = next;
                        renew();
                    } catch { if (!disposed) setStatus("Live transcription disconnected. Your recording continues."); }
                }, renewalDelay(credentials)); };
                renew();
            } catch {
                if (!disposed) setStatus("Live transcription unavailable. Your audio and video recording continues.");
            }
        })();
        prepare.current = () => {
            flush ??= (async () => {
                await withDeadline(ready, controller.signal, 20000);
                if (stop) await withDeadline(stop(), controller.signal, 20000);
                return latest.current;
            })();
            return flush;
        };
        return () => { disposed = true; controller.abort(); clearTimeout(renewal); clearInterval(timer); prepare.current = null; close(); };
    }, [sessionId, prepare]);
    return <div className="space-y-3">
        <div className="flex items-center gap-4 rounded-xl border border-blue-200 bg-[#f5faff] p-4">
            <span className="grid h-12 w-12 shrink-0 place-items-center rounded-full bg-blue-500 text-white"><Mic size={24}/></span>
            <div className="flex-1"><p className="text-sm font-bold">• Recording answer · {String(Math.floor(seconds / 60)).padStart(2, "0")}:{String(seconds % 60).padStart(2, "0")}</p><p role="status" className="mt-1 text-xs">{status}</p></div>
            <span aria-hidden="true" className="flex items-center gap-1">{[8,16,28,36,24,14,8].map((height, i) => <i key={i} style={{height}} className="w-1 rounded bg-blue-500"/>)}</span>
        </div>
        <div className="rounded-xl border border-blue-100 bg-[#f5faff] p-3"><p className="text-xs font-semibold text-blue-700">Live transcript</p><p aria-live="polite" className="mt-2 min-h-10 whitespace-pre-wrap text-sm">{answer || partial ? `${answer} ${partial}`.trim() : "Your spoken answer will appear here."}</p></div>
    </div>;
}
