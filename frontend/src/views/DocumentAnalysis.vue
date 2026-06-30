<script setup lang="ts">
import { ref, watch, onUnmounted, computed } from 'vue';
import { ElMessage } from 'element-plus';
import { UploadFilled, Document, Loading } from '@element-plus/icons-vue';
import MarkdownIt from 'markdown-it';
import { useTaskStore } from '../stores/taskStore';
import { collectSseText, documentApi, getErrorMessage, outlineApi } from '../services/api';
import type { OutlineData, OutlineItem } from '../types';

const store = useTaskStore();

const md = new MarkdownIt({ html: false, linkify: true, breaks: true });

const uploadedFile = ref<File | null>(null);
const uploading = ref(false);
const analyzing = ref(false);
const message = ref<{ type: 'success' | 'error'; text: string } | null>(null);
const outlineFile = ref<File | null>(null);
const uploadingOutline = ref(false);

const STREAM_UPDATE_DELAY = 80;
let streamFlushTimer: number | null = null;
const pendingStreaming = { overview: '', requirements: '' };

const editingOverview = ref(false);
const editingRequirements = ref(false);
const draftOverview = ref(store.projectOverview);
const draftRequirements = ref(store.techRequirements);

const currentAnalysisStep = ref<'overview' | 'requirements' | null>(null);
const streamingOverview = ref('');
const streamingRequirements = ref('');

// Sync drafts when not editing
watch(() => store.projectOverview, (val) => {
  if (!editingOverview.value) draftOverview.value = val;
});
watch(() => store.techRequirements, (val) => {
  if (!editingRequirements.value) draftRequirements.value = val;
});

const normalizeLineBreaks = (text: string) => {
  if (!text) return text;
  return text.replace(/\\n/g, '\n').replace(/\r\n/g, '\n').replace(/\r/g, '\n');
};

const renderedOverview = computed(() => {
  const text = store.projectOverview || '项目概述将在这里显示...';
  return md.render(text);
});

const renderedRequirements = computed(() => {
  const text = store.techRequirements || '技术评分要求将在这里显示...';
  return md.render(text);
});

const flushStreamingPreview = () => {
  if (streamFlushTimer !== null) {
    window.clearTimeout(streamFlushTimer);
    streamFlushTimer = null;
  }
  streamingOverview.value = normalizeLineBreaks(pendingStreaming.overview);
  streamingRequirements.value = normalizeLineBreaks(pendingStreaming.requirements);
};

const scheduleStreamingPreview = (step: 'overview' | 'requirements', fullText: string) => {
  pendingStreaming[step] = fullText;
  if (streamFlushTimer !== null) return;
  streamFlushTimer = window.setTimeout(() => {
    flushStreamingPreview();
  }, STREAM_UPDATE_DELAY);
};

const resetStreamingPreview = () => {
  pendingStreaming.overview = '';
  pendingStreaming.requirements = '';
  flushStreamingPreview();
};

onUnmounted(() => {
  if (streamFlushTimer !== null) {
    window.clearTimeout(streamFlushTimer);
  }
});

const handleFileChange = (uploadFile: any) => {
  const file = uploadFile.raw || uploadFile;
  if (file) {
    uploadedFile.value = file;
    handleFileUpload(file);
  }
};

const handleFileUpload = async (file: File) => {
  try {
    uploading.value = true;
    message.value = null;

    const response = await documentApi.uploadFile(file);

    if (response.data.success && response.data.file_content) {
      store.updateFileContent(response.data.file_content);
      ElMessage.success(response.data.message);
    } else {
      ElMessage.error(response.data.message);
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '文件上传失败'));
  } finally {
    uploading.value = false;
  }
};

const handleOutlineUpload = async (uploadFile: any) => {
  const file = uploadFile.raw || uploadFile;
  if (!file) return;

  const ext = file.name.toLowerCase();
  if (!ext.endsWith('.docx') && !ext.endsWith('.md')) {
    ElMessage.warning('仅支持 .docx 和 .md 格式的目录文件');
    return;
  }

  try {
    uploadingOutline.value = true;

    const response = await outlineApi.uploadOutlineFile(file);

    if (response.data.success && response.data.outline) {
      outlineFile.value = file;

      const finalOutline: OutlineData = {
        outline: response.data.outline,
        project_overview: store.projectOverview,
      };

      store.updateOutline(finalOutline);
      ElMessage.success(`目录文件解析成功：${file.name}`);
    } else {
      throw new Error(response.data.message || '目录文件解析失败');
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '目录文件解析失败'));
  } finally {
    uploadingOutline.value = false;
  }
};

const handleAnalysis = async () => {
  if (!store.fileContent) {
    ElMessage.warning('请先上传文档');
    return;
  }

  try {
    analyzing.value = true;
    message.value = null;
    resetStreamingPreview();

    let overviewResult = '';
    let requirementsResult = '';

    // Step 1: Analyze overview
    currentAnalysisStep.value = 'overview';
    const overviewResponse = await documentApi.analyzeDocumentStream({
      file_content: store.fileContent,
      analysis_type: 'overview',
    });

    overviewResult = await collectSseText(
      overviewResponse,
      (fullText) => {
        scheduleStreamingPreview('overview', fullText);
      },
      '项目概述解析失败'
    );

    flushStreamingPreview();
    const finalOverview = normalizeLineBreaks(overviewResult);

    // Step 2: Analyze requirements
    currentAnalysisStep.value = 'requirements';
    const requirementsResponse = await documentApi.analyzeDocumentStream({
      file_content: store.fileContent,
      analysis_type: 'requirements',
    });

    requirementsResult = await collectSseText(
      requirementsResponse,
      (fullText) => {
        scheduleStreamingPreview('requirements', fullText);
      },
      '技术评分要求解析失败'
    );

    flushStreamingPreview();
    const finalRequirements = normalizeLineBreaks(requirementsResult);

    editingOverview.value = false;
    editingRequirements.value = false;
    store.updateAnalysisResults(finalOverview, finalRequirements);
    ElMessage.success('标书解析完成');

    resetStreamingPreview();
    currentAnalysisStep.value = null;
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '标书解析失败'));
    resetStreamingPreview();
    currentAnalysisStep.value = null;
  } finally {
    analyzing.value = false;
  }
};

const handleSaveOverview = () => {
  store.updateAnalysisResults(draftOverview.value, store.techRequirements);
  editingOverview.value = false;
  ElMessage.success('项目概述已保存');
};

const handleCancelOverview = () => {
  draftOverview.value = store.projectOverview;
  editingOverview.value = false;
};

const handleSaveRequirements = () => {
  store.updateAnalysisResults(store.projectOverview, draftRequirements.value);
  editingRequirements.value = false;
  ElMessage.success('技术评分要求已保存');
};

const handleCancelRequirements = () => {
  draftRequirements.value = store.techRequirements;
  editingRequirements.value = false;
};
</script>

<template>
  <div style="max-width: 960px; margin: 0 auto;">
    <!-- 文件上传区域 -->
    <el-card style="margin-bottom: 24px;">
      <template #header>
        <span style="font-size: 1.125rem; font-weight: 600;">📄 文档上传</span>
      </template>

      <el-upload
        drag
        :auto-upload="false"
        :show-file-list="false"
        accept=".pdf,.docx,.doc"
        :on-change="handleFileChange"
      >
        <el-icon style="font-size: 48px; color: #9ca3af;"><UploadFilled /></el-icon>
        <div style="margin-top: 16px;">
          <p style="font-size: 1rem; color: #4b5563;">
            {{ uploadedFile ? uploadedFile.name : '点击选择文件或拖拽文件到这里' }}
          </p>
          <p style="font-size: 0.875rem; color: #9ca3af; margin-top: 8px;">
            支持 PDF 和 Word 文档，最大 10MB
          </p>
        </div>
      </el-upload>

      <div v-if="uploading" style="text-align: center; margin-top: 16px;">
        <el-text type="primary">
          <el-icon class="is-loading" style="margin-right: 8px;"><Loading /></el-icon>
          正在上传和处理文件...
        </el-text>
      </div>

      <el-divider />

      <!-- Outline file upload -->
      <div style="text-align: center;">
        <p style="font-size: 0.875rem; color: #6b7280; margin-bottom: 12px;">或直接上传目录文件</p>
        <el-upload
          :auto-upload="false"
          :show-file-list="false"
          accept=".docx,.md"
          :on-change="handleOutlineUpload"
          :disabled="uploadingOutline"
        >
          <el-button type="warning" :loading="uploadingOutline">
            {{ uploadingOutline ? '正在解析...' : '上传目录文件(.docx/.md)' }}
          </el-button>
        </el-upload>
      </div>

      <!-- Uploaded outline file info -->
      <div v-if="outlineFile" style="margin-top: 16px; padding: 12px; background: #fefce8; border: 1px solid #fde68a; border-radius: 6px; display: flex; align-items: center; justify-content: space-between;">
        <div>
          <el-icon style="color: #ca8a04; margin-right: 8px;"><Document /></el-icon>
          <span style="font-size: 0.875rem; color: #854d0e;">已上传目录文件：<strong>{{ outlineFile.name }}</strong></span>
        </div>
        <el-button size="small" text type="warning" @click="outlineFile = null">清除</el-button>
      </div>
    </el-card>

    <!-- 文档分析区域 -->
    <el-card v-if="store.fileContent" style="margin-bottom: 24px;">
      <template #header>
        <span style="font-size: 1.125rem; font-weight: 600;">🔍 文档分析</span>
      </template>

      <div style="text-align: center; margin-bottom: 24px;">
        <el-button
          type="primary"
          size="large"
          :loading="analyzing"
          @click="handleAnalysis"
        >
          <el-icon v-if="!analyzing" style="margin-right: 8px;"><Document /></el-icon>
          {{ analyzing ? (currentAnalysisStep === 'overview' ? '正在分析项目概述...' : currentAnalysisStep === 'requirements' ? '正在分析技术评分要求...' : '正在解析标书...') : '解析标书' }}
        </el-button>
      </div>

      <!-- 流式分析预览 -->
      <div
        v-if="analyzing && ((currentAnalysisStep === 'overview' && streamingOverview) || (currentAnalysisStep === 'requirements' && streamingRequirements))"
        style="margin-bottom: 24px; padding: 16px; background: #eff6ff; border: 1px solid #bfdbfe; border-radius: 8px;"
      >
        <h4 style="font-size: 0.875rem; font-weight: 500; color: #1e40af; margin-bottom: 12px;">
          {{ currentAnalysisStep === 'overview' ? '正在分析项目概述...' : '正在分析技术评分要求...' }}
        </h4>
        <div style="background: #fff; padding: 12px; border-radius: 8px; border: 1px solid #e5e7eb; max-height: 256px; overflow-y: auto;">
          <pre style="white-space: pre-wrap; word-break: break-word; font-size: 0.75rem; line-height: 1.5; color: #1e3a5f; font-family: inherit; margin: 0;">{{ currentAnalysisStep === 'overview' ? streamingOverview : streamingRequirements }}</pre>
        </div>
      </div>

      <!-- 分析结果 -->
      <el-row :gutter="24">
        <!-- 项目概述 -->
        <el-col :xs="24" :md="12">
          <div style="margin-bottom: 24px;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
              <span style="font-size: 0.875rem; font-weight: 500; color: #374151;">项目概述</span>
              <el-button
                v-if="!editingOverview"
                type="primary"
                link
                size="small"
                @click="editingOverview = true; draftOverview = store.projectOverview"
              >
                编辑
              </el-button>
            </div>

            <div v-if="editingOverview">
              <el-input
                v-model="draftOverview"
                type="textarea"
                :rows="14"
                placeholder="项目概述将在这里显示..."
                style="margin-bottom: 8px;"
              />
              <div style="display: flex; justify-content: flex-end; gap: 12px;">
                <el-button @click="handleCancelOverview">取消</el-button>
                <el-button type="primary" @click="handleSaveOverview">保存</el-button>
              </div>
            </div>
            <div v-else style="border: 1px solid #d1d5db; border-radius: 8px; padding: 16px; max-height: 320px; overflow-y: auto; background: #fff;">
              <div class="markdown-body" v-html="renderedOverview" />
            </div>
          </div>
        </el-col>

        <!-- 技术评分要求 -->
        <el-col :xs="24" :md="12">
          <div style="margin-bottom: 24px;">
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
              <span style="font-size: 0.875rem; font-weight: 500; color: #374151;">技术评分要求</span>
              <el-button
                v-if="!editingRequirements"
                type="primary"
                link
                size="small"
                @click="editingRequirements = true; draftRequirements = store.techRequirements"
              >
                编辑
              </el-button>
            </div>

            <div v-if="editingRequirements">
              <el-input
                v-model="draftRequirements"
                type="textarea"
                :rows="14"
                placeholder="技术评分要求将在这里显示..."
                style="margin-bottom: 8px;"
              />
              <div style="display: flex; justify-content: flex-end; gap: 12px;">
                <el-button @click="handleCancelRequirements">取消</el-button>
                <el-button type="primary" @click="handleSaveRequirements">保存</el-button>
              </div>
            </div>
            <div v-else style="border: 1px solid #d1d5db; border-radius: 8px; padding: 16px; max-height: 320px; overflow-y: auto; background: #fff;">
              <div class="markdown-body" v-html="renderedRequirements" />
            </div>
          </div>
        </el-col>
      </el-row>
    </el-card>
  </div>
</template>
