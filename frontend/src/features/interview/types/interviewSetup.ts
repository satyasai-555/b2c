export type InterviewMode = "role" | "jd";

export type RoleSkillsRequest = {
    targetRole: string;
    minExperience: number;
    maxExperience: number | null;
};

export type RoleSkillsResponse = {
    suggestedSkills: string[];
    alsoConsider: string[];
};

export type JdParsingInput =
    | {
    type: "text";
    text: string;
}
    | {
    type: "file";
    file: File;
};

export type ParsedJdContext = {
    jdId: string;
    jobTitle: string | null;
    company: string | null;
    seniorityLevel: string | null;
    yearsOfExperience: string | null;
    workLocation: string | null;
    workMode: string | null;
    suggestedSkills: string[];
    alsoConsider: string[];
};