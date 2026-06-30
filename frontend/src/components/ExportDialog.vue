<script setup lang="ts">
import { ref, watch, computed } from 'vue';
import { ElMessage } from 'element-plus';
import { Upload, InfoFilled, Plus, Delete, Download } from '@element-plus/icons-vue';
import { templateApi } from '../services/api';
import { getErrorMessage } from '../services/api';
import type { TemplateInfo, ExportStyles } from '../types';
import { saveAs } from 'file-saver';

const props = defineProps<{ visible: boolean; selectedTemplate?: string }>();
const emit = defineEmits<{
  'update:visible': [value: boolean];
  'export': [payload: { template: string | undefined; variables: Record<string, string>; styles?: ExportStyles }];
  'update:selectedTemplate': [value: string];
}>();

const dialogVisible = computed({
  get: () => props.visible,
  set: (val: boolean) => emit('update:visible', val),
});

// Export mode
const exportMode = ref<'styles' | 'template'>('styles');
const exportStyles = ref<ExportStyles>({
  headingFont: '黑体',
  headingSize: 16,
  headingBold: true,
  bodyFont: '宋体',
  bodySize: 12,
  pageSize: 'A4',
  margin: 'normal',
});

// Template list & selection
const templates = ref<TemplateInfo[]>([]);
const currentTemplate = ref<string>(props.selectedTemplate || 'default');
const templateInfo = ref<TemplateInfo | null>(null);
const loadingTemplates = ref(false);
const loadingInfo = ref(false);

// Variables
const companyName = ref('');
const author = ref('');
const showCustomVars = ref(false);
const customVars = ref<{ key: string; value: string }[]>([]);

// Upload
const uploading = ref(false);
const uploadName = ref('');
const showUploadDialog = ref(false);
const selectedFile = ref<File | null>(null);

// Watch dialog open
watch(
  () => props.visible,
  async (visible) => {
    if (visible) {
      currentTemplate.value = props.selectedTemplate || 'default';
      await loadTemplates();
      if (currentTemplate.value) {
        await loadTemplateInfo(currentTemplate.value);
      }
    }
  }
);

// Watch template selection change
watch(currentTemplate, async (name) => {
  if (name) {
    await loadTemplateInfo(name);
  }
});

const loadTemplates = async () => {
  loadingTemplates.value = true;
  try {
    const response = await templateApi.list();
    templates.value = response.data;
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '加载模板列表失败'));
  } finally {
    loadingTemplates.value = false;
  }
};

const loadTemplateInfo = async (name: string) => {
  loadingInfo.value = true;
  try {
    const response = await templateApi.getInfo(name);
    templateInfo.value = response.data;
  } catch (error) {
    templateInfo.value = null;
  } finally {
    loadingInfo.value = false;
  }
};

// File upload
const fileInputRef = ref<HTMLInputElement | null>(null);

const triggerUpload = () => {
  fileInputRef.value?.click();
};

const handleFileSelected = async (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;

  if (!file.name.toLowerCase().endsWith('.docx')) {
    ElMessage.warning('请上传 .docx 格式的模板文件');
    return;
  }

  // Cache the File object before clearing the input
  selectedFile.value = file;

  // Derive name from filename
  const name = file.name.replace(/\.docx$/i, '').replace(/[^a-zA-Z0-9\u4e00-\u9fff_-]/g, '_');
  uploadName.value = name;
  showUploadDialog.value = true;
  input.value = ''; // Reset so same file can be re-selected
};

const confirmUpload = async () => {
  if (!uploadName.value.trim()) {
    ElMessage.warning('请输入模板名称');
    return;
  }

  const file = selectedFile.value;
  if (!file) {
    ElMessage.warning('请重新选择文件');
    return;
  }

  uploading.value = true;
  try {
    await templateApi.upload(file, uploadName.value.trim());
    ElMessage.success('模板上传成功');
    showUploadDialog.value = false;
    selectedFile.value = null;
    await loadTemplates();
    currentTemplate.value = uploadName.value.trim();
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '上传模板失败'));
  } finally {
    uploading.value = false;
  }
};

// Download default template
const downloadDefault = async () => {
  try {
    const response = await templateApi.downloadDefault();
    const blob = new Blob([response.data as BlobPart]);
    saveAs(blob, 'default.docx');
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '下载默认模板失败'));
  }
};

// Delete template
const handleDelete = async (name: string) => {
  if (name === 'default') return;
  try {
    await templateApi.remove(name);
    ElMessage.success('模板已删除');
    await loadTemplates();
    if (currentTemplate.value === name) {
      currentTemplate.value = 'default';
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '删除模板失败'));
  }
};

// Custom variables
const addCustomVar = () => {
  customVars.value.push({ key: '', value: '' });
};

const removeCustomVar = (index: number) => {
  customVars.value.splice(index, 1);
};

// Style check results
const styleCheckItems = computed(() => {
  if (!templateInfo.value?.styles) return [];
  return Object.entries(templateInfo.value.styles).map(([key, info]) => ({
    key,
    displayName: info.displayName,
    found: info.found,
  }));
});

// Export
const handleExport = () => {
  const variables: Record<string, string> = {};

  if (companyName.value.trim()) {
    variables.company_name = companyName.value.trim();
  }
  if (author.value.trim()) {
    variables.author = author.value.trim();
  }

  // Add custom variables
  for (const cv of customVars.value) {
    if (cv.key.trim()) {
      variables[cv.key.trim()] = cv.value.trim();
    }
  }

  emit('update:selectedTemplate', currentTemplate.value);

  if (exportMode.value === 'styles') {
    emit('export', {
      template: undefined,
      variables,
      styles: exportStyles.value,
    });
  } else {
    emit('export', {
      template: currentTemplate.value,
      variables,
      styles: undefined,
    });
  }

  dialogVisible.value = false;
};

const handleCancel = () => {
  dialogVisible.value = false;
};
</script>

<template>
  <el-dialog
    v-model="dialogVisible"
    title="导出 Word 文档"
    width="560px"
    :close-on-click-modal="false"
  >
    <!-- Mode switcher -->
    <div style="margin-bottom: 20px;">
      <div style="font-weight: 600; margin-bottom: 8px; color: #374151;">导出方式</div>
      <el-radio-group v-model="exportMode">
        <el-radio value="styles">样式配置</el-radio>
        <el-radio value="template">使用模板</el-radio>
      </el-radio-group>
    </div>

    <!-- Style configuration (styles mode) -->
    <div v-if="exportMode === 'styles'" style="margin-bottom: 20px;">
      <!-- Heading style -->
      <div style="font-weight: 600; margin-bottom: 8px; color: #374151;">标题样式</div>
      <div style="display: flex; gap: 12px; align-items: center; margin-bottom: 12px;">
        <span style="width: 60px; font-size: 0.875rem; color: #4b5563;">字体:</span>
        <el-select v-model="exportStyles.headingFont" style="flex: 1;">
          <el-option label="黑体" value="黑体" />
          <el-option label="宋体" value="宋体" />
          <el-option label="楷体" value="楷体" />
          <el-option label="微软雅黑" value="微软雅黑" />
        </el-select>
        <span style="width: 60px; font-size: 0.875rem; color: #4b5563;">字号:</span>
        <el-select v-model="exportStyles.headingSize" style="width: 100px;">
          <el-option :label="'14 pt'" :value="14" />
          <el-option :label="'16 pt'" :value="16" />
          <el-option :label="'18 pt'" :value="18" />
          <el-option :label="'22 pt'" :value="22" />
        </el-select>
        <el-switch v-model="exportStyles.headingBold" active-text="加粗" />
      </div>

      <!-- Body style -->
      <div style="font-weight: 600; margin-bottom: 8px; color: #374151;">正文样式</div>
      <div style="display: flex; gap: 12px; align-items: center; margin-bottom: 12px;">
        <span style="width: 60px; font-size: 0.875rem; color: #4b5563;">字体:</span>
        <el-select v-model="exportStyles.bodyFont" style="flex: 1;">
          <el-option label="宋体" value="宋体" />
          <el-option label="黑体" value="黑体" />
          <el-option label="楷体" value="楷体" />
          <el-option label="微软雅黑" value="微软雅黑" />
        </el-select>
        <span style="width: 60px; font-size: 0.875rem; color: #4b5563;">字号:</span>
        <el-select v-model="exportStyles.bodySize" style="width: 100px;">
          <el-option :label="'10.5 pt'" :value="10.5" />
          <el-option :label="'12 pt'" :value="12" />
          <el-option :label="'14 pt'" :value="14" />
        </el-select>
      </div>

      <!-- Page setup -->
      <div style="font-weight: 600; margin-bottom: 8px; color: #374151;">页面设置</div>
      <div style="display: flex; gap: 12px; align-items: center;">
        <span style="width: 60px; font-size: 0.875rem; color: #4b5563;">纸张:</span>
        <el-select v-model="exportStyles.pageSize" style="flex: 1;">
          <el-option label="A4" value="A4" />
          <el-option label="Letter" value="Letter" />
        </el-select>
        <span style="width: 60px; font-size: 0.875rem; color: #4b5563;">页边距:</span>
        <el-select v-model="exportStyles.margin" style="flex: 1;">
          <el-option label="标准" value="normal" />
          <el-option label="窄" value="narrow" />
          <el-option label="宽" value="wide" />
        </el-select>
      </div>
    </div>

    <!-- Template selection (template mode only) -->
    <template v-if="exportMode === 'template'">
    <div style="margin-bottom: 20px;">
      <div style="font-weight: 600; margin-bottom: 8px; color: #374151;">选择模板</div>
      <div style="display: flex; gap: 8px; align-items: center;">
        <el-select
          v-model="currentTemplate"
          placeholder="选择模板"
          style="flex: 1;"
          :loading="loadingTemplates"
        >
          <el-option
            v-for="tpl in templates"
            :key="tpl.name"
            :label="tpl.isDefault ? `${tpl.name}（系统默认）` : tpl.name"
            :value="tpl.name"
          />
        </el-select>
        <el-button :icon="Upload" @click="triggerUpload" title="上传模板">
          上传
        </el-button>
        <el-button :icon="Download" @click="downloadDefault" title="下载默认模板">
          下载
        </el-button>
      </div>
      <input
        ref="fileInputRef"
        type="file"
        accept=".docx"
        style="display: none;"
        @change="handleFileSelected"
      />
    </div>

    <!-- Template Info -->
    <div v-if="templateInfo" v-loading="loadingInfo" style="margin-bottom: 20px;">
      <div style="background: #f9fafb; border-radius: 8px; padding: 12px 16px;">
        <div style="font-weight: 500; margin-bottom: 8px; color: #374151; display: flex; justify-content: space-between; align-items: center;">
          <span>模板信息</span>
          <el-button
            v-if="!templateInfo.isDefault"
            type="danger"
            size="small"
            text
            :icon="Delete"
            @click="handleDelete(templateInfo.name)"
          >
            删除
          </el-button>
        </div>

        <!-- Style check -->
        <div style="display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 8px;">
          <el-tag
            v-for="item in styleCheckItems"
            :key="item.key"
            :type="item.found ? 'success' : 'warning'"
            size="small"
          >
            {{ item.displayName }} {{ item.found ? '✓' : '✗' }}
          </el-tag>
        </div>

        <!-- Page setup & paragraph count -->
        <div style="font-size: 0.8125rem; color: #6b7280; display: flex; gap: 16px;">
          <span>页面: {{ templateInfo.pageSetup }}</span>
          <span>预置段落: {{ templateInfo.preExistingParagraphs }}</span>
        </div>

        <!-- Warnings -->
        <div v-if="templateInfo.warnings.length > 0" style="margin-top: 8px;">
          <div v-for="(warn, idx) in templateInfo.warnings" :key="idx" style="font-size: 0.8125rem; color: #d97706;">
            ⚠ {{ warn }}
          </div>
        </div>
      </div>
    </div>
    </template>

    <!-- Variables -->
    <div style="margin-bottom: 20px;">
      <div style="font-weight: 600; margin-bottom: 8px; color: #374151;">文档变量（可选）</div>
      <div style="display: flex; flex-direction: column; gap: 12px;">
        <div style="display: flex; gap: 12px; align-items: center;">
          <span style="width: 80px; font-size: 0.875rem; color: #4b5563;">公司名称:</span>
          <el-input v-model="companyName" placeholder="输入公司名称" />
        </div>
        <div style="display: flex; gap: 12px; align-items: center;">
          <span style="width: 80px; font-size: 0.875rem; color: #4b5563;">编制人:</span>
          <el-input v-model="author" placeholder="输入编制人" />
        </div>
      </div>
    </div>

    <!-- Custom Variables (collapsible) -->
    <div style="margin-bottom: 8px;">
      <el-collapse>
        <el-collapse-item title="自定义变量" name="customVars">
          <div style="display: flex; flex-direction: column; gap: 8px;">
            <div
              v-for="(cv, idx) in customVars"
              :key="idx"
              style="display: flex; gap: 8px; align-items: center;"
            >
              <el-input v-model="cv.key" placeholder="变量名" style="flex: 1;" />
              <el-input v-model="cv.value" placeholder="值" style="flex: 1;" />
              <el-button :icon="Delete" circle size="small" @click="removeCustomVar(idx)" />
            </div>
            <el-button :icon="Plus" size="small" @click="addCustomVar">
              添加变量
            </el-button>
          </div>
        </el-collapse-item>
      </el-collapse>
    </div>

    <!-- Actions -->
    <template #footer>
      <el-button @click="handleCancel">取消</el-button>
      <el-button type="primary" @click="handleExport">导出</el-button>
    </template>
  </el-dialog>

  <!-- Upload name dialog -->
  <el-dialog
    v-model="showUploadDialog"
    title="上传模板"
    width="400px"
    :close-on-click-modal="false"
  >
    <div>
      <div style="margin-bottom: 8px; font-size: 0.875rem; color: #374151;">模板名称:</div>
      <el-input v-model="uploadName" placeholder="输入模板名称" />
    </div>
    <template #footer>
      <el-button @click="showUploadDialog = false; selectedFile = null">取消</el-button>
      <el-button type="primary" :loading="uploading" @click="confirmUpload">确认上传</el-button>
    </template>
  </el-dialog>
</template>
