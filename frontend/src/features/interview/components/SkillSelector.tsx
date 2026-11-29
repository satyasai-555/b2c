import { useRef, useState } from "react";
import { Plus, Search, X } from "lucide-react";

type SkillSelectorProps = {
    title: string;
    selectedSkills: string[];
    alsoConsider: string[];
    onSkillsChange: (skills: string[]) => void;
    maxSkills?: number;
    disabled?: boolean;
};

export default function SkillSelector({
                                          title,
                                          selectedSkills,
                                          alsoConsider,
                                          onSkillsChange,
                                          maxSkills = 15,
                                          disabled = false,
                                      }: SkillSelectorProps) {
    const [skillInput, setSkillInput] = useState("");
    const [skillError, setSkillError] = useState("");

    const skillInputRef = useRef<HTMLInputElement>(null);

    const availableSuggestions = alsoConsider.filter(
        (suggestion) =>
            !selectedSkills.some(
                (skill) =>
                    skill.toLowerCase() === suggestion.toLowerCase()
            )
    );

    function addSkill(value: string) {
        if (disabled) return;

        const skill = value.trim().replace(/\s+/g, " ");

        if (!skill) {
            setSkillError("Enter a skill to add.");
            skillInputRef.current?.focus();
            return;
        }

        if (skill.length > 60) {
            setSkillError("Keep the skill name within 60 characters.");
            return;
        }

        if (
            selectedSkills.some(
                (existing) =>
                    existing.toLowerCase() === skill.toLowerCase()
            )
        ) {
            setSkillError("This skill is already selected.");
            return;
        }

        if (selectedSkills.length >= maxSkills) {
            setSkillError(`You can select up to ${maxSkills} skills.`);
            return;
        }

        onSkillsChange([...selectedSkills, skill]);
        setSkillInput("");
        setSkillError("");
    }

    function removeSkill(skill: string) {
        if (disabled) return;

        onSkillsChange(
            selectedSkills.filter((item) => item !== skill)
        );

        setSkillError("");
    }

    return (
        <section className="rounded-2xl border border-[#dce3ef] bg-white p-6 sm:p-8">
            <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                    <h2 className="text-xl font-bold tracking-tight text-[#202052]">
                        {title}
                    </h2>

                    <p className="mt-2 text-sm leading-7 text-slate-600">
                        Remove any you don't want tested, or add your own.
                    </p>
                </div>

                <span
                    aria-live="polite"
                    className="rounded-full border border-violet-100 bg-violet-50 px-3 py-1.5 text-xs font-semibold text-brand"
                >
          {selectedSkills.length} skills configured
        </span>
            </div>

            <fieldset disabled={disabled}>
                <legend className="sr-only">Configure interview skills</legend>

                {/* Selected skills */}
                <ul
                    aria-label="Selected skills"
                    className="my-7 flex min-h-24 flex-wrap content-start gap-3"
                >
                    {selectedSkills.map((skill) => (
                        <li
                            key={skill}
                            className="inline-flex items-center gap-2 rounded-full border border-violet-100 bg-violet-50 px-4 py-2 text-sm font-medium text-brand"
                        >
                            {skill}

                            <button
                                type="button"
                                aria-label={`Remove ${skill}`}
                                onClick={() => removeSkill(skill)}
                                className="rounded-full p-0.5 text-brand/70 transition hover:bg-violet-200 hover:text-brand"
                            >
                                <X size={15} />
                            </button>
                        </li>
                    ))}

                    {selectedSkills.length === 0 && (
                        <li className="w-full rounded-xl border border-dashed border-[#dce3ef] p-5 text-sm text-muted">
                            Add at least one skill to configure your interview.
                        </li>
                    )}
                </ul>

                {/* Custom skill input */}
                <form
                    onSubmit={(event) => {
                        event.preventDefault();
                        addSkill(skillInput);
                    }}
                >
                    <div className="flex gap-3">
                        <div className="relative min-w-0 flex-1">
                            <Search
                                size={20}
                                aria-hidden="true"
                                className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-slate-500"
                            />

                            <input
                                ref={skillInputRef}
                                value={skillInput}
                                aria-label="Add a skill or domain competency"
                                aria-invalid={Boolean(skillError)}
                                onChange={(event) => {
                                    setSkillInput(event.target.value);
                                    setSkillError("");
                                }}
                                maxLength={60}
                                placeholder="Add a skill or domain competency..."
                                className="w-full rounded-xl border border-[#dce3ef] bg-slate-50 py-3.5 pl-12 pr-4 text-sm text-[#202052] outline-none transition focus:border-brand focus:ring-4 focus:ring-brand/10"
                            />
                        </div>

                        <button
                            type="submit"
                            className="rounded-xl bg-slate-100 px-5 text-sm font-bold transition hover:bg-violet-100 hover:text-brand"
                        >
                            Add
                        </button>
                    </div>

                    {skillError && (
                        <p role="alert" className="mt-3 text-sm text-red-600">
                            {skillError}
                        </p>
                    )}
                </form>

                {/* Additional AI-recommended skills */}
                {availableSuggestions.length > 0 && (
                    <div className="mt-7 flex flex-wrap items-center gap-2.5">
            <span className="mr-1 text-xs font-semibold tracking-wide text-slate-600">
              Also consider:
            </span>

                        {availableSuggestions.map((skill) => (
                            <button
                                key={skill}
                                type="button"
                                onClick={() => addSkill(skill)}
                                className="inline-flex items-center gap-1.5 rounded-full bg-gray-100 px-3 py-1.5 text-xs font-semibold text-slate-600 transition hover:bg-violet-100 hover:text-brand"
                            >
                                <Plus size={13} className="text-cyan-700" />
                                {skill}
                            </button>
                        ))}
                    </div>
                )}
            </fieldset>
        </section>
    );
}