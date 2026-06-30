<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch } from 'vue';
import { ElMessage, ElProgress } from 'element-plus';
import { Document, VideoPlay, Download, CircleCheck, Warning, ArrowUp } from '@element-plus/icons-vue';
import { useTaskStore } from '../stores/taskStore';
import { collectSseText, contentApi, documentApi, getErrorMessage } from '../services/api';
import type { ChapterContentRequest } from '../services/api';
import type { OutlineItem, ExportStyles } from '../types';
import { saveAs } from 'file-saver';
import ContentOutlineView from '../components/ContentOutlineView.vue';
import ExportDialog from '../components/ExportDialog.vue';

const store = useTaskStore();

interface GenerationProgress {
  total: number;
  completed: number;
  current: string;
  failed: string[];
  generating: Set<string>;
}

const isGenerating = ref(false);
const progress = ref<GenerationProgress>({
  total: 0,
  completed: 0,
  current: '',
  failed: [],
  generating: new Set<string>(),
});
const leafItems = ref<OutlineItem[]>([]);
const showScrollToTop = ref(false);
const showExportDialog = ref(false);

// Collect all leaf items
const collectLeafItems = (items: OutlineItem[]): OutlineItem[] => {
  let leaves: OutlineItem[] = [];
  items.forEach(item => {
    if (!item.children || item.children.length === 0) {
      leaves.push(item);
    } else {
      leaves = leaves.concat(collectLeafItems(item.children));
    }
  });
  return leaves;
};

// Get parent chapters
const getParentChapters = (targetId: string, items: OutlineItem[], parents: OutlineItem[] = []): OutlineItem[] => {
  for (const item of items) {
    if (item.id === targetId) return parents;
    if (item.children && item.children.length > 0) {
      const found = getParentChapters(targetId, item.children, [...parents, item]);
      if (found.length > 0 || item.children.some(child => child.id === targetId)) {
        return found.length > 0 ? found : [...parents, item];
      }
    }
  }
  return [];
};

// Get sibling chapters
const getSiblingChapters = (targetId: string, items: OutlineItem[]): OutlineItem[] => {
  if (items.some(item => item.id === targetId)) return items;
  for (const item of items) {
    if (item.children && item.children.length > 0) {
      const siblings = getSiblingChapters(targetId, item.children);
      if (siblings.length > 0) return siblings;
    }
  }
  return [];
};

// Initialize from outlineData
watch(
  () => store.outlineData,
  (outlineData) => {
    if (outlineData) {
      const leaves = collectLeafItems(outlineData.outline);
      const filtered = store.filterContentByOutlineLeaves(outlineData.outline);
      const mergedLeaves = leaves.map((leaf) => {
        const cached = filtered[leaf.id];
        return cached ? { ...leaf, content: cached } : leaf;
      });
      store.updateContentById(filtered);
      leafItems.value = mergedLeaves;
      progress.value = { ...progress.value, total: leaves.length };
    }
  },
  { immediate: true }
);

// Scroll listener
const handleScroll = () => {
  const scrollContainer = document.getElementById('task-main-scroll');
  const scrollTop = scrollContainer
    ? scrollContainer.scrollTop
    : (window.pageYOffset || document.documentElement.scrollTop);
  showScrollToTop.value = scrollTop > 300;
};

onMounted(() => {
  const scrollContainer = document.getElementById('task-main-scroll');
  handleScroll();
  const target = scrollContainer || window;
  target.addEventListener('scroll', handleScroll);
});

onUnmounted(() => {
  const scrollContainer = document.getElementById('task-main-scroll');
  const target = scrollContainer || window;
  target.removeEventListener('scroll', handleScroll);
});

const completedItems = computed(() => leafItems.value.filter(item => item.content).length);
const totalWordCount = computed(() => leafItems.value.reduce((sum, item) => sum + (item.content?.length || 0), 0));

const progressPercent = computed(() => {
  if (progress.value.total === 0) return 0;
  return Math.round((progress.value.completed / progress.value.total) * 100);
});

// Generate single chapter content
const generateItemContent = async (item: OutlineItem, projectOverview: string): Promise<OutlineItem> => {
  if (!store.outlineData) throw new Error('缺少目录数据');

  progress.value = {
    ...progress.value,
    current: item.title,
    generating: new Set([...Array.from(progress.value.generating), item.id]),
  };

  try {
    const parentChapters = getParentChapters(item.id, store.outlineData.outline);
    const siblingChapters = getSiblingChapters(item.id, store.outlineData.outline);

    const request: ChapterContentRequest = {
      chapter: item,
      parent_chapters: parentChapters,
      sibling_chapters: siblingChapters,
      project_overview: projectOverview,
    };

    const response = await contentApi.generateChapterContentStream(request);

    let content = '';
    const updatedItem = { ...item };

    await collectSseText(
      response,
      (fullText) => {
        content = fullText;
        updatedItem.content = content;
        store.upsertChapterContent(item.id, content);

        // Update leafItems reactively
        const idx = leafItems.value.findIndex(li => li.id === item.id);
        if (idx !== -1) {
          leafItems.value[idx] = { ...updatedItem };
        }
      },
      '章节内容生成失败'
    );

    return updatedItem;
  } catch (error) {
    progress.value = {
      ...progress.value,
      failed: [...progress.value.failed, item.title],
    };
    throw error;
  } finally {
    const newGenerating = new Set(Array.from(progress.value.generating));
    newGenerating.delete(item.id);
    progress.value = { ...progress.value, generating: newGenerating };
  }
};

// Generate all content
const handleGenerateContent = async () => {
  if (!store.outlineData || leafItems.value.length === 0) return;

  isGenerating.value = true;
  progress.value = {
    total: leafItems.value.length,
    completed: 0,
    current: '',
    failed: [],
    generating: new Set<string>(),
  };

  try {
    const concurrency = 5;
    const updatedItems = [...leafItems.value];

    for (let i = 0; i < leafItems.value.length; i += concurrency) {
      const batch = leafItems.value.slice(i, i + concurrency);
      const promises = batch.map(item =>
        generateItemContent(item, store.outlineData?.project_overview || '')
          .then(updatedItem => {
            const index = updatedItems.findIndex(ui => ui.id === updatedItem.id);
            if (index !== -1) updatedItems[index] = updatedItem;
            progress.value = { ...progress.value, completed: progress.value.completed + 1 };
            return updatedItem;
          })
          .catch(() => {
            progress.value = { ...progress.value, completed: progress.value.completed + 1 };
            return item;
          })
      );
      await Promise.all(promises);
    }

    leafItems.value = updatedItems;
    store.saveContentById();
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '生成内容失败'));
  } finally {
    isGenerating.value = false;
    progress.value = { ...progress.value, current: '', generating: new Set<string>() };
  }
};

// Export Word
const handleExportWord = () => {
  if (!store.outlineData) return;
  showExportDialog.value = true;
};

const handleExportWithTemplate = async (payload: { template: string | undefined; variables: Record<string, string>; styles?: ExportStyles }) => {
  if (!store.outlineData) return;

  try {
    const getLatestContent = (item: OutlineItem): string => {
      if (!item.children || item.children.length === 0) {
        const leafItem = leafItems.value.find(leaf => leaf.id === item.id);
        return leafItem?.content || item.content || '';
      }
      return item.content || '';
    };

    const buildExportOutline = (items: OutlineItem[]): OutlineItem[] => {
      return items.map(item => {
        const latestContent = getLatestContent(item);
        const exportedItem: OutlineItem = { ...item, content: latestContent };
        if (item.children && item.children.length > 0) {
          exportedItem.children = buildExportOutline(item.children);
        }
        return exportedItem;
      });
    };

    const exportPayload = {
      project_name: store.outlineData.project_name,
      outline: buildExportOutline(store.outlineData.outline),
      template: payload.template,
      variables: payload.variables,
      styles: payload.styles,
    };

    const response = await documentApi.exportWord(exportPayload);
    const blob = await response.blob();
    saveAs(blob, `${store.outlineData.project_name || '标书文档'}.docx`);
    ElMessage.success('导出成功');
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '导出失败，请重试'));
  }
};

// Scroll to top
const scrollToTop = () => {
  const scrollContainer = document.getElementById('task-main-scroll');
  if (scrollContainer) {
    scrollContainer.scrollTo({ top: 0, behavior: 'smooth' });
    return;
  }
  window.scrollTo({ top: 0, behavior: 'smooth' });
};
</script>

<template>
  <div style="max-width: 1152px; margin: 0 auto;">
    <!-- No data state -->
    <el-card v-if="!store.outlineData">
      <div style="text-align: center; padding: 48px 0;">
        <el-icon :size="48" color="#9ca3af"><Document /></el-icon>
        <h3 style="font-size: 0.875rem; font-weight: 500; color: #111827; margin-top: 8px;">暂无内容</h3>
        <p style="font-size: 0.875rem; color: #6b7280; margin-top: 4px;">请先在"目录编辑"步骤中生成目录结构</p>
      </div>
    </el-card>

    <template v-else>
      <!-- Toolbar -->
      <el-card style="margin-bottom: 24px;">
        <div style="display: flex; justify-content: space-between; align-items: center;">
          <div>
            <h2 style="font-size: 1.125rem; font-weight: 600; color: #111827; margin: 0;">标书内容</h2>
            <p style="font-size: 0.875rem; color: #6b7280; margin-top: 4px;">
              共 {{ leafItems.length }} 个章节，已生成 {{ completedItems }} 个
              <span v-if="progress.failed.length > 0" style="color: #ef4444; margin-left: 8px;">
                失败 {{ progress.failed.length }} 个
              </span>
            </p>
          </div>

          <div style="display: flex; gap: 12px;">
            <el-button type="primary" :loading="isGenerating" @click="handleGenerateContent">
              <el-icon style="margin-right: 8px;"><VideoPlay /></el-icon>
              {{ isGenerating ? '生成中...' : '生成标书' }}
            </el-button>
            <el-button :disabled="isGenerating" @click="handleExportWord">
              <el-icon style="margin-right: 8px;"><Download /></el-icon>
              导出Word
            </el-button>
          </div>
        </div>

        <!-- Progress bar -->
        <div v-if="isGenerating" style="margin-top: 16px;">
          <div style="display: flex; justify-content: space-between; font-size: 0.875rem; color: #4b5563; margin-bottom: 8px;">
            <span>正在生成: {{ progress.current }}</span>
            <span>{{ progress.completed }} / {{ progress.total }}</span>
          </div>
          <el-progress :percentage="progressPercent" :stroke-width="8" />
        </div>
      </el-card>

      <!-- Document content -->
      <el-card>
        <div style="padding: 32px;">
          <!-- Document title -->
          <h1 style="font-size: 1.875rem; font-weight: 700; color: #111827; margin-bottom: 32px;">
            {{ store.outlineData.project_name || '投标技术文件' }}
          </h1>

          <!-- Project overview -->
          <div v-if="store.outlineData.project_overview" style="background: #eff6ff; border-left: 4px solid #60a5fa; padding: 24px; margin-bottom: 32px; border-radius: 4px;">
            <h2 style="font-size: 1.125rem; font-weight: 600; color: #1e3a5f; margin-bottom: 8px;">项目概述</h2>
            <p style="color: #1e40af;">{{ store.outlineData.project_overview }}</p>
          </div>

          <!-- Outline with content -->
          <div style="display: flex; flex-direction: column; gap: 32px;">
            <template v-for="item in store.outlineData.outline" :key="item.id">
              <ContentOutlineView
                :item="item"
                :level="1"
                :leaf-items="leafItems"
                :generating-ids="progress.generating"
              />
            </template>
          </div>
        </div>
      </el-card>

      <!-- Bottom stats -->
      <el-card style="margin-top: 24px;">
        <div style="display: flex; justify-content: space-between; align-items: center; font-size: 0.875rem; color: #4b5563;">
          <div style="display: flex; gap: 24px;">
            <div style="display: flex; align-items: center; gap: 4px;">
              <el-icon color="#22c55e"><CircleCheck /></el-icon>
              <span>已完成: {{ completedItems }}</span>
            </div>
            <div style="display: flex; align-items: center; gap: 4px;">
              <el-icon color="#9ca3af"><Document /></el-icon>
              <span>待生成: {{ leafItems.length - completedItems }}</span>
            </div>
            <div v-if="progress.failed.length > 0" style="display: flex; align-items: center; gap: 4px;">
              <el-icon color="#ef4444"><Warning /></el-icon>
              <span style="color: #dc2626;">失败: {{ progress.failed.length }}</span>
            </div>
          </div>
          <div>
            <span>总字数: {{ totalWordCount }}</span>
          </div>
        </div>
      </el-card>

      <!-- Scroll to top -->
      <el-backtop
        v-show="showScrollToTop"
        :visibility-height="0"
        @click="scrollToTop"
        style="position: fixed; bottom: 96px; right: 24px; z-index: 60;"
      >
        <el-button type="primary" circle>
          <el-icon><ArrowUp /></el-icon>
        </el-button>
      </el-backtop>
    </template>

    <!-- Export Dialog -->
    <ExportDialog
      v-model:visible="showExportDialog"
      :selected-template="store.selectedTemplate"
      @export="handleExportWithTemplate"
      @update:selected-template="store.updateTemplate"
    />
  </div>
</template>
