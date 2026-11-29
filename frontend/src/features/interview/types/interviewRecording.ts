export type RecordingType = "AUDIO" | "VIDEO";
export type RecordingContentType =
    | "audio/webm" | "audio/mp4" | "audio/ogg"
    | "video/webm" | "video/mp4";
export type RecordingUploadRequest = { contentType: RecordingContentType };
export type RecordingUploadResponse = {
    recordingType: RecordingType;
    uploadUrl: string;
    contentType: RecordingContentType;
    expiresAt: string;
};
export type RecordingCompleteRequest = { sizeBytes: number; etag: string };
export type SpeechTokenResponse = {
    token: string;
    region: string;
    expiresAt: string;
    refreshAfter: string;
};
