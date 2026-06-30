<script setup lang="ts">
import { computed } from 'vue';
import { Document as DocumentIcon } from '@element-plus/icons-vue';
import MarkdownIt from 'markdown-it';
import type { OutlineItem } from '../types';

const md = new MarkdownIt({ html: false, linkify: true, breaks: true });

const props = defineProps<{
  item: OutlineItem;
  level: number;
  leafItems: OutlineItem[];
  generatingIds: Set<string>;
}>();

const isLeaf = computed(() => !props.item.children || props.item.children.length === 0);

const currentContent = computed(() => {
  if (isLeaf.value) {
    const leaf = props.leafItems.find(l => l.id === props.item.id);
    return leaf?.content || props.item.content;
  }
  return props.item.content;
});

const isGenerating = computed(() => props.generatingIds.has(props.item.id));

const renderedContent = computed(() => {
  if (currentContent.value) {
    return md.render(currentContent.value);
  }
  return '';
});

const titleClass = computed(() => {
  if (props.level === 1) return 'font-size: 1.25rem; font-weight: 700;';
  if (props.level === 2) return 'font-size: 1.125rem; font-weight: 600;';
  return 'font-size: 1rem; font-weight: 600;';
});
</script>

<template>
  <div>
    <!-- Title -->
    <div :style="titleClass + ' color: #111827; margin-bottom: 8px;'">
      {{ item.id }} {{ item.title }}
    </div>

    <!-- Description -->
    <div style="font-size: 0.875rem; color: #4b5563; margin-bottom: 16px;">
      {{ item.description }}
    </div>

    <!-- Content (leaf only) -->
    <div v-if="isLeaf" style="border-left: 4px solid #bfdbfe; padding-left: 16px; margin-bottom: 24px;">
      <div v-if="currentContent" class="markdown-body" v-html="renderedContent" />
      <div v-else style="color: #9ca3af; font-style: italic; padding: 16px 0;">
        <el-icon style="margin-right: 8px; vertical-align: middle;"><DocumentIcon /></el-icon>
        <span v-if="isGenerating" style="color: #2563eb;">正在生成内容...</span>
        <span v-else>内容待生成...</span>
      </div>
    </div>

    <!-- Children -->
    <div v-if="item.children && item.children.length > 0" :style="{ marginLeft: (level * 16) + 'px', marginTop: '16px' }">
      <ContentOutlineView
        v-for="child in item.children"
        :key="child.id"
        :item="child"
        :level="level + 1"
        :leaf-items="leafItems"
        :generating-ids="generatingIds"
      />
    </div>
  </div>
</template>
