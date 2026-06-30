<script setup lang="ts">
import { useRoute } from 'vue-router';

const route = useRoute();
</script>

<template>
  <el-container style="height: 100vh; overflow: hidden;">
    <!-- 左侧导航栏 -->
    <el-aside width="200px" style="border-right: 1px solid #e5e7eb; background: #fff;">
      <div style="padding: 20px 16px 12px;">
        <h1 style="font-size: 1.125rem; font-weight: 700; color: #111827; margin: 0; white-space: nowrap;">AI写标书助手</h1>
      </div>
      <el-menu :router="true" :default-active="route.path" style="border-right: none;">
        <el-menu-item index="/">📋 任务列表</el-menu-item>
        <el-menu-item index="/config">⚙️ 模型配置</el-menu-item>
      </el-menu>
    </el-aside>

    <!-- 主内容区域 -->
    <el-main style="padding: 0; overflow: hidden;">
      <div id="app-main-scroll" style="height: 100%; overflow-y: auto; padding: 24px;">
        <router-view />
      </div>
    </el-main>
  </el-container>
</template>
