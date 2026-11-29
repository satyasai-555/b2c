import SkillSelector from "./SkillSelector";
import type { RoleSkillsRequest } from "../types/interviewSetup";

type RoleBasedSetupProps = {
    roleContext: RoleSkillsRequest | null;
    selectedSkills: string[];
    alsoConsider: string[];
    loading: boolean;
    disabled?: boolean;
    error: string | null;
    onSkillsChange: (skills: string[]) => void;
    onRetry: () => void;
};

export default function RoleBasedSetup({
                                           roleContext,
                                           selectedSkills,
                                           alsoConsider,
                                           loading,
                                           disabled = false,
                                           error,
                                           onSkillsChange,
                                           onRetry,
                                       }: RoleBasedSetupProps) {
    if (loading) {
        return (
            <section
                aria-busy="true"
                className="rounded-2xl border border-[#dce3ef] bg-white p-6 sm:p-8"
            >
                <div className="flex items-center gap-3">
                    <span className="h-5 w-5 animate-spin rounded-full border-2 border-brand border-t-transparent" />

                    <h2 className="text-lg font-bold text-[#202052]">
                        Preparing your interview skills
                    </h2>
                </div>

                <p className="mt-3 text-sm text-slate-600">
                    Finding relevant skills based on your target role
                    and experience.
                </p>
            </section>
        );
    }

    if (error) {
        return (
            <section className="rounded-2xl border border-red-200 bg-white p-6 sm:p-8">
                <h2 className="text-lg font-bold text-[#202052]">
                    Unable to load interview skills
                </h2>

                <p role="alert" className="mt-3 text-sm text-red-600">
                    {error}
                </p>

                <button
                    type="button"
                    disabled={disabled}
                    onClick={onRetry}
                    className="mt-5 rounded-xl bg-brand px-5 py-3 text-sm font-semibold text-white"
                >
                    Try again
                </button>
            </section>
        );
    }

    if (!roleContext) {
        return (
            <section className="rounded-2xl border border-[#dce3ef] bg-white p-6 sm:p-8">
                <h2 className="text-xl font-bold text-[#202052]">
                    Target role unavailable
                </h2>

                <p className="mt-3 text-sm leading-7 text-slate-600">
                    Your target role and experience information are
                    required to recommend interview skills.
                </p>

                <p className="mt-2 text-sm text-slate-600">
                    Alternatively, you can practise using a job
                    description.
                </p>
            </section>
        );
    }

    return (
        <SkillSelector
            title={`Suggested skills for ${roleContext.targetRole}`}
            selectedSkills={selectedSkills}
            alsoConsider={alsoConsider}
            onSkillsChange={onSkillsChange}
            maxSkills={15}
            disabled={disabled}
        />
    );
}