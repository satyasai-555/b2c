/** Wire contracts from JdParsingRequest, ParsedJdResponseDto and UpdateJdRequestDto. */
export type JdTextParsingRequest = {
    jobDescriptionText: string;
};

export const JD_FIELD_LIMITS = {
    jobTitle: 200,
    companyName: 200,
    seniorityLevel: 100,
    yearsOfExperience: 100,
    workLocation: 200,
    workMode: 100
} as const;

export type JdEditableField = keyof typeof JD_FIELD_LIMITS;
export type UpdateJdRequest = Partial<Record<JdEditableField, string | null>>;
export type ParsedJdResponse = Record<JdEditableField, string | null> & {
    jdId: string;
    suggestedSkills: string[];
    alsoConsider: string[];
};

export const MAX_JD_TEXT_LENGTH = 20_000;
export const MAX_JD_FILE_BYTES = 5 * 1024 * 1024;
