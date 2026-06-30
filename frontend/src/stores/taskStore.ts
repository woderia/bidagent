/**
 * 任务级 Store — 管理单个任务的完整状态，持久化到后端 SQLite。
 */
import { defineStore } from 'pinia';
import { ref } from 'vue';
import type { OutlineData } from '../types';
import { taskApi, getErrorMessage } from '../services/api';

export const useTaskStore = defineStore('task', () => {
  const taskId = ref('');
  const taskName = ref('');
  const currentStep = ref(0);
  const fileContent = ref('');
  const projectOverview = ref('');
  const techRequirements = ref('');
  const outlineData = ref<OutlineData | null>(null);
  const selectedTemplate = ref<string | undefined>(undefined);
  const contentById = ref<Record<string, string>>({});

  /**
   * 从后端加载任务数据。
   */
  const loadTask = async (id: string) => {
    try {
      const response = await taskApi.getTask(id);
      const task = response.data;

      taskId.value = task.id;
      taskName.value = task.name;
      currentStep.value = task.current_step;
      fileContent.value = task.file_content || '';
      projectOverview.value = task.project_overview || '';
      techRequirements.value = task.tech_requirements || '';
      selectedTemplate.value = task.selected_template || undefined;

      // Parse outline_data JSON
      if (task.outline_data) {
        try {
          outlineData.value = JSON.parse(task.outline_data) as OutlineData;
        } catch {
          outlineData.value = null;
        }
      } else {
        outlineData.value = null;
      }

      // Parse content_by_id JSON
      if (task.content_by_id) {
        try {
          contentById.value = JSON.parse(task.content_by_id) as Record<string, string>;
        } catch {
          contentById.value = {};
        }
      } else {
        contentById.value = {};
      }
    } catch (error) {
      console.error('加载任务失败:', getErrorMessage(error));
      throw error;
    }
  };

  /**
   * 更新任务到后端（通用方法）。
   */
  const persistUpdate = async (data: Record<string, unknown>) => {
    if (!taskId.value) return;
    try {
      await taskApi.updateTask(taskId.value, data);
    } catch (error) {
      console.warn('保存任务失败:', getErrorMessage(error));
    }
  };

  const updateStep = (step: number) => {
    currentStep.value = step;
    persistUpdate({ current_step: step });
  };

  const updateFileContent = (content: string) => {
    fileContent.value = content;
    persistUpdate({ file_content: content });
  };

  const updateAnalysisResults = (overview: string, requirements: string) => {
    projectOverview.value = overview;
    techRequirements.value = requirements;
    persistUpdate({ project_overview: overview, tech_requirements: requirements });
  };

  const updateOutline = (data: OutlineData) => {
    outlineData.value = data;
    persistUpdate({ outline_data: JSON.stringify(data) });
  };

  const updateTemplate = (template: string | undefined) => {
    selectedTemplate.value = template;
    persistUpdate({ selected_template: template || '' });
  };

  const updateContentById = (newContentById: Record<string, string>) => {
    contentById.value = newContentById;
    persistUpdate({ content_by_id: JSON.stringify(newContentById) });
  };

  const upsertChapterContent = (chapterId: string, content: string) => {
    const updated = { ...contentById.value, [chapterId]: content };
    contentById.value = updated;
    // 不在每次流式更新时调 API，由调用方在完成后统一保存
  };

  /**
   * 流式操作完成后统一保存 contentById。
   */
  const saveContentById = () => {
    persistUpdate({ content_by_id: JSON.stringify(contentById.value) });
  };

  const nextStep = () => {
    const next = Math.min(currentStep.value + 1, 2);
    currentStep.value = next;
    persistUpdate({ current_step: next });
  };

  const prevStep = () => {
    const prev = Math.max(currentStep.value - 1, 0);
    currentStep.value = prev;
    persistUpdate({ current_step: prev });
  };

  const resetTask = () => {
    taskId.value = '';
    taskName.value = '';
    currentStep.value = 0;
    fileContent.value = '';
    projectOverview.value = '';
    techRequirements.value = '';
    outlineData.value = null;
    selectedTemplate.value = undefined;
    contentById.value = {};
  };

  /**
   * 按当前 outline 的叶子节点过滤 contentById。
   */
  const filterContentByOutlineLeaves = (outline: import('../types').OutlineItem[]): Record<string, string> => {
    const leafIds = new Set<string>();
    const walk = (items: import('../types').OutlineItem[]) => {
      items.forEach((it) => {
        if (!it.children || it.children.length === 0) {
          leafIds.add(it.id);
          return;
        }
        walk(it.children);
      });
    };
    walk(outline);

    const filtered: Record<string, string> = {};
    Object.keys(contentById.value).forEach((id) => {
      if (leafIds.has(id)) filtered[id] = contentById.value[id];
    });
    return filtered;
  };

  return {
    taskId,
    taskName,
    currentStep,
    fileContent,
    projectOverview,
    techRequirements,
    outlineData,
    selectedTemplate,
    contentById,
    loadTask,
    updateStep,
    updateFileContent,
    updateAnalysisResults,
    updateOutline,
    updateTemplate,
    updateContentById,
    upsertChapterContent,
    saveContentById,
    nextStep,
    prevStep,
    resetTask,
    filterContentByOutlineLeaves,
  };
});
