package org.welhire.b2c.interview.internal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;
import org.welhire.b2c.interview.internal.ai.dto.JdParsingResponse;
import org.welhire.b2c.interview.internal.document.ParsedJdDocument;
import org.welhire.b2c.interview.internal.web.dto.ParsedJdResponseDto;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface JdParsingMapper {

    @Mapping(target = "jdId", source = "jdId")
    @Mapping(target = "candidateId", source = "candidateId")
    @Mapping(target = "sourceType", source = "sourceType")
    @Mapping(target = "createdAt", source = "createdAt")
    @Mapping(target = "updatedAt", source = "createdAt")
    @Mapping(target = "candidateProvidedFields", ignore = true)

    @Mapping(
            target = "hardSkills",
            source = "response.hardSkills",
            qualifiedByName = "normalizeList"
    )
    @Mapping(
            target = "softSkills",
            source = "response.softSkills",
            qualifiedByName = "normalizeList"
    )
    @Mapping(
            target = "goodToHaveSkills",
            source = "response.goodToHaveSkills",
            qualifiedByName = "normalizeList"
    )
    @Mapping(
            target = "responsibilities",
            source = "response.responsibilities",
            qualifiedByName = "normalizeList"
    )
    @Mapping(
            target = "behavioralCompetencies",
            source = "response.behavioralCompetencies",
            qualifiedByName = "normalizeList"
    )
    @Mapping(
            target = "certifications",
            source = "response.certifications",
            qualifiedByName = "normalizeList"
    )
    ParsedJdDocument toDocument(
            JdParsingResponse response,
            UUID jdId,
            UUID candidateId,
            ParsedJdDocument.SourceType sourceType,
            Instant createdAt
    );

    ParsedJdResponseDto toResponseDto(
            ParsedJdDocument document
    );

    default String normalizeText(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.strip();
    }

    @Named("normalizeList")
    default List<String> normalizeList(List<String> values) {

        if (values == null || values.isEmpty()) {
            return List.of();
        }

        return values.stream()
                .filter(Objects::nonNull)
                .filter(value -> !value.isBlank())
                .map(String::strip)
                .toList();
    }

}