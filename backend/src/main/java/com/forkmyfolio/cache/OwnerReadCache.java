package com.forkmyfolio.cache;

import com.forkmyfolio.dto.response.ProjectDto;
import com.forkmyfolio.dto.response.SkillDto;
import com.forkmyfolio.dto.response.UserSettingDto;
import com.forkmyfolio.mapper.ProjectMapper;
import com.forkmyfolio.mapper.SkillMapper;
import com.forkmyfolio.mapper.UserSettingMapper;
import com.forkmyfolio.model.Project;
import com.forkmyfolio.model.User;
import com.forkmyfolio.model.UserSkill;
import com.forkmyfolio.service.ProjectService;
import com.forkmyfolio.service.UserSkillService;
import com.forkmyfolio.service.impl.UserSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Cached DTO views for the authenticated owner's read endpoints.
 *
 * <p>Lives outside the service layer on purpose (NAG-01): the ArchUnit rules
 * forbid {@code ..service..} from depending on DTOs, while DTO mapping belongs
 * at the controller/HTTP boundary. These caches use the PRIMARY (Redis) cache
 * manager, so every backend replica shares the values and the app stays
 * stateless. Only DTOs are cached, never JPA entities (serializing entities
 * touches lazy relations outside a Hibernate session).
 *
 * <p>Every mutation that changes one of these views evicts the affected cache
 * (ProjectServiceImpl, SkillServiceImpl, UserSettingService, SettingServiceImpl
 * and RestoreServiceImpl).
 */
@Component
@RequiredArgsConstructor
public class OwnerReadCache {

    private final ProjectService projectService;
    private final UserSkillService userSkillService;
    private final UserSettingService userSettingService;
    private final ProjectMapper projectMapper;
    private final SkillMapper skillMapper;
    private final UserSettingMapper userSettingMapper;

    @Cacheable(value = "userProjectDtos", key = "#user.uuid")
    public List<ProjectDto> getProjectDtos(User user) {
        List<Project> projects = projectService.getProjectsForUser(user);
        Map<UUID, UserSkill> skillLookup = userSkillService.getUserSkillLookupMap(user);
        return projects.stream()
                .map(project -> projectMapper.toDto(project, skillLookup))
                .toList();
    }

    @Cacheable(value = "userSkillDtos", key = "#user.uuid")
    public List<SkillDto> getSkillDtos(User user) {
        return userSkillService.getAllSkillsForUser(user).stream()
                .map(skillMapper::toDetailDto)
                .filter(Objects::nonNull)
                .toList();
    }

    @Cacheable(value = "userSettingDtos", key = "#user.uuid")
    public List<UserSettingDto> getSettingDtos(User user) {
        return userSettingMapper.toDtoList(
                userSettingService.getAllGlobalSettings(),
                userSettingService.getUserOverrides(user));
    }
}
