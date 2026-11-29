package org.welhire.b2c.interview.internal.document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Document(collection = "parsed_jds")
public class ParsedJdDocument {

    @Id
    private UUID jdId;

    // Internal candidate ownership
    private UUID candidateId;

    // JD submission type
    private SourceType sourceType;

    // Job information
    private String jobTitle;

    private String jobDesignation;

    private String department;

    private String yearsOfExperience;

    // Skills
    private List<String> hardSkills = List.of();

    private List<String> softSkills = List.of();

    private List<String> goodToHaveSkills = List.of();

    // Job requirements
    private List<String> responsibilities = List.of();

    private String educationQualification;

    private List<String> behavioralCompetencies = List.of();

    private String preferredQualifications;

    // Work information
    private String workLocation;

    private String contractType;

    private String workMode;

    private String workModeDesc;

    // Company information
    private String companyName;

    private String aboutCompany;

    private String aboutBusiness;

    private String industry;

    private String seniorityLevel;

    private String companySize;

    // Additional information
    private List<String> certifications = List.of();

    private String benefitsAndPerks;

    private String legalComplianceNotes;

    private String jobSummary;

    // AI-generated interview skill recommendations
    private List<String> suggestedSkills = List.of();

    private List<String> alsoConsider = List.of();

    // Fields manually provided by the candidate
    private Set<CandidateProvidedField> candidateProvidedFields =
            Set.of();

    // Audit timestamps
    private Instant createdAt;

    private Instant updatedAt;

    public enum SourceType {

        TEXT,

        FILE
    }

    public enum CandidateProvidedField {

        JOB_TITLE,

        COMPANY_NAME,

        SENIORITY_LEVEL,

        YEARS_OF_EXPERIENCE,

        WORK_LOCATION,

        WORK_MODE
    }
}