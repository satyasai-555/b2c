import type { Request, Response } from "express";
import { InterviewService } from "./interview.service.js";
export const interviewController = (service = new InterviewService()) => ({
  create: async (req: Request, res: Response) => res.status(201).json({ success: true, data: await service.create(String(req.header("x-candidate-id")), req.body) }),
  uploadUrl: async (req: Request, res: Response) => res.json({ success: true, data: await service.uploadUrl(String(req.header("x-candidate-id")), String(req.params.interviewId), String(req.body.contentType || "video/webm")) }),
  complete: async (req: Request, res: Response) => res.json({ success: true, data: await service.complete(String(req.header("x-candidate-id")), String(req.params.interviewId), req.body) }),
  get: async (req: Request, res: Response) => res.json({ success: true, data: await service.get(String(req.header("x-candidate-id")), String(req.params.interviewId)) }),
});
