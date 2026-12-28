<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="page">
    <div class="tp-card empty">
      <div class="code">403</div>
      <h3>没有访问权限</h3>
      <p class="hint">
        当前账号（{{ $route.query.from || '该页面' }}）缺少所需的数据或功能权限。
        如需访问，请联系管理员调整角色，或切换到有权限的账号。
      </p>
      <div class="actions">
        <el-button type="primary" @click="router.replace('/home')">返回总览</el-button>
        <el-button @click="router.back()">返回上一页</el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.empty {
  padding: 64px 24px;
  text-align: center;
}

.code {
  font-size: 44px;
  font-weight: 700;
  letter-spacing: -2px;
  color: #d7dbe3;
}

h3 {
  margin: 10px 0 8px;
  font-size: 18px;
}

.hint {
  max-width: 460px;
  margin: 0 auto;
  color: var(--tp-sub);
  font-size: 13px;
  line-height: 1.8;
}

.actions {
  margin-top: 22px;
  display: flex;
  gap: 10px;
  justify-content: center;
}
</style>
