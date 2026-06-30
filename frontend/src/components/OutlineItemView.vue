<script setup lang="ts">
import { computed } from 'vue';
import { ArrowRight, ArrowDown, Document as DocumentIcon, Edit, Delete, Plus } from '@element-plus/icons-vue';
import type { OutlineItem } from '../types';

const props = defineProps<{
  item: OutlineItem;
  level: number;
  expandedItems: Set<string>;
  editingItem: string | null;
  editTitle: string;
  editDescription: string;
}>();

const emit = defineEmits<{
  toggle: [itemId: string];
  startEdit: [item: OutlineItem];
  cancelEdit: [];
  saveEdit: [];
  delete: [itemId: string];
  addChild: [parentId: string];
  'update:editTitle': [value: string];
  'update:editDescription': [value: string];
}>();

const hasChildren = computed(() => props.item.children && props.item.children.length > 0);
const isExpanded = computed(() => props.expandedItems.has(props.item.id));
const isEditing = computed(() => props.editingItem === props.item.id);

const titleColor = computed(() => {
  if (props.level === 0) return '#2563eb';
  if (props.level === 1) return '#16a34a';
  return '#374151';
});
</script>

<template>
  <div :style="{ marginLeft: level > 0 ? '24px' : '0' }">
    <div class="outline-item" style="display: flex; align-items: flex-start; gap: 8px; padding: 8px; border-radius: 4px;">
      <!-- Expand/collapse toggle -->
      <button
        v-if="hasChildren"
        @click="emit('toggle', item.id)"
        style="margin-top: 4px; padding: 2px; border-radius: 4px; border: none; background: transparent; cursor: pointer;"
      >
        <el-icon :size="16" color="#9ca3af">
          <ArrowDown v-if="isExpanded" />
          <ArrowRight v-else />
        </el-icon>
      </button>
      <el-icon v-else :size="16" color="#9ca3af" style="margin-top: 4px;">
        <DocumentIcon />
      </el-icon>

      <div style="flex: 1; min-width: 0;">
        <!-- Edit mode -->
        <div v-if="isEditing">
          <el-input
            :model-value="editTitle"
            @update:model-value="emit('update:editTitle', $event)"
            placeholder="目录标题"
            size="small"
            style="margin-bottom: 8px;"
          />
          <el-input
            :model-value="editDescription"
            @update:model-value="emit('update:editDescription', $event)"
            type="textarea"
            :rows="2"
            placeholder="目录描述"
            size="small"
            style="margin-bottom: 8px;"
          />
          <div style="display: flex; gap: 8px;">
            <el-button type="success" size="small" @click="emit('saveEdit')">保存</el-button>
            <el-button size="small" @click="emit('cancelEdit')">取消</el-button>
          </div>
        </div>

        <!-- Display mode -->
        <div v-else>
          <div style="display: flex; justify-content: space-between; align-items: center;">
            <div style="display: flex; align-items: center; gap: 8px;">
              <span :style="{ fontSize: '0.875rem', fontWeight: 500, color: titleColor }">
                {{ item.id }} {{ item.title }}
              </span>
              <el-tag v-if="item.content" type="success" size="small">已生成内容</el-tag>
            </div>

            <!-- Action buttons -->
            <div class="outline-actions" style="display: flex; gap: 4px;">
              <el-button type="primary" link size="small" @click="emit('startEdit', item)" title="编辑">
                <el-icon :size="12"><Edit /></el-icon>
              </el-button>
              <el-button type="success" link size="small" @click="emit('addChild', item.id)" title="添加子目录">
                <el-icon :size="12"><Plus /></el-icon>
              </el-button>
              <el-button type="danger" link size="small" @click="emit('delete', item.id)" title="删除">
                <el-icon :size="12"><Delete /></el-icon>
              </el-button>
            </div>
          </div>
          <p style="font-size: 0.75rem; color: #6b7280; margin-top: 4px;">{{ item.description }}</p>

          <!-- Show content if leaf -->
          <div
            v-if="item.content && !hasChildren"
            style="margin-top: 8px; padding: 12px; background: #f9fafb; border-radius: 6px; border-left: 4px solid #bfdbfe;"
          >
            <div style="font-size: 0.75rem; color: #4b5563; white-space: pre-wrap;">{{ item.content }}</div>
          </div>
        </div>
      </div>
    </div>

    <!-- Children -->
    <div v-if="hasChildren && isExpanded">
      <OutlineItemView
        v-for="child in item.children"
        :key="child.id"
        :item="child"
        :level="level + 1"
        :expanded-items="expandedItems"
        :editing-item="editingItem"
        :edit-title="editTitle"
        :edit-description="editDescription"
        @toggle="emit('toggle', $event)"
        @start-edit="emit('startEdit', $event)"
        @cancel-edit="emit('cancelEdit')"
        @save-edit="emit('saveEdit')"
        @delete="emit('delete', $event)"
        @add-child="emit('addChild', $event)"
        @update:edit-title="emit('update:editTitle', $event)"
        @update:edit-description="emit('update:editDescription', $event)"
      />
    </div>
  </div>
</template>
