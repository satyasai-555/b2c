import { Link } from "react-router";
import { useKeycloak } from "../../components/auth/KeycloakProvider";
import { useCvAnalysis } from "../../features/cv/CvAnalysisContext";
import InterviewSetupPage from "../../features/interview/InterviewSetupPage";
import { buildLocalCandidateContext } from "../../features/interview/localCandidateContext";

export function meta() {
  return [
    { title: "Interview Setup | WelHire" },
    {
      name: "description",
      content: "Configure your role-based or job-description-based interview.",
    },
  ];
}

export default function InterviewSetupRoute() {
  const auth = useKeycloak();
  const { cvId, uploadPhase, answers } = useCvAnalysis();

  // Keep the existing authentication guard for guests and pending login.
  if (!auth.ready || !auth.authenticated || !auth.subject) {
    return <InterviewSetupPage />;
  }

  // Temporary development-only bridge. Replace with a server-verified
  // candidate/CV context once the Node and Java association is available.
  if (!import.meta.env.DEV || import.meta.env.VITE_LOCAL_INTERVIEW_CONTEXT !== "true") {
    return <main className="wrap py-16">
      <h1 className="heading">Interview setup</h1>
      <p role="status">Your authenticated candidate CV context is not available yet.</p>
      <Link to="/" className="primary mt-6">Return home</Link>
    </main>;
  }

  const context = buildLocalCandidateContext(cvId, uploadPhase, answers);
  if (!context) {
    return <main className="wrap py-16">
      <h1 className="heading">Upload your CV first</h1>
      <p role="status">A successfully parsed CV is required to configure an interview.</p>
      <Link to="/cv-analysis" className="primary mt-6">Analyze my CV</Link>
    </main>;
  }

  return <>
    <p className="wrap py-2 text-xs text-muted" role="status">
      Local test mode: use only your own disposable test CV.
      {!context.roleContext && <> Select a supported role and experience range in <Link to="/cv-analysis/questions" className="underline">CV goals</Link> for role-based practice, or use JD-based practice.</>}
    </p>
    <InterviewSetupPage candidateContext={context} />
  </>;
}
