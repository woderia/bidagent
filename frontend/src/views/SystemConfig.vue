<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Plus, Edit, Delete, Star, StarFilled } from '@element-plus/icons-vue';
import { modelConfigApi, configApi, getErrorMessage } from '../services/api';
import type { ModelConfig, ModelType } from '../types';

const configs = ref<ModelConfig[]>([]);
const loading = ref(false);

// 弹窗状态
const dialogVisible = ref(false);
const dialogTitle = ref('新建配置');
const editingId = ref<string | null>(null);
const formData = reactive({
  name: '',
  api_key: '',
  base_url: '',
  model_name: '',
  model_type: 'TEXT' as ModelType,
  is_default: false,
});

// 可用模型列表
const availableModels = ref<string[]>([]);
const fetchingModels = ref(false);

// 模型类型分组标签
const typeGroups: { type: ModelType; label: string }[] = [
  { type: 'TEXT', label: '文本模型' },
  { type: 'IMAGE', label: '图片模型' },
  { type: 'VECTOR', label: '向量模型' },
];

const groupedConfigs = computed(() => {
  return typeGroups.map(group => ({
    ...group,
    items: configs.value.filter(c => c.model_type === group.type),
  }));
});

const loadConfigs = async () => {
  try {
    loading.value = true;
    const response = await modelConfigApi.list();
    configs.value = response.data;
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '加载模型配置失败'));
  } finally {
    loading.value = false;
  }
};

onMounted(() => {
  loadConfigs();
});

const resetForm = () => {
  formData.name = '';
  formData.api_key = '';
  formData.base_url = '';
  formData.model_name = '';
  formData.model_type = 'TEXT';
  formData.is_default = false;
};

const handleCreate = () => {
  editingId.value = null;
  dialogTitle.value = '新建配置';
  resetForm();
  availableModels.value = [];
  dialogVisible.value = true;
};

const handleEdit = (config: ModelConfig) => {
  editingId.value = config.id;
  dialogTitle.value = '编辑配置';
  formData.name = config.name;
  formData.api_key = config.api_key;
  formData.base_url = config.base_url || '';
  formData.model_name = config.model_name;
  formData.model_type = config.model_type;
  formData.is_default = config.is_default;
  availableModels.value = [];
  dialogVisible.value = true;
};

const handleSave = async () => {
  if (!formData.name.trim()) {
    ElMessage.warning('请输入配置名称');
    return;
  }
  if (!formData.api_key.trim()) {
    ElMessage.warning('请输入 API Key');
    return;
  }

  try {
    loading.value = true;
    const payload: Partial<ModelConfig> = {
      name: formData.name.trim(),
      api_key: formData.api_key.trim(),
      base_url: formData.base_url.trim(),
      model_name: formData.model_name.trim(),
      model_type: formData.model_type,
      is_default: formData.is_default,
    };

    if (editingId.value) {
      await modelConfigApi.update(editingId.value, payload);
      ElMessage.success('配置更新成功');
    } else {
      await modelConfigApi.create(payload);
      ElMessage.success('配置创建成功');
    }
    dialogVisible.value = false;
    await loadConfigs();
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '保存配置失败'));
  } finally {
    loading.value = false;
  }
};

const handleDelete = async (config: ModelConfig) => {
  try {
    await ElMessageBox.confirm(
      `确定要删除配置"${config.name}"吗？`,
      '确认删除',
      {
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        type: 'warning',
      }
    );
    await modelConfigApi.delete(config.id);
    ElMessage.success('配置已删除');
    await loadConfigs();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error(getErrorMessage(error, '删除配置失败'));
    }
  }
};

const handleSetDefault = async (config: ModelConfig) => {
  try {
    await modelConfigApi.setDefault(config.id);
    ElMessage.success(`已将"${config.name}"设为默认${getTypeLabel(config.model_type)}`);
    await loadConfigs();
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '设置默认失败'));
  }
};

const handleGetModels = async () => {
  if (!formData.api_key.trim()) {
    ElMessage.warning('请先输入 API Key');
    return;
  }
  try {
    fetchingModels.value = true;
    const response = await configApi.getModels(
      formData.api_key.trim(),
      formData.base_url.trim() || 'https://api.openai.com'
    );
    if (response.data.success) {
      availableModels.value = response.data.models;
      if (response.data.models.length > 0 && !response.data.models.includes(formData.model_name)) {
        formData.model_name = response.data.models[0];
      }
      ElMessage.success(`获取到 ${response.data.models.length} 个模型`);
    } else {
      ElMessage.error(response.data.message);
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '获取模型列表失败'));
  } finally {
    fetchingModels.value = false;
  }
};

const getTypeLabel = (type: string) => {
  const group = typeGroups.find(g => g.type === type);
  return group ? group.label : type;
};
</script>

<template>
  <div style="max-width: 960px; margin: 0 auto;">
    <!-- 标题栏 -->
    <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 24px;">
      <h2 style="font-size: 1.5rem; font-weight: 700; color: #111827; margin: 0;">模型配置</h2>
      <el-button type="primary" @click="handleCreate" :loading="loading">
        <el-icon style="margin-right: 8px;"><Plus /></el-icon>
        新建配置
      </el-button>
    </div>

    <!-- 按类型分组显示 -->
    <div v-loading="loading">
      <div v-for="group in groupedConfigs" :key="group.type">
        <div v-if="group.items.length > 0" style="margin-bottom: 24px;">
          <h3 style="font-size: 1rem; font-weight: 600; color: #374151; margin-bottom: 12px;">
            {{ group.label }}
          </h3>
          <div style="display: flex; flex-direction: column; gap: 12px;">
            <el-card
              v-for="config in group.items"
              :key="config.id"
              shadow="hover"
            >
              <div style="display: flex; justify-content: space-between; align-items: center;">
                <div style="flex: 1; min-width: 0;">
                  <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 6px;">
                    <span style="font-size: 1rem; font-weight: 600; color: #111827;">
                      {{ config.name }}
                    </span>
                    <el-tag v-if="config.is_default" type="success" size="small">默认</el-tag>
                  </div>
                  <div style="font-size: 0.85rem; color: #6b7280;">
                    <span>模型: {{ config.model_name }}</span>
                    <span v-if="config.base_url" style="margin-left: 16px;">
                      URL: {{ config.base_url }}
                    </span>
                  </div>
                </div>
                <div style="display: flex; gap: 4px; flex-shrink: 0;">
                  <el-button
                    v-if="!config.is_default"
                    type="warning"
                    text
                    size="small"
                    title="设为默认"
                    @click="handleSetDefault(config)"
                  >
                    <el-icon><Star /></el-icon>
                  </el-button>
                  <el-button
                    v-else
                    type="success"
                    text
                    size="small"
                    title="当前默认"
                  >
                    <el-icon><StarFilled /></el-icon>
                  </el-button>
                  <el-button
                    type="primary"
                    text
                    size="small"
                    title="编辑"
                    @click="handleEdit(config)"
                  >
                    <el-icon><Edit /></el-icon>
                  </el-button>
                  <el-button
                    type="danger"
                    text
                    size="small"
                    title="删除"
                    @click="handleDelete(config)"
                  >
                    <el-icon><Delete /></el-icon>
                  </el-button>
                </div>
              </div>
            </el-card>
          </div>
        </div>
      </div>
      <el-empty v-if="configs.length === 0 && !loading" description="暂无模型配置">
        <el-button type="primary" @click="handleCreate">新建第一个配置</el-button>
      </el-empty>
    </div>

    <!-- 新建/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="500px" @close="dialogVisible = false">
      <el-form label-position="top" size="default">
        <el-form-item label="配置名称">
          <el-input v-model="formData.name" placeholder="例如：GPT-4 主力模型" />
        </el-form-item>

        <el-form-item label="API Key">
          <el-input
            v-model="formData.api_key"
            type="password"
            show-password
            placeholder="输入 API 密钥"
          />
        </el-form-item>

        <el-form-item label="Base URL（可选）">
          <el-input
            v-model="formData.base_url"
            placeholder="留空则使用 https://api.openai.com"
          />
        </el-form-item>

        <el-form-item label="模型名称">
          <div style="display: flex; gap: 8px; width: 100%;">
            <el-select
              v-if="availableModels.length > 0"
              v-model="formData.model_name"
              placeholder="选择模型"
              filterable
              allow-create
              style="flex: 1;"
            >
              <el-option
                v-for="model in availableModels"
                :key="model"
                :label="model"
                :value="model"
              />
            </el-select>
            <el-input
              v-else
              v-model="formData.model_name"
              placeholder="输入模型名称，如 gpt-4o"
              style="flex: 1;"
            />
            <el-button
              :loading="fetchingModels"
              @click="handleGetModels"
            >
              获取可用模型
            </el-button>
          </div>
        </el-form-item>

        <el-form-item label="模型类型">
          <el-select v-model="formData.model_type" style="width: 100%;">
            <el-option label="文本模型" value="TEXT" />
            <el-option label="图片模型" value="IMAGE" />
            <el-option label="向量模型" value="VECTOR" />
          </el-select>
        </el-form-item>

        <el-form-item label="是否默认">
          <el-switch v-model="formData.is_default" />
          <span style="margin-left: 8px; font-size: 0.8rem; color: #9ca3af;">
            每种类型只能有一个默认模型
          </span>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="loading" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
