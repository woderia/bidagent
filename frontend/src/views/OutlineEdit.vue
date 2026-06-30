<script setup lang="ts">
import { ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Plus, Document as DocumentIcon, Loading } from '@element-plus/icons-vue';
import { useTaskStore } from '../stores/taskStore';
import { expandApi, getErrorMessage, outlineApi, readSseStream } from '../services/api';
import type { OutlineData, OutlineItem, OutlineMode } from '../types';
import OutlineItemView from '../components/OutlineItemView.vue';

const store = useTaskStore();

const generating = ref(false);
const expandedItems = ref<Set<string>>(new Set());
const progressLogs = ref<string[]>([]);
const editingItem = ref<string | null>(null);
const editTitle = ref('');
const editDescription = ref('');
const expandFile = ref<File | null>(null);
const uploadedExpand = ref(false);
const oldOutline = ref<string | null>(null);
const oldDocument = ref<string | null>(null);
const outlineMode = ref<OutlineMode>('free');

const handleExpandUpload = async (uploadFile: any) => {
  const file = uploadFile.raw || uploadFile;
  if (!file) return;

  try {
    uploadedExpand.value = true;

    const response = await expandApi.uploadExpandFile(file);

    if (response.data.success) {
      expandFile.value = file;
      oldOutline.value = response.data.old_outline || null;
      oldDocument.value = response.data.file_content || null;
      ElMessage.success(`方案扩写文件上传成功：${file.name}`);
    } else {
      throw new Error(response.data.message || '文件上传失败');
    }
  } catch (error) {
    uploadedExpand.value = false;
    ElMessage.error(getErrorMessage(error, '文件上传失败'));
  }
};

const handleGenerateOutline = async () => {
  if (!store.projectOverview || !store.techRequirements) {
    ElMessage.warning('请先完成文档分析');
    return;
  }

  try {
    generating.value = true;
    progressLogs.value = [];

    const response = await outlineApi.generateOutlineStream({
      overview: store.projectOverview,
      requirements: store.techRequirements,
      mode: outlineMode.value,
      uploaded_expand: uploadedExpand.value,
      old_outline: oldOutline.value || undefined,
      old_document: oldDocument.value || undefined,
    });

    let outlineResult: OutlineData | null = null;
    await readSseStream(
      response,
      (event) => {
        if (event.error) {
          throw new Error(event.message || '目录生成失败');
        }
        if (event.type === 'progress' && event.message) {
          progressLogs.value.push(event.message);
          return;
        }
        if (event.type === 'result' && event.outline) {
          outlineResult = event.outline;
        }
      },
      '目录生成失败'
    );

    if (!outlineResult) {
      throw new Error('未收到目录生成结果');
    }

    const finalOutline: OutlineData = {
      outline: (outlineResult as OutlineData).outline ?? (outlineResult as unknown as OutlineItem[]),
      project_overview: store.projectOverview,
    };

    store.updateOutline(finalOutline);
    ElMessage.success('目录结构生成完成');

    // Expand all items
    const allIds = new Set<string>();
    const collectIds = (items: OutlineItem[]) => {
      items.forEach(item => {
        allIds.add(item.id);
        if (item.children) collectIds(item.children);
      });
    };
    collectIds(finalOutline.outline);
    expandedItems.value = allIds;
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '目录生成失败'));
  } finally {
    generating.value = false;
  }
};

const toggleExpanded = (itemId: string) => {
  const newExpanded = new Set(expandedItems.value);
  if (newExpanded.has(itemId)) {
    newExpanded.delete(itemId);
  } else {
    newExpanded.add(itemId);
  }
  expandedItems.value = newExpanded;
};

const startEditing = (item: OutlineItem) => {
  editingItem.value = item.id;
  editTitle.value = item.title;
  editDescription.value = item.description;
};

const cancelEditing = () => {
  editingItem.value = null;
  editTitle.value = '';
  editDescription.value = '';
};

const saveEdit = () => {
  if (!store.outlineData || !editingItem.value) return;

  const updateItem = (items: OutlineItem[]): OutlineItem[] => {
    return items.map(item => {
      if (item.id === editingItem.value) {
        return { ...item, title: editTitle.value.trim(), description: editDescription.value.trim() };
      }
      if (item.children) {
        return { ...item, children: updateItem(item.children) };
      }
      return item;
    });
  };

  const updatedData = { ...store.outlineData, outline: updateItem(store.outlineData.outline) };
  store.updateOutline(updatedData);
  cancelEditing();
  ElMessage.success('目录项更新成功');
};

const reorderItems = (items: OutlineItem[], parentPrefix: string = ''): OutlineItem[] => {
  return items.map((item, index) => {
    const newId = parentPrefix ? `${parentPrefix}.${index + 1}` : `${index + 1}`;
    return {
      ...item,
      id: newId,
      children: item.children ? reorderItems(item.children, newId) : undefined,
    };
  });
};

const deleteItem = (itemId: string) => {
  if (!store.outlineData) return;
  if (!window.confirm('确定要删除这个目录项吗？')) return;

  const deleteFromItems = (items: OutlineItem[]): OutlineItem[] => {
    return items.flatMap(item => {
      if (item.id === itemId) return [];
      const nextItem = item.children ? { ...item, children: deleteFromItems(item.children) } : item;
      return [nextItem];
    });
  };

  const filteredItems = deleteFromItems(store.outlineData.outline);
  const reorderedItems = reorderItems(filteredItems);
  store.updateOutline({ ...store.outlineData, outline: reorderedItems });
  ElMessage.success('目录项删除成功');
};

const addChildItem = (parentId: string) => {
  if (!store.outlineData) return;

  const findParentAndGetNextId = (items: OutlineItem[], targetParentId: string): string | null => {
    for (const item of items) {
      if (item.id === targetParentId) {
        const existingChildren = item.children || [];
        let maxChildNum = 0;
        existingChildren.forEach(child => {
          const parts = child.id.split('.');
          const num = parseInt(parts[parts.length - 1]);
          if (!isNaN(num)) maxChildNum = Math.max(maxChildNum, num);
        });
        return `${parentId}.${maxChildNum + 1}`;
      }
      if (item.children) {
        const result = findParentAndGetNextId(item.children, targetParentId);
        if (result) return result;
      }
    }
    return null;
  };

  const newId = findParentAndGetNextId(store.outlineData.outline, parentId) || `${parentId}.1`;
  const newItem: OutlineItem = { id: newId, title: '新目录项', description: '请编辑描述' };

  const addToItems = (items: OutlineItem[]): OutlineItem[] => {
    return items.map(item => {
      if (item.id === parentId) {
        return { ...item, children: [...(item.children || []), newItem] };
      }
      if (item.children) return { ...item, children: addToItems(item.children) };
      return item;
    });
  };

  store.updateOutline({ ...store.outlineData, outline: addToItems(store.outlineData.outline) });
  expandedItems.value = new Set([...expandedItems.value, parentId]);
  setTimeout(() => startEditing(newItem), 100);
  ElMessage.success('子目录添加成功');
};

const addRootItem = () => {
  if (!store.outlineData) return;

  let maxRootNum = 0;
  store.outlineData.outline.forEach(item => {
    const num = parseInt(item.id.split('.')[0]);
    if (!isNaN(num)) maxRootNum = Math.max(maxRootNum, num);
  });

  const newId = `${maxRootNum + 1}`;
  const newItem: OutlineItem = { id: newId, title: '新目录项', description: '请编辑描述' };

  store.updateOutline({
    ...store.outlineData,
    outline: [...store.outlineData.outline, newItem],
  });
  setTimeout(() => startEditing(newItem), 100);
  ElMessage.success('目录项添加成功');
};
</script>

<template>
  <div style="max-width: 1152px; margin: 0 auto;">
    <!-- 操作按钮 -->
    <el-card style="margin-bottom: 24px;">
      <template #header>
        <span style="font-size: 1.125rem; font-weight: 600;">📋 目录管理</span>
      </template>

      <!-- Mode selection -->
      <div style="margin-bottom: 16px;">
        <p style="font-size: 0.875rem; font-weight: 500; color: #374151; margin-bottom: 8px;">目录生成模式</p>
        <el-radio-group v-model="outlineMode" :disabled="generating">
          <el-radio-button value="free">
            <div>
              <div style="font-weight: 500;">AI自行理解</div>
              <div style="font-size: 0.75rem; color: #6b7280; margin-top: 4px;">AI 根据项目概述和技术评分要求自由组织一级目录。</div>
            </div>
          </el-radio-button>
          <el-radio-button value="aligned">
            <div>
              <div style="font-weight: 500;">与技术评分项一一对应</div>
              <div style="font-size: 0.75rem; color: #6b7280; margin-top: 4px;">一级目录将严格按技术评分大类生成，二三级目录由 AI 自动展开。</div>
            </div>
          </el-radio-button>
        </el-radio-group>
      </div>

      <div style="display: flex; flex-wrap: wrap; gap: 16px;">
        <!-- Expand upload -->
        <el-upload
          :auto-upload="false"
          :show-file-list="false"
          accept=".pdf,.doc,.docx"
          :on-change="handleExpandUpload"
          :disabled="uploadedExpand"
        >
          <el-button type="success" :disabled="uploadedExpand">
            <el-icon v-if="uploadedExpand" class="is-loading" style="margin-right: 8px;"><Loading /></el-icon>
            {{ uploadedExpand ? '正在分析...' : '方案扩写' }}
          </el-button>
        </el-upload>

        <el-button
          type="primary"
          :loading="generating"
          :disabled="!store.projectOverview || !store.techRequirements"
          @click="handleGenerateOutline"
        >
          {{ generating ? '正在生成目录...' : '生成目录结构' }}
        </el-button>
      </div>

      <!-- Uploaded expand file info -->
      <div v-if="expandFile" style="margin-top: 16px; padding: 12px; background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 6px;">
        <el-icon style="color: #16a34a; margin-right: 8px;"><DocumentIcon /></el-icon>
        <span style="font-size: 0.875rem; color: #166534;">已上传方案扩写文件：<strong>{{ expandFile.name }}</strong></span>
      </div>

      <el-alert
        v-if="!store.projectOverview && !store.techRequirements"
        type="warning"
        :closable="false"
        style="margin-top: 16px;"
      >
        请先在"标书解析"步骤中完成文档分析，获取项目概述和技术评分要求。
      </el-alert>

      <!-- Progress logs -->
      <div v-if="progressLogs.length > 0" style="margin-top: 16px; padding: 16px; background: #eff6ff; border: 1px solid #bfdbfe; border-radius: 6px;">
        <h4 style="font-size: 0.875rem; font-weight: 500; color: #1e40af; margin-bottom: 8px;">
          {{ generating ? '正在生成目录结构...' : '本次生成过程' }}
        </h4>
        <div style="background: #fff; padding: 12px; border-radius: 6px; max-height: 192px; overflow-y: auto;">
          <p v-for="(log, index) in progressLogs" :key="index" style="font-size: 0.75rem; color: #374151; white-space: pre-wrap; line-height: 1.25; margin: 4px 0;">
            {{ log }}
          </p>
        </div>
      </div>
    </el-card>

    <!-- 目录结构 -->
    <el-card v-if="store.outlineData" style="margin-bottom: 24px;">
      <template #header>
        <div style="display: flex; justify-content: space-between; align-items: center;">
          <span style="font-size: 1rem; font-weight: 500;">目录结构</span>
          <el-button type="primary" size="small" @click="addRootItem">
            <el-icon style="margin-right: 4px;"><Plus /></el-icon>
            添加目录项
          </el-button>
        </div>
      </template>

      <div style="border: 1px solid #e5e7eb; border-radius: 8px; padding: 16px; max-height: 576px; overflow-y: auto;">
        <OutlineItemView
          v-for="item in store.outlineData.outline"
          :key="item.id"
          :item="item"
          :level="0"
          :expanded-items="expandedItems"
          :editing-item="editingItem"
          :edit-title="editTitle"
          :edit-description="editDescription"
          @toggle="toggleExpanded"
          @start-edit="startEditing"
          @cancel-edit="cancelEditing"
          @save-edit="saveEdit"
          @delete="deleteItem"
          @add-child="addChildItem"
          @update:edit-title="editTitle = $event"
          @update:edit-description="editDescription = $event"
        />
      </div>
    </el-card>
  </div>
</template>
