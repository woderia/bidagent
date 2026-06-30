<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Plus, Search, Delete, Edit } from '@element-plus/icons-vue';
import { taskApi, getErrorMessage } from '../services/api';
import type { TaskSummary } from '../types';

const router = useRouter();

const tasks = ref<TaskSummary[]>([]);
const loading = ref(false);
const searchKeyword = ref('');

// 新建任务弹窗
const showCreateDialog = ref(false);
const newTaskName = ref('');

// 内联重命名
const editingTaskId = ref<string | null>(null);
const editingName = ref('');

const filteredTasks = computed(() => {
  const keyword = searchKeyword.value.trim().toLowerCase();
  if (!keyword) return tasks.value;
  return tasks.value.filter((t) => t.name.toLowerCase().includes(keyword));
});

const stepLabels = ['标书解析', '目录编辑', '正文编辑'];

const formatTime = (isoStr: string) => {
  if (!isoStr) return '';
  try {
    return new Date(isoStr).toLocaleString('zh-CN');
  } catch {
    return isoStr;
  }
};

const loadTasks = async () => {
  try {
    loading.value = true;
    const response = await taskApi.listTasks();
    tasks.value = response.data;
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '加载任务列表失败'));
  } finally {
    loading.value = false;
  }
};

onMounted(() => {
  loadTasks();
});

const handleCreateTask = () => {
  newTaskName.value = '';
  showCreateDialog.value = true;
};

const confirmCreateTask = async () => {
  try {
    loading.value = true;
    const name = newTaskName.value.trim() || undefined;
    const response = await taskApi.createTask(name);
    ElMessage.success('任务创建成功');
    showCreateDialog.value = false;
    router.push(`/task/${response.data.id}`);
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '创建任务失败'));
  } finally {
    loading.value = false;
  }
};

const startRename = (task: TaskSummary) => {
  editingTaskId.value = task.id;
  editingName.value = task.name;
};

const saveRename = async (task: TaskSummary) => {
  const trimmed = editingName.value.trim();
  if (!trimmed || trimmed === task.name) {
    editingTaskId.value = null;
    return;
  }
  try {
    await taskApi.updateTask(task.id, { name: trimmed });
    ElMessage.success('重命名成功');
    await loadTasks();
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '重命名失败'));
  } finally {
    editingTaskId.value = null;
  }
};

const cancelRename = () => {
  editingTaskId.value = null;
};

const handleOpenTask = (task: TaskSummary) => {
  router.push(`/task/${task.id}`);
};

const handleDeleteTask = async (task: TaskSummary) => {
  try {
    await ElMessageBox.confirm(`确定要删除任务"${task.name}"吗？此操作不可恢复。`, '确认删除', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await taskApi.deleteTask(task.id);
    ElMessage.success('任务已删除');
    await loadTasks();
  } catch (error) {
    // 用户取消时不报错
    if (error !== 'cancel') {
      ElMessage.error(getErrorMessage(error, '删除任务失败'));
    }
  }
};
</script>

<template>
  <div style="max-width: 960px; margin: 0 auto;">
    <!-- 标题栏 -->
    <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 24px;">
      <h2 style="font-size: 1.5rem; font-weight: 700; color: #111827; margin: 0;">我的任务</h2>
      <el-button type="primary" @click="handleCreateTask" :loading="loading">
        <el-icon style="margin-right: 8px;"><Plus /></el-icon>
        新建任务
      </el-button>
    </div>

    <!-- 搜索栏 -->
    <el-input
      v-model="searchKeyword"
      placeholder="搜索任务名称..."
      :prefix-icon="Search"
      clearable
      style="margin-bottom: 24px;"
    />

    <!-- 任务卡片列表 -->
    <div v-if="filteredTasks.length > 0" style="display: flex; flex-direction: column; gap: 16px;">
      <el-card
        v-for="task in filteredTasks"
        :key="task.id"
        shadow="hover"
        style="cursor: pointer;"
        @click="handleOpenTask(task)"
      >
        <div style="display: flex; justify-content: space-between; align-items: flex-start;">
          <div style="flex: 1; min-width: 0;">
            <div style="display: flex; align-items: center; gap: 12px; margin-bottom: 8px;">
              <!-- 内联编辑模式 -->
              <template v-if="editingTaskId === task.id">
                <el-input
                  v-model="editingName"
                  size="small"
                  style="max-width: 240px;"
                  @keyup.enter="saveRename(task)"
                  @keyup.escape="cancelRename"
                  @blur="saveRename(task)"
                  @click.stop
                  autofocus
                />
              </template>
              <!-- 正常显示模式 -->
              <template v-else>
                <h3 style="font-size: 1.125rem; font-weight: 600; color: #111827; margin: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                  {{ task.name }}
                </h3>
                <el-button text size="small" @click.stop="startRename(task)">
                  <el-icon><Edit /></el-icon>
                </el-button>
              </template>
              <el-tag size="small" :type="task.current_step === 2 ? 'success' : task.current_step === 1 ? 'warning' : 'info'">
                {{ stepLabels[task.current_step] || '标书解析' }}
              </el-tag>
            </div>

            <!-- 状态摘要 -->
            <div style="display: flex; gap: 12px; margin-bottom: 8px; flex-wrap: wrap;">
              <span :style="{ fontSize: '0.75rem', color: task.has_file ? '#22c55e' : '#9ca3af' }">
                {{ task.has_file ? '✓' : '○' }} 已上传文档
              </span>
              <span :style="{ fontSize: '0.75rem', color: task.has_overview ? '#22c55e' : '#9ca3af' }">
                {{ task.has_overview ? '✓' : '○' }} 已解析
              </span>
              <span :style="{ fontSize: '0.75rem', color: task.has_outline ? '#22c55e' : '#9ca3af' }">
                {{ task.has_outline ? '✓' : '○' }} 已生成目录
              </span>
              <span :style="{ fontSize: '0.75rem', color: task.has_content ? '#22c55e' : '#9ca3af' }">
                {{ task.has_content ? '✓' : '○' }} 已生成正文
              </span>
            </div>

            <!-- 时间 -->
            <div style="font-size: 0.75rem; color: #9ca3af;">
              创建: {{ formatTime(task.created_at) }} · 更新: {{ formatTime(task.updated_at) }}
            </div>
          </div>

          <!-- 删除按钮 -->
          <el-button
            type="danger"
            text
            @click.stop="handleDeleteTask(task)"
          >
            <el-icon><Delete /></el-icon>
          </el-button>
        </div>
      </el-card>
    </div>

    <!-- 空状态 -->
    <el-empty v-else-if="!loading" description="还没有任务">
      <el-button type="primary" @click="handleCreateTask">创建第一个任务</el-button>
    </el-empty>

    <!-- 新建任务弹窗 -->
    <el-dialog v-model="showCreateDialog" title="新建任务" width="400px" @close="showCreateDialog = false">
      <el-input
        v-model="newTaskName"
        placeholder="请输入任务名称（可留空）"
        maxlength="100"
        show-word-limit
        @keyup.enter="confirmCreateTask"
        autofocus
      />
      <template #footer>
        <el-button @click="showCreateDialog = false">取消</el-button>
        <el-button type="primary" :loading="loading" @click="confirmCreateTask">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>
