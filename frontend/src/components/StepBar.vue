<script setup lang="ts">
defineProps<{
  steps: string[];
  currentStep: number;
}>();
</script>

<template>
  <div style="padding: 20px 0;">
    <el-steps :active="currentStep" finish-status="success" align-center>
      <el-step v-for="(step, index) in steps" :key="index" :title="step" />
    </el-steps>
  </div>
</template>
