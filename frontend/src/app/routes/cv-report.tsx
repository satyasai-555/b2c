import type { Route } from "./+types/cv-report";
import AnalysisReport from "../../features/report/AnalysisReport";

export function meta({}: Route.MetaArgs) {
  return [{ title: "CV Analysis Report | WelHire" }];
}

export default function CvReportRoute() {
  return <AnalysisReport />;
}
