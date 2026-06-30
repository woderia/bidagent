package com.openbidagent.service;

import com.openbidagent.exception.AppException;
import com.openbidagent.model.dto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 任务管理服务，提供 CRUD 操作。
 */
@Slf4j
@Service
public class TaskManager {

    private final JdbcTemplate jdbcTemplate;

    public TaskManager(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<TaskDto> TASK_ROW_MAPPER = (ResultSet rs, int rowNum) -> {
        TaskDto dto = new TaskDto();
        dto.setId(rs.getString("id"));
        dto.setName(rs.getString("name"));
        dto.setCurrentStep(rs.getInt("current_step"));
        dto.setFileContent(rs.getString("file_content"));
        dto.setProjectOverview(rs.getString("project_overview"));
        dto.setTechRequirements(rs.getString("tech_requirements"));
        dto.setOutlineData(rs.getString("outline_data"));
        dto.setContentById(rs.getString("content_by_id"));
        dto.setSelectedTemplate(rs.getString("selected_template"));
        dto.setCreatedAt(rs.getString("created_at"));
        dto.setUpdatedAt(rs.getString("updated_at"));
        return dto;
    };

    /**
     * 创建新任务。
     */
    public TaskDto createTask(String name) {
        String id = UUID.randomUUID().toString();
        String now = Instant.now().toString();
        String taskName = (name != null && !name.isBlank()) ? name : "未命名任务";

        jdbcTemplate.update(
            "INSERT INTO tasks (id, name, current_step, file_content, project_overview, tech_requirements, outline_data, content_by_id, selected_template, created_at, updated_at) VALUES (?, ?, 0, '', '', '', '', '', '', ?, ?)",
            id, taskName, now, now
        );

        log.info("创建任务: {} ({})", taskName, id);
        return getTask(id);
    }

    /**
     * 获取任务列表（摘要，不含大字段）。
     */
    public List<TaskSummaryDto> listTasks() {
        List<TaskDto> tasks = jdbcTemplate.query(
            "SELECT * FROM tasks ORDER BY updated_at DESC",
            TASK_ROW_MAPPER
        );

        ObjectMapper mapper = new ObjectMapper();
        List<TaskSummaryDto> summaries = new ArrayList<>();
        for (TaskDto t : tasks) {
            TaskSummaryDto s = new TaskSummaryDto();
            s.setId(t.getId());
            s.setName(t.getName());
            s.setCurrentStep(t.getCurrentStep());
            s.setCreatedAt(t.getCreatedAt());
            s.setUpdatedAt(t.getUpdatedAt());
            s.setHasFile(t.getFileContent() != null && !t.getFileContent().isEmpty());
            s.setHasOverview(t.getProjectOverview() != null && !t.getProjectOverview().isEmpty());
            s.setHasOutline(t.getOutlineData() != null && !t.getOutlineData().isEmpty());
            s.setHasContent(hasActualContent(t.getContentById(), mapper));
            summaries.add(s);
        }
        return summaries;
    }

    /**
     * 判断 content_by_id 是否包含实际章节内容（非空 JSON 对象）。
     */
    private boolean hasActualContent(String contentById, ObjectMapper mapper) {
        if (contentById == null || contentById.isEmpty()) {
            return false;
        }
        try {
            Map<?, ?> map = mapper.readValue(contentById, Map.class);
            return !map.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 获取任务详情。
     */
    public TaskDto getTask(String id) {
        List<TaskDto> results = jdbcTemplate.query(
            "SELECT * FROM tasks WHERE id = ?",
            TASK_ROW_MAPPER,
            id
        );
        if (results.isEmpty()) {
            throw new AppException("任务不存在: " + id, 404);
        }
        return results.get(0);
    }

    /**
     * 更新任务（只更新非 null 字段）。
     */
    public TaskDto updateTask(String id, UpdateTaskRequest req) {
        // 确保任务存在
        getTask(id);

        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (req.getName() != null) {
            sets.add("name = ?");
            params.add(req.getName());
        }
        if (req.getCurrentStep() != null) {
            sets.add("current_step = ?");
            params.add(req.getCurrentStep());
        }
        if (req.getFileContent() != null) {
            sets.add("file_content = ?");
            params.add(req.getFileContent());
        }
        if (req.getProjectOverview() != null) {
            sets.add("project_overview = ?");
            params.add(req.getProjectOverview());
        }
        if (req.getTechRequirements() != null) {
            sets.add("tech_requirements = ?");
            params.add(req.getTechRequirements());
        }
        if (req.getOutlineData() != null) {
            sets.add("outline_data = ?");
            params.add(req.getOutlineData());
        }
        if (req.getContentById() != null) {
            sets.add("content_by_id = ?");
            params.add(req.getContentById());
        }
        if (req.getSelectedTemplate() != null) {
            sets.add("selected_template = ?");
            params.add(req.getSelectedTemplate());
        }

        if (sets.isEmpty()) {
            return getTask(id);
        }

        sets.add("updated_at = ?");
        params.add(Instant.now().toString());
        params.add(id);

        String sql = "UPDATE tasks SET " + String.join(", ", sets) + " WHERE id = ?";
        jdbcTemplate.update(sql, params.toArray());

        log.info("更新任务: {}", id);
        return getTask(id);
    }

    /**
     * 删除任务。
     */
    public boolean deleteTask(String id) {
        int rows = jdbcTemplate.update("DELETE FROM tasks WHERE id = ?", id);
        if (rows > 0) {
            log.info("删除任务: {}", id);
            return true;
        }
        return false;
    }
}
