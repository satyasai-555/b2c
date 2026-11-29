package org.welhire.b2c.interview.internal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import org.welhire.b2c.interview.internal.ai.dto.JdBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.ai.dto.RoleBasedQuestionGenerationRequest;
import org.welhire.b2c.interview.internal.model.InterviewSession;
import org.welhire.b2c.interview.internal.web.dto.InterviewSessionResponseDto;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface InterviewSessionMapper {

    RoleBasedQuestionGenerationRequest toRoleBasedRequest(
            InterviewSession session
    );

    JdBasedQuestionGenerationRequest toJdBasedRequest(
            InterviewSession session
    );

    InterviewSessionResponseDto toResponseDto(
            InterviewSession session
    );
}