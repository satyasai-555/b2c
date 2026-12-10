import { useEffect, useMemo, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router";
import { useKeycloak } from "../../components/auth/KeycloakProvider";
import InterviewNavigationGuard from "./safety/InterviewNavigationGuard";

import Footer from "../landing/LandingComponents/Footer";
import InterviewHeader from "../../components/layout/InterviewHeader";

import InterviewModeSelector from "./components/InterviewModeSelector";
import RoleBasedSetup from "./components/RoleBasedSetup";
import JdBasedSetup from "./components/JdBasedSetup";
import InterviewSessionSummary from "./components/InterviewSessionSummary";

import type {
  InterviewMode,
  RoleSkillsRequest,
  JdParsingInput,
} from "./types/interviewSetup";
import { InterviewApiError, interviewApiClient } from "../../services/interviewApiClient.ts";
import { isObjectId } from "../../lib/identifiers";
import { buildSetupRequest, configuredSessionId, normalizeRoleContext, normalizeSkills } from "./setupRequest";
import type { InterviewCandidateContext } from "./setupRequest";
import type { ParsedJdResponse, JdEditableField } from "./types/interviewJd";
import { mapJdContext, buildJdPatch, confirmJdPatch, canEditJdField } from "./jdContext";
import type { JdDraft } from "./jdContext";

// Candidate context is supplied by the candidate integration.
export type InterviewSetupDependencies = {
  candidateContext?: InterviewCandidateContext | null;
};

export default function InterviewSetupPage(dependencies: InterviewSetupDependencies = {}) {
  const auth = useKeycloak();
  const [signInError, setSignInError] = useState("");
  // Discard setup state when the candidate or supplied CV/role context changes.
  const context = dependencies.candidateContext;
  const key = JSON.stringify([auth.subject,
    context?.cvId, context?.roleContext?.targetRole,
    context?.roleContext?.minExperience, context?.roleContext?.maxExperience]);
  if (!auth.ready) return <main className="wrap py-16"><p role="status">Restoring your sign-in…</p></main>;
  if (!auth.authenticated || !auth.subject) return <main className="grid min-h-screen place-items-center bg-slate-50 p-6"><section role="alertdialog" aria-labelledby="setup-signin-title" className="w-full max-w-lg rounded-2xl border border-indigo-100 bg-white p-7 shadow-lg"><h1 id="setup-signin-title" className="text-xl font-bold">Continue your interview setup</h1><p className="my-4 text-sm">Your sign-in is unavailable. Sign in again to restore your saved job description and continue setup.</p>{signInError && <p role="alert" className="mb-4 text-sm text-red-700">{signInError}</p>}<div className="flex flex-wrap gap-3"><button className="primary" onClick={() => void auth.login().catch(() => setSignInError("Unable to open sign-in. Please try again."))}>Sign in and continue</button><Link to="/" className="rounded-xl border border-indigo-200 px-5 py-3">Return home</Link></div></section></main>;
  return <InterviewSetupContent key={key} {...dependencies} />;
}

function InterviewSetupContent({ candidateContext }: InterviewSetupDependencies) {
  const auth = useKeycloak();
  const draftKey = `welhire:jd-setup:${auth.subject}:${candidateContext?.cvId ?? ""}`;
  const [savedJd] = useState<{id: string; skills: string[]} | null>(() => {
    try {
      const saved = JSON.parse(sessionStorage.getItem(draftKey) || "null");
      return saved && isObjectId(saved.id) && Array.isArray(saved.skills) && saved.skills.every((s: unknown) => typeof s === "string") ? saved : null;
    } catch { return null; }
  });
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const practiceSkill = searchParams.get("practiceSkill")?.trim() || "";

  // Interview mode
  const [mode, setMode] = useState<InterviewMode>(savedJd ? "jd" : "role");

  const targetRole = candidateContext?.roleContext?.targetRole;
  const minExperience = candidateContext?.roleContext?.minExperience;
  const maxExperience = candidateContext?.roleContext?.maxExperience;
  const roleContext = useMemo(() => targetRole === undefined || minExperience === undefined || maxExperience === undefined
          ? null : normalizeRoleContext({ targetRole, minExperience, maxExperience }),
      [targetRole, minExperience, maxExperience]);

  const [roleSkills, setRoleSkills] =
      useState<string[]>([]);

  const [roleSuggestions, setRoleSuggestions] =
      useState<string[]>([]);

  const [roleLoading, setRoleLoading] =
      useState(false);

  const [roleError, setRoleError] =
      useState<string | null>(null);

  const [roleRetryVersion, setRoleRetryVersion] =
      useState(0);

  // JD-based setup
  const [jd, setJd] = useState<ParsedJdResponse | null>(null);
  const parsedJd = jd ? mapJdContext(jd) : null;
  const [jdDraft, setJdDraft] = useState<JdDraft>({});
  const [confirmedFields, setConfirmedFields] = useState<JdEditableField[]>([]);
  const [jdNeedsRefresh, setJdNeedsRefresh] = useState(false);
  const jdDirty = Object.keys(jdDraft).length > 0;

  const [jdSkills, setJdSkills] =
      useState<string[]>([]);

  const [jdLoading, setJdLoading] = useState(false);

  const [jdError, setJdError] =
      useState<string | null>(null);

  const [setupLoading, setSetupLoading] = useState(false);
  const [creationUncertain, setCreationUncertain] = useState(false);
  const createRequest = useRef<AbortController | null>(null);
  const allowedNavigation = useRef<string | null>(null);
  const jdRequest = useRef<AbortController | null>(null);

  useEffect(() => () => {
    createRequest.current?.abort();
    jdRequest.current?.abort();
  }, []);

  const [setupError, setSetupError] =
      useState<string | null>(null);

  const [notice, setNotice] =
      useState<string | null>(null);

  // Persist only the owner-scoped identifier and selected skills. Restore the
  // actual parsed fields through Java rather than trusting browser storage.
  useEffect(() => {
    if (!savedJd) return;
    const controller = new AbortController();
    jdRequest.current = controller;
    setJdLoading(true);
    void interviewApiClient.getJd(savedJd.id, controller.signal).then(result => {
      if (controller.signal.aborted) return;
      setJd(result);
      setJdSkills(savedJd.skills.length ? normalizeSkills(savedJd.skills).slice(0, 15) : mapJdContext(result).suggestedSkills);
    }).catch(error => {
      if (!controller.signal.aborted) setJdError(error instanceof InterviewApiError ? error.message : "Unable to restore your saved JD. Please try parsing again.");
    }).finally(() => {
      if (jdRequest.current === controller) jdRequest.current = null;
      if (!controller.signal.aborted) setJdLoading(false);
    });
    return () => controller.abort();
  }, [savedJd]);

  useEffect(() => {
    if (!jd || mode !== "jd") return;
    try { sessionStorage.setItem(draftKey, JSON.stringify({id: jd.jdId, skills: jdSkills})); } catch { /* Storage may be disabled. */ }
  }, [jd, jdSkills, mode, draftKey]);

  useEffect(() => {

    if (!roleContext) {
      setRoleSkills([]);
      setRoleSuggestions([]);
      setRoleLoading(false);
      setRoleError(null);
      return;
    }

    const controller = new AbortController();

    async function loadRoleSkills(
        context: RoleSkillsRequest
    ) {

      setRoleLoading(true);
      setRoleError(null);
      setRoleSkills([]);
      setRoleSuggestions([]);

      try {

        const response =
            await interviewApiClient.recommendRoleSkills(
                context,
                controller.signal
            );

        if (controller.signal.aborted) return;

        const suggested = normalizeSkills(response.suggestedSkills);
        const focus = [...suggested, ...normalizeSkills(response.alsoConsider)].find(skill => skill.toLowerCase() === practiceSkill.toLowerCase());
        setRoleSkills(focus ? [focus, ...suggested.filter(skill => skill !== focus)].slice(0, 15) : suggested.slice(0, 15));

        setRoleSuggestions(normalizeSkills(response.alsoConsider));

      } catch (error) {

        if (controller.signal.aborted) return;

        setRoleError(
            error instanceof InterviewApiError
                ? error.message
                : "Unable to load recommended skills."
        );

      } finally {

        if (!controller.signal.aborted) {
          setRoleLoading(false);
        }

      }
    }

    void loadRoleSkills(roleContext);

    return () => controller.abort();

  }, [roleContext, roleRetryVersion, practiceSkill]);

  // Derived values
  const selectedSkills =
      mode === "role" ? roleSkills : jdSkills;

  const interviewTitle =
      mode === "role"
          ? roleContext
              ? `${roleContext.targetRole} interview`
              : null
          : parsedJd?.jobTitle?.trim()
              ? `${parsedJd.jobTitle} interview`
              : null;

  const request = buildSetupRequest(mode, candidateContext, parsedJd, selectedSkills);
  const busy = setupLoading || jdLoading;
  const canContinue = request !== null && !busy && !creationUncertain &&
      !(mode === "role" ? roleLoading : jdLoading) &&
      !(mode === "role" ? roleError : jdError || jdDirty || jdNeedsRefresh);

  function changeMode(nextMode: InterviewMode) {
    if (createRequest.current || jdRequest.current || creationUncertain) return;
    setMode(nextMode);
    setSetupError(null);
    setNotice(null);
  }

  function handleRoleRetry() {

    if (!roleContext || roleLoading || createRequest.current || creationUncertain) return;

    setRoleRetryVersion(
        previous => previous + 1
    );
  }

  async function handleJdParse(input: JdParsingInput) {
    if (jdRequest.current || createRequest.current || creationUncertain) return;
    const controller = new AbortController();
    jdRequest.current = controller;
    setJdLoading(true);
    setJdError(null);
    setJd(null);
    setJdDraft({});
    setConfirmedFields([]);
    setJdNeedsRefresh(false);
    setJdSkills([]);
    try {
      const result = input.type === "text"
          ? await interviewApiClient.parseJdText({ jobDescriptionText: input.text }, controller.signal)
          : await interviewApiClient.parseJdFile(input.file, controller.signal);
      if (controller.signal.aborted) return;
      setJd(result);
      setJdSkills(mapJdContext(result).suggestedSkills);
    } catch (error) {
      if (!controller.signal.aborted) {
        const uncertain = !(error instanceof InterviewApiError) || error.status >= 500 ||
            error.code === "NETWORK_ERROR" || error.code === "INVALID_RESPONSE";
        setJdError(uncertain ? "JD parsing could not be confirmed. Reading again may create another saved JD."
            : error.message);
      }
    } finally {
      if (jdRequest.current === controller) jdRequest.current = null;
      if (!controller.signal.aborted) setJdLoading(false);
    }
  }

  function editJd(field: JdEditableField, value: string) {
    if (!jd || jdNeedsRefresh || jdRequest.current || createRequest.current || creationUncertain ||
        !canEditJdField(jd, field, confirmedFields)) return;
    setJdDraft(previous => {
      const next = { ...previous };
      if (value === (jd[field] ?? "")) delete next[field];
      else next[field] = value;
      return next;
    });
    setJdError(null);
  }

  function discardJdDraft() {
    if (jdRequest.current || createRequest.current || creationUncertain || jdNeedsRefresh) return;
    setJdDraft({});
    setJdError(null);
  }

  async function saveJd() {
    if (!jd || jdNeedsRefresh || jdRequest.current || createRequest.current || creationUncertain) return;
    let patch;
    try {
      patch = buildJdPatch(jd, jdDraft, confirmedFields);
    } catch (error) {
      setJdError(error instanceof Error ? error.message : "Invalid JD details.");
      return;
    }
    if (!Object.keys(patch).length) { discardJdDraft(); return; }
    const controller = new AbortController();
    jdRequest.current = controller;
    setJdLoading(true);
    setJdError(null);
    try {
      const result = await interviewApiClient.updateJd(jd.jdId, patch, controller.signal);
      if (controller.signal.aborted) return;
      const confirmed = confirmJdPatch(jd, result, patch, confirmedFields);
      setJd(result);
      setConfirmedFields(confirmed);
      setJdDraft({});
    } catch (error) {
      if (controller.signal.aborted) return;
      if (error instanceof InterviewApiError && error.status === 404) {
        setJd(null); setJdSkills([]); setJdDraft({}); setConfirmedFields([]);
      } else if (!(error instanceof InterviewApiError) || error.status >= 500 || error.status === 409 ||
          error.code === "NETWORK_ERROR" || error.code === "INVALID_RESPONSE") {
        setJdNeedsRefresh(true);
      }
      setJdError(error instanceof InterviewApiError ? error.message : "JD update could not be confirmed. Reload saved details.");
    } finally {
      if (jdRequest.current === controller) jdRequest.current = null;
      if (!controller.signal.aborted) setJdLoading(false);
    }
  }

  async function reloadJd() {
    if (!jd || jdRequest.current || createRequest.current || creationUncertain) return;
    const controller = new AbortController();
    jdRequest.current = controller;
    setJdLoading(true);
    try {
      const result = await interviewApiClient.getJd(jd.jdId, controller.signal);
      if (controller.signal.aborted) return;
      setJd(result);
      setJdDraft({});
      // GET does not expose provenance. Never infer it from matching values.
      setConfirmedFields([]);
      setJdNeedsRefresh(false);
      setJdError(null);
    } catch (error) {
      if (controller.signal.aborted) return;
      if (error instanceof InterviewApiError && error.status === 404) {
        setJd(null); setJdSkills([]); setJdDraft({}); setConfirmedFields([]); setJdNeedsRefresh(false);
      }
      setJdError(error instanceof InterviewApiError ? error.message : "Unable to reload saved JD details.");
    } finally {
      if (jdRequest.current === controller) jdRequest.current = null;
      if (!controller.signal.aborted) setJdLoading(false);
    }
  }

  function handleChangeJd() {
    if (createRequest.current || jdRequest.current || creationUncertain) return;
    try { sessionStorage.removeItem(draftKey); } catch { /* Storage may be disabled. */ }
    setJd(null);
    setJdDraft({});
    setConfirmedFields([]);
    setJdNeedsRefresh(false);
    setJdSkills([]);
    setJdError(null);
    setSetupError(null);
  }

  async function handleStart() {
    if (!canContinue || !request || createRequest.current || jdRequest.current) return;
    const controller = new AbortController();
    createRequest.current = controller;
    setSetupLoading(true);
    setSetupError(null);
    try {
      const session = await interviewApiClient.createSession(request, controller.signal);
      if (controller.signal.aborted) return;
      const id = configuredSessionId(session, request);
      try { sessionStorage.removeItem(draftKey); } catch { /* Storage may be disabled. */ }
      const destination = `/interview/ready?interviewSessionId=${encodeURIComponent(id)}`;
      allowedNavigation.current = destination;
      navigate(destination);
    } catch (error) {
      if (controller.signal.aborted) return;
      const uncertain = !(error instanceof InterviewApiError) ||
          error.code === "NETWORK_ERROR" || error.code === "INVALID_RESPONSE" || error.status >= 500;
      setCreationUncertain(uncertain);
      setSetupError(uncertain
          ? "Interview creation could not be confirmed. It may already exist. Check with support before creating another interview."
          : error instanceof InterviewApiError ? error.message : "Unable to create the interview.");
    } finally {
      if (createRequest.current === controller) createRequest.current = null;
      if (!controller.signal.aborted) setSetupLoading(false);
    }
  }

  return (
      <div className="min-h-screen bg-white text-[#202052]">
        <InterviewNavigationGuard active={busy || creationUncertain || jdDirty || jdNeedsRefresh} allow={allowedNavigation} />
        <InterviewHeader
            onRefer={() => navigate("/refer")}
        />

        <main className="mx-auto max-w-400 px-5 pb-16 pt-10 sm:px-8 lg:px-10 lg:pt-14">
          <div className="mb-8">
            <p className="mb-3 text-xs font-bold tracking-[0.16em] text-brand">
              YOUR NEXT OPPORTUNITY STARTS HERE
            </p>

            <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">
              Set up your interview
            </h1>

            <p className="mt-3 max-w-2xl text-sm leading-7 text-muted sm:text-base">
              Choose how you want to practice and the skills
              you want to focus on.
            </p>
          </div>

          <div className="grid items-start gap-7 lg:grid-cols-[minmax(0,1.8fr)_minmax(320px,1fr)]">
            <div className="min-w-0 space-y-6">
              <InterviewModeSelector
                  mode={mode}
                  targetRole={
                      roleContext?.targetRole || "your target role"
                  }
                  disabled={busy || creationUncertain}
                  onModeChange={changeMode}
              />

              {/* Keep role-based state mounted */}
              <div hidden={mode !== "role"}>
                <RoleBasedSetup
                    roleContext={roleContext}
                    selectedSkills={roleSkills}
                    alsoConsider={roleSuggestions}
                    loading={roleLoading}
                    error={roleError}
                    disabled={busy || creationUncertain}
                    onSkillsChange={setRoleSkills}
                    onRetry={handleRoleRetry}
                />
              </div>

              {/* Preserve JD input when switching modes */}
              <div hidden={mode !== "jd"}>
                <JdBasedSetup
                    parsedJd={parsedJd}
                    selectedSkills={jdSkills}
                    loading={jdLoading}
                    error={jdError}
                    disabled={setupLoading || creationUncertain}
                    jd={jd}
                    draft={jdDraft}
                    confirmedFields={confirmedFields}
                    needsRefresh={jdNeedsRefresh}
                    onEdit={editJd}
                    onSave={() => void saveJd()}
                    onDiscard={discardJdDraft}
                    onReload={() => void reloadJd()}
                    onParse={handleJdParse}
                    onSkillsChange={setJdSkills}
                    onChangeJd={handleChangeJd}
                />
              </div>
            </div>

            <div className="space-y-4 lg:sticky lg:top-6">
              <InterviewSessionSummary
                  mode={mode}
                  interviewTitle={interviewTitle}
                  skillCount={selectedSkills.length}
                  canContinue={canContinue}
                  loading={setupLoading}
                  onStart={handleStart}
              />

              {!isObjectId(candidateContext?.cvId) && (
                  <p role="status" className="rounded-xl border border-slate-200 p-4 text-sm text-slate-600">
                    Your candidate CV is not available yet. Interview creation requires an associated CV.
                  </p>
              )}
              {mode === "jd" && parsedJd && !parsedJd.jobTitle?.trim() && (
                  <p role="status" className="rounded-xl border border-slate-200 p-4 text-sm text-slate-600">
                    A saved job title is required to continue. Enter a missing title above, or change the JD if the title is read-only.
                  </p>
              )}
              {setupError && (
                  <p
                      role="alert"
                      className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-600"
                  >
                    {setupError}
                  </p>
              )}

              {notice && (
                  <p
                      role="status"
                      className="rounded-xl border border-violet-100 bg-violet-50 p-4 text-sm text-brand"
                  >
                    {notice}
                  </p>
              )}
            </div>
          </div>
        </main>

        <Footer
            onAction={(title) => {
              setNotice(
                  `${title} is not available at the moment.`
              );

              window.scrollTo({
                top: 0,
                behavior: "smooth",
              });
            }}
        />
      </div>
  );
}
