import { createRouter, createWebHistory } from 'vue-router';

const routes = [
  {
    path: '/',
    name: 'TaskList',
    component: () => import('../views/TaskList.vue'),
  },
  {
    path: '/config',
    name: 'SystemConfig',
    component: () => import('../views/SystemConfig.vue'),
  },
  {
    path: '/task/:taskId',
    name: 'TaskWorkflow',
    component: () => import('../views/TaskWorkflow.vue'),
  },
];

export default createRouter({
  history: createWebHistory(),
  routes,
});
