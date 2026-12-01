export type InterviewStatus = "CREATED" | "RECORDING" | "UPLOAD_PENDING" | "UPLOADED" | "PROCESSING" | "READY" | "FAILED";
export type InterviewRecord = {
  id: string; candidateId: string; role: string; configuration: Record<string, unknown>; status: InterviewStatus;
  startedAt: string; completedAt: string | null; durationSeconds: number | null; blobName: string | null;
  contentType: string | null; fileSizeBytes: number | null; uploadStatus: "PENDING" | "UPLOADED" | "FAILED";
  processingStatus: "PENDING" | "PROCESSING" | "READY" | "FAILED"; failureReason: string | null;
  createdAt: string; updatedAt: string;
};
