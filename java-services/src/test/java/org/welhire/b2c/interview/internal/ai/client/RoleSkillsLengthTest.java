package org.welhire.b2c.interview.internal.ai.client;

import org.junit.jupiter.api.Test;
import org.welhire.b2c.interview.exceptions.RoleSkillsException;
import org.welhire.b2c.interview.internal.ai.dto.RoleSkillsRequest;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class RoleSkillsLengthTest {
    private final RoleSkillsApi api = mock(RoleSkillsApi.class);
    private final RoleSkillsClient client = new RoleSkillsClient(api,
            URI.create("https://ai.example.test/ai/v1/interview/role-skills/suggestions"));

    @Test
    void rejectsTooShortRoleAfterCollapsingSpaces() {
        RoleSkillsException error = assertThrows(RoleSkillsException.class,
                () -> client.recommendSkills(new RoleSkillsRequest("  A   ", 0, null)));
        assertThat(error.getCode()).isEqualTo(RoleSkillsException.Code.INVALID_REQUEST);
        verifyNoInteractions(api);
    }

    @Test
    void rejectsTooLongRole() {
        RoleSkillsException error = assertThrows(RoleSkillsException.class,
                () -> client.recommendSkills(new RoleSkillsRequest("X".repeat(121), 0, null)));
        assertThat(error.getCode()).isEqualTo(RoleSkillsException.Code.INVALID_REQUEST);
        verifyNoInteractions(api);
    }
}
