<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowLeft } from '@element-plus/icons-vue';
import { useTaskStore } from '../stores/taskStore';
import { getErrorMessage } from '../services/api';
import StepBar from '../components/StepBar.vue';
import DocumentAnalysis from './DocumentAnalysis.vue';
import OutlineEdit from './OutlineEdit.vue';
import ContentEdit from './ContentEdit.vue';

const route = useRoute();
const router = useRouter();
const store = useTaskStore();

const steps = ['标书解析', '目录编辑', '正文编辑'];
const loading = ref(true);

const taskId = route.params.taskId as string;

onMounted(async () => {
  try {
    loading.value = true;
    await store.loadTask(taskId);
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '加载任务失败'));
    router.push('/');
  } finally {
    loading.value = false;
  }
});

const handleBack = () => {
  router.push('/');
};

const handleReset = () => {
  if (!window.confirm('确定要清理所有缓存数据并从头开始吗？')) return;
  store.updateFileContent('');
  store.updateAnalysisResults('', '');
  store.updateOutline(null as any);
  store.updateContentById({});
  store.updateStep(0);
  ElMessage.success('已重置');
};
</script>

<template>
  <div v-if="!loading" style="height: 100%; display: flex; flex-direction: column;">
    <!-- 顶部：任务名称 + 步骤条 -->
    <div style="padding: 0 0 0 0; background: #fff; box-shadow: 0 1px 2px rgba(0,0,0,0.06); z-index: 50;">
      <div style="display: flex; align-items: center; gap: 16px; padding: 16px 24px 0;">
        <el-button text @click="handleBack">
          <el-icon style="margin-right: 4px;"><ArrowLeft /></el-icon>
          返回
        </el-button>
        <h2 style="font-size: 1.125rem; font-weight: 600; color: #111827; margin: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
          {{ store.taskName }}
        </h2>
      </div>
      <div style="padding: 0 24px;">
        <StepBar :steps="steps" :current-step="store.currentStep" />
      </div>
    </div>

    <!-- 页面内容 -->
    <div style="flex: 1; overflow-y: auto; padding: 24px;" id="task-main-scroll">
      <DocumentAnalysis v-if="store.currentStep === 0" />
      <OutlineEdit v-else-if="store.currentStep === 1" />
      <ContentEdit v-else-if="store.currentStep === 2" />
    </div>

    <!-- 底部导航按钮 -->
    <div style="background: #fff; border-top: 1px solid #e5e7eb; padding: 16px 24px; z-index: 50;">
      <div style="display: flex; justify-content: space-between; align-items: center;">
        <div style="display: flex; align-items: center; gap: 12px;">
          <el-button
            v-if="store.currentStep === 0"
            type="danger"
            plain
            @click="handleReset"
            title="清理所有缓存数据，从头开始"
          >
            重置
          </el-button>
          <el-button
            type="success"
            :disabled="store.currentStep === 0"
            @click="store.updateStep(0)"
          >
            首页
          </el-button>
          <el-button
            :disabled="store.currentStep === 0"
            @click="store.prevStep()"
          >
            上一步
          </el-button>
        </div>
        <el-button
          type="primary"
          :disabled="store.currentStep === steps.length - 1"
          @click="store.nextStep()"
        >
          下一步
        </el-button>
      </div>
    </div>
  </div>

  <!-- 加载中 -->
  <div v-else style="display: flex; justify-content: center; align-items: center; height: 100%;">
    <el-text type="info">加载任务中...</el-text>
  </div>
</template>
