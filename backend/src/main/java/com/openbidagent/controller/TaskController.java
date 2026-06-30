package com.openbidagent.controller;

import com.openbidagent.model.dto.CreateTaskRequest;
import com.openbidagent.model.dto.TaskDto;
import com.openbidagent.model.dto.TaskSummaryDto;
import com.openbidagent.model.dto.UpdateTaskRequest;
import com.openbidagent.service.TaskManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 任务管理 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/task")
public class TaskController {

    private final TaskManager taskManager;

    public TaskController(TaskManager taskManager) {
        this.taskManager = taskManager;
    }

    /**
     * 创建任务。
     */
    @PostMapping
    public TaskDto createTask(@RequestBody(required = false) CreateTaskRequest request) {
        try {
            String name = (request != null && request.getName() != null) ? request.getName() : null;
            return taskManager.createTask(name);
        } catch (Exception e) {
            log.error("创建任务失败", e);
            throw e;
        }
    }

    /**
     * 获取任务列表（摘要）。
     */
    @GetMapping
    public List<TaskSummaryDto> listTasks() {
        try {
            return taskManager.listTasks();
        } catch (Exception e) {
            log.error("获取任务列表失败", e);
            throw e;
        }
    }

    /**
     * 获取任务详情。
     */
    @GetMapping("/{id}")
    public TaskDto getTask(@PathVariable String id) {
        try {
            return taskManager.getTask(id);
        } catch (Exception e) {
            log.error("获取任务详情失败: {}", id, e);
            throw e;
        }
    }

    /**
     * 更新任务。
     */
    @PutMapping("/{id}")
    public TaskDto updateTask(@PathVariable String id, @RequestBody UpdateTaskRequest request) {
        try {
            return taskManager.updateTask(id, request);
        } catch (Exception e) {
            log.error("更新任务失败: {}", id, e);
            throw e;
        }
    }

    /**
     * 删除任务。
     */
    @DeleteMapping("/{id}")
    public Map<String, Object> deleteTask(@PathVariable String id) {
        try {
            boolean deleted = taskManager.deleteTask(id);
            if (deleted) {
                return Map.of("success", true, "message", "任务已删除");
            }
            return Map.of("success", false, "message", "任务不存在");
        } catch (Exception e) {
            log.error("删除任务失败: {}", id, e);
            throw e;
        }
    }
}
