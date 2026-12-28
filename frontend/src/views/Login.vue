<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const loading = ref(false)
const form = reactive({ username: 'admin', password: '123456' })

const accounts = [
  { username: 'admin', label: '系统管理员', desc: '全部数据' },
  { username: 'manager', label: '部门主管', desc: '本部门' },
  { username: 'staff', label: '普通员工', desc: '自助查看本人数据' },
]

function fill(username: string) {
  form.username = username
  form.password = '123456'
}

async function submit() {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  loading.value = true
  try {
    await auth.login(form.username, form.password)
    ElMessage.success('登录成功')
    const redirect = (route.query.redirect as string) || '/home'
    router.replace(redirect)
  } catch {
    // 错误提示由拦截器统一处理
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <div class="shell">
      <aside class="panel">
        <div class="logo">TP</div>
        <h1>智能企业人才梯队建设平台</h1>
        <p class="tagline">人才盘点 · 梯队规划 · 流失预警 · 培训推荐 · 晋升决策</p>
        <ul class="points">
          <li>员工画像与可解释的潜力评分</li>
          <li>关键岗位继任池与储备缺口推演</li>
          <li>Agent 对话式分析，结论可溯源</li>
        </ul>
        <div class="panel-foot">Talent Platform · v1.0</div>
      </aside>

      <main class="card">
        <div class="eyebrow">Sign in</div>
        <h2>欢迎回来</h2>
        <p class="sub">使用演示账号进入，密码统一为 123456</p>

        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="账号">
            <el-input v-model="form.username" size="large" placeholder="用户名" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              type="password"
              size="large"
              show-password
              placeholder="密码"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">
            登录
          </el-button>
        </el-form>

        <div class="demo">
          <div class="demo-title">快速切换（用于验证数据范围）</div>
          <button v-for="a in accounts" :key="a.username" class="demo-item" @click="fill(a.username)">
            <span class="name">{{ a.label }}</span>
            <span class="meta">{{ a.username }} · {{ a.desc }}</span>
          </button>
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.login {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background:
    radial-gradient(circle at 15% 20%, #e9f0ff 0%, rgba(233, 240, 255, 0) 45%),
    radial-gradient(circle at 85% 80%, #eef7ff 0%, rgba(238, 247, 255, 0) 40%),
    #f6f7fb;
  padding: 24px;
}

.shell {
  width: 940px;
  max-width: 100%;
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 14px;
  overflow: hidden;
  box-shadow: 0 20px 50px rgba(16, 24, 40, 0.08);
}

.panel {
  padding: 48px 44px;
  background: linear-gradient(160deg, #f6fbff 0%, #eaf5ff 100%);
  display: flex;
  flex-direction: column;
}

.logo {
  width: 42px;
  height: 42px;
  border-radius: 9px;
  background: linear-gradient(135deg, #2b8bf5, #7cc7ff);
  color: #fff;
  font-weight: 700;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 16px rgba(47, 107, 255, 0.28);
}

.panel h1 {
  font-size: 24px;
  line-height: 1.4;
  letter-spacing: -0.5px;
  margin: 24px 0 10px;
  color: var(--tp-ink);
}

.tagline {
  font-size: 12.5px;
  color: #6b7079;
  margin: 0;
}

.points {
  margin: 34px 0 0;
  padding: 0;
  list-style: none;
  font-size: 13px;
  color: #4b5058;
  line-height: 2.1;
}

.points li::before {
  content: '';
  display: inline-block;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--tp-primary);
  margin-right: 10px;
  vertical-align: middle;
}

.panel-foot {
  margin-top: auto;
  font-size: 10.5px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: #a7abb4;
}

.card {
  padding: 52px 48px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.eyebrow {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--tp-primary);
  margin-bottom: 10px;
}

.card h2 {
  margin: 0 0 6px;
  font-size: 24px;
  letter-spacing: -0.4px;
}

.sub {
  color: var(--tp-sub);
  font-size: 12.5px;
  margin: 0 0 26px;
}

.submit {
  width: 100%;
  margin-top: 4px;
}

.demo {
  margin-top: 26px;
  border-top: 1px dashed var(--tp-line);
  padding-top: 18px;
}

.demo-title {
  font-size: 11.5px;
  color: var(--tp-sub);
  margin-bottom: 10px;
}

.demo-item {
  display: flex;
  width: 100%;
  justify-content: space-between;
  align-items: center;
  border: 1px solid var(--tp-line);
  background: #fbfcfe;
  border-radius: 7px;
  padding: 9px 12px;
  margin-bottom: 8px;
  cursor: pointer;
  font-size: 12.5px;
  color: var(--tp-ink);
  transition: all 0.15s;
}

.demo-item:hover {
  border-color: #d7e1ff;
  background: #f6f9ff;
}

.demo-item .meta {
  color: var(--tp-sub);
  font-size: 11.5px;
}

@media (max-width: 900px) {
  .shell {
    grid-template-columns: 1fr;
  }

  .panel {
    display: none;
  }
}
</style>
