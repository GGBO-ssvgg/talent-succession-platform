<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, ElNotification, type FormInstance, type FormRules } from 'element-plus'
import {
  createUser,
  getRolePermissionIds,
  listLoginLogs,
  listPermissions,
  listRoles,
  listUsers,
  resetUserPassword,
  saveRolePermissions,
  updateUser,
  updateUserStatus,
  type LoginLogVO,
  type SysPermissionVO,
  type SysRoleVO,
  type SysUserForm,
  type SysUserVO,
} from '@/api/systemExt'
import { listDepartments, type Department } from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const activeTab = ref('users')

const canManageUser = computed(() => auth.can('system:user:manage'))
const canManageRole = computed(() => auth.can('system:role:manage'))
const canAudit = computed(() => auth.can('system:audit:view'))

const scopeMap: Record<number, string> = { 1: '全部数据', 2: '本部门', 3: '仅本人' }
const moduleMap: Record<string, string> = {
  archive: '档案底座',
  succession: '梯队风险',
  training: '培训培育',
  promotion: '晋升决策',
  analytics: '分析指标',
  system: '系统平台',
  common: '公共能力',
}

// ---------- 用户 ----------
const userLoading = ref(false)
const users = ref<SysUserVO[]>([])
const userTotal = ref(0)
const enabledTotal = ref(0)
const userQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
})

const departments = ref<Department[]>([])
const { employees: employeeOptions, employeeLoading, searchEmployees } = useEmployeePicker()

async function fetchUsers() {
  userLoading.value = true
  try {
    const [res, enabled] = await Promise.all([
      listUsers({
        pageNo: userQuery.pageNo,
        pageSize: userQuery.pageSize,
        keyword: userQuery.keyword || undefined,
        status: userQuery.status,
      }),
      userQuery.status === null && !userQuery.keyword
        ? listUsers({ pageNo: 1, pageSize: 1, status: 1 })
        : Promise.resolve(null),
    ])
    users.value = res.records
    userTotal.value = res.total
    if (enabled) {
      enabledTotal.value = enabled.total
    }
  } finally {
    userLoading.value = false
  }
}

const refreshEnabled = async () => {
  const res = await listUsers({ pageNo: 1, pageSize: 1, status: 1 })
  enabledTotal.value = res.total
}

function searchUsers() {
  userQuery.pageNo = 1
  fetchUsers()
  refreshEnabled()
}

const statCards = computed(() => [
  { label: '用户总数', value: userTotal.value, unit: '人' },
  { label: '启用账号', value: enabledTotal.value, unit: '人' },
  { label: '角色数量', value: roles.value.length, unit: '个' },
  { label: '权限点数', value: permissions.value.length, unit: '个' },
])

// ---------- 用户弹窗 ----------
const userDialog = ref(false)
const userSaving = ref(false)
const editingUserId = ref<number | null>(null)
const userFormRef = ref<FormInstance>()
/** 编辑时的原始用户名，用于跳过自身的重名校验 */
const originalUsername = ref('')
const saveError = ref('')

const scopeHints: Record<number, string> = {
  1: '可查看全公司数据，通常仅授予高管或平台管理员',
  2: '仅可查看所属部门数据，需选择部门',
  3: '仅可查看本人数据（我的工作台自助页），需关联员工档案',
}

const userForm = reactive<SysUserForm>({
  username: '',
  realName: '',
  employeeId: null,
  deptId: 0,
  dataScope: 2,
  status: 1,
  password: '',
  roleIds: [],
})

/** 用户名唯一性实时校验：输入完成后按精确匹配查一次，接口异常时交给后端兜底。 */
function validateUsername(_rule: unknown, value: string): Promise<void> {
  const name = (value || '').trim()
  if (!name) return Promise.resolve()
  if (editingUserId.value && name === originalUsername.value) return Promise.resolve()
  return listUsers({ pageNo: 1, pageSize: 10, keyword: name }).then(
    (res) => {
      const duplicated = res.records.some(
        (u) => u.username.toLowerCase() === name.toLowerCase() && u.id !== editingUserId.value,
      )
      // 抛错才会被校验器识别为不通过，返回 undefined 表示通过
      if (duplicated) return Promise.reject(new Error('该用户名已被占用'))
    },
    () => undefined,
  )
}

/** 全部数据范围允许不绑定部门（全公司），其余范围必须选具体部门。 */
function validateDept(_rule: unknown, _value: unknown, callback: (error?: Error) => void) {
  if (userForm.dataScope === 1 || userForm.deptId > 0) return callback()
  return callback(new Error('请选择所属部门'))
}

/** 仅本人范围必须关联员工档案，否则「我的工作台」无法取数。 */
function validateEmployee(_rule: unknown, _value: unknown, callback: (error?: Error) => void) {
  if (userForm.dataScope !== 3 || userForm.employeeId) return callback()
  return callback(new Error('仅本人范围必须关联员工'))
}

/** 口令留空表示使用默认口令；填写时限制长度且不允许空格。 */
function validatePassword(_rule: unknown, _value: unknown, callback: (error?: Error) => void) {
  const pwd = (userForm.password || '').trim()
  if (!pwd) return callback()
  if (pwd.length < 6 || pwd.length > 20) return callback(new Error('口令长度需为 6~20 位'))
  if (/\s/.test(pwd)) return callback(new Error('口令不能包含空格'))
  return callback()
}

const userRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    {
      pattern: /^[A-Za-z][A-Za-z0-9_-]{2,19}$/,
      message: '以字母开头，3~20 位，仅支持字母、数字、下划线、连字符',
      trigger: 'blur',
    },
    { validator: validateUsername, trigger: 'blur' },
  ],
  realName: [
    { required: true, message: '请输入姓名', trigger: 'blur' },
    { min: 2, max: 20, message: '姓名长度需为 2~20 位', trigger: 'blur' },
  ],
  deptId: [{ validator: validateDept, trigger: 'change' }],
  employeeId: [{ validator: validateEmployee, trigger: 'change' }],
  roleIds: [
    { type: 'array', required: true, min: 1, message: '至少分配一个角色', trigger: 'change' },
  ],
  password: [{ validator: validatePassword, trigger: 'blur' }],
}

function resetFormValidation() {
  nextTick(() => userFormRef.value?.clearValidate())
}

function openCreateUser() {
  editingUserId.value = null
  originalUsername.value = ''
  saveError.value = ''
  Object.assign(userForm, {
    username: '',
    realName: '',
    employeeId: null,
    deptId: 0,
    dataScope: 2,
    status: 1,
    password: '',
    roleIds: [],
  })
  userDialog.value = true
  resetFormValidation()
  searchEmployees('')
}

function openEditUser(row: SysUserVO) {
  editingUserId.value = row.id
  originalUsername.value = row.username
  saveError.value = ''
  Object.assign(userForm, {
    username: row.username,
    realName: row.realName,
    employeeId: row.employeeId,
    deptId: row.deptId,
    dataScope: row.dataScope,
    status: row.status,
    password: '',
    roleIds: [...row.roleIds],
  })
  userDialog.value = true
  resetFormValidation()
  searchEmployees(row.realName)
}

/** 选中关联员工后回填姓名与部门，减少重复录入与错配。 */
function onEmployeeChange(id: number | null) {
  const emp = employeeOptions.value.find((e) => e.id === id)
  if (!emp) return
  if (!userForm.realName.trim()) userForm.realName = emp.name
  if (emp.deptId && userForm.deptId !== emp.deptId) userForm.deptId = emp.deptId
  userFormRef.value?.clearValidate(['realName', 'deptId'])
}

/** 数据范围切换时同步清掉不再适用的员工关联。 */
function onScopeChange(scope: number) {
  if (scope !== 3) userForm.employeeId = null
  userFormRef.value?.clearValidate(['employeeId', 'deptId'])
}

function scopeLabel(scope: number) {
  return scopeMap[scope] || '未设置'
}

function roleLabels() {
  return roles.value
    .filter((r) => (userForm.roleIds || []).includes(r.id))
    .map((r) => r.roleName)
    .join('、')
}

async function saveUserData(continueCreate = false) {
  if (userSaving.value) return
  saveError.value = ''
  try {
    await userFormRef.value?.validate()
  } catch {
    return
  }
  userSaving.value = true
  try {
    if (editingUserId.value) {
      await updateUser(editingUserId.value, { ...userForm })
      ElMessage.success('用户已更新')
      userDialog.value = false
    } else {
      const created = {
        username: userForm.username.trim(),
        password: (userForm.password || '').trim() || '123456',
      }
      await createUser({ ...userForm })
      await Promise.all([fetchUsers(), refreshEnabled()]).catch(() => undefined)
      if (continueCreate) {
        // 连续录入：保留部门、数据范围与角色，只清空身份与口令
        const keep = {
          deptId: userForm.deptId,
          dataScope: userForm.dataScope,
          roleIds: [...(userForm.roleIds || [])],
        }
        Object.assign(userForm, {
          username: '',
          realName: '',
          employeeId: null,
          status: 1,
          password: '',
          ...keep,
        })
        resetFormValidation()
        ElNotification({
          title: '已创建，可继续录入',
          message: `账号 ${created.username} 创建成功，初始口令 ${created.password}。请通知本人首次登录后修改口令。`,
          type: 'success',
          duration: 5000,
        })
      } else {
        userDialog.value = false
        ElNotification({
          title: '用户创建成功',
          message: `账号 ${created.username} 已创建，角色：${roleLabels() || '无'}，数据范围：${scopeLabel(userForm.dataScope)}。初始口令 ${created.password}，请通知本人首次登录后修改口令。`,
          type: 'success',
          duration: 6000,
        })
      }
    }
  } catch (e) {
    // 具体原因已由请求拦截器提示，这里保留在弹窗内便于修改后重试
    saveError.value =
      (e as { msg?: string }).msg || '保存失败，请检查填写内容后重试'
  } finally {
    userSaving.value = false
  }
}

async function doResetPassword(row: SysUserVO) {
  await ElMessageBox.confirm(`将「${row.realName}」的口令重置为 123456？`, '重置口令', {
    type: 'warning',
  })
  await resetUserPassword(row.id)
  ElMessage.success('口令已重置为 123456')
}

async function toggleStatus(row: SysUserVO) {
  const next = row.status === 1 ? 0 : 1
  await updateUserStatus(row.id, next)
  ElMessage.success(next === 1 ? '账号已启用' : '账号已停用')
  await fetchUsers()
  await refreshEnabled()
}

// ---------- 角色与权限 ----------
const roles = ref<SysRoleVO[]>([])
const permissions = ref<SysPermissionVO[]>([])
const permissionLoading = ref(false)

async function fetchRoles() {
  const [roleList, permList] = await Promise.all([listRoles(), listPermissions()])
  roles.value = roleList
  permissions.value = permList
}

const permissionGroups = computed(() => {
  const map = new Map<string, SysPermissionVO[]>()
  for (const perm of permissions.value) {
    const list = map.get(perm.module) || []
    list.push(perm)
    map.set(perm.module, list)
  }
  return Array.from(map.entries()).map(([module, list]) => ({
    module,
    label: moduleMap[module] || module,
    permissions: list,
  }))
})

const permDrawer = ref(false)
const permSaving = ref(false)
const currentRole = ref<SysRoleVO | null>(null)
const selectedPermIds = ref<number[]>([])

async function openRolePermissions(role: SysRoleVO) {
  currentRole.value = role
  permDrawer.value = true
  permissionLoading.value = true
  try {
    selectedPermIds.value = await getRolePermissionIds(role.id)
  } finally {
    permissionLoading.value = false
  }
}

async function savePermissionsData() {
  if (!currentRole.value) return
  permSaving.value = true
  try {
    await saveRolePermissions(currentRole.value.id, selectedPermIds.value)
    ElMessage.success('角色权限已保存')
    permDrawer.value = false
    await fetchRoles()
  } finally {
    permSaving.value = false
  }
}

function toggleGroup(list: SysPermissionVO[], checked: boolean) {
  const ids = list.map((item) => item.id)
  if (checked) {
    selectedPermIds.value = Array.from(new Set([...selectedPermIds.value, ...ids]))
  } else {
    selectedPermIds.value = selectedPermIds.value.filter((id) => !ids.includes(id))
  }
}

// ---------- 登录日志 ----------
const loginLoading = ref(false)
const loginRows = ref<LoginLogVO[]>([])
const loginTotal = ref(0)
const loginQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  success: null as number | null,
})

async function fetchLoginLogs() {
  if (!canAudit.value) return
  loginLoading.value = true
  try {
    const res = await listLoginLogs({
      pageNo: loginQuery.pageNo,
      pageSize: loginQuery.pageSize,
      keyword: loginQuery.keyword || undefined,
      success: loginQuery.success,
    })
    loginRows.value = res.records
    loginTotal.value = res.total
  } finally {
    loginLoading.value = false
  }
}

function searchLoginLogs() {
  loginQuery.pageNo = 1
  fetchLoginLogs()
}

watch(activeTab, (tab) => {
  if (tab === 'login' && !loginRows.value.length) {
    fetchLoginLogs()
  }
})

onMounted(async () => {
  const [deptList] = await Promise.all([listDepartments(), fetchRoles()])
  departments.value = deptList
  await Promise.all([fetchUsers(), refreshEnabled()])
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Platform Admin</div>
    <h2 class="page-title">用户与角色</h2>
    <p class="page-sub">
      账号、角色、数据范围与权限点分配。功能权限由角色决定，行级范围由用户 data_scope 决定，登录行为全程留痕。
    </p>

    <div class="stat-grid">
      <div v-for="s in statCards" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="tp-tabs">
      <el-tab-pane label="用户管理" name="users">
        <div class="toolbar">
          <div class="filters">
            <el-input
              v-model="userQuery.keyword"
              placeholder="用户名 / 姓名"
              clearable
              style="width: 180px"
              @keyup.enter="searchUsers"
            />
            <el-select v-model="userQuery.status" placeholder="全部状态" clearable style="width: 120px">
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" @click="searchUsers">查询</el-button>
            <el-button
              @click="
                userQuery.keyword = '';
                userQuery.status = null;
                searchUsers()
              "
            >
              重置
            </el-button>
          </div>
          <div class="actions">
            <el-button v-if="canManageUser" type="primary" @click="openCreateUser">新增用户</el-button>
          </div>
        </div>

        <el-table v-loading="userLoading" :data="users" class="flat-table" style="width: 100%">
          <el-table-column label="用户" min-width="170">
            <template #default="{ row }">
              <div class="cell-main">{{ row.realName }}</div>
              <div class="cell-sub">{{ row.username }}</div>
            </template>
          </el-table-column>
          <el-table-column label="部门" min-width="120">
            <template #default="{ row }">{{ row.deptName || '未分配' }}</template>
          </el-table-column>
          <el-table-column label="角色" min-width="150">
            <template #default="{ row }">
              <div class="role-tags">
                <el-tag v-for="name in row.roleNames" :key="name" size="small" type="primary">
                  {{ name }}
                </el-tag>
                <span v-if="!row.roleNames.length" class="cell-sub">未分配角色</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="数据范围" width="104">
            <template #default="{ row }">{{ scopeMap[row.dataScope] || '未设置' }}</template>
          </el-table-column>
          <el-table-column label="最近登录" width="130">
            <template #default="{ row }">
              {{ row.lastLoginTime ? row.lastLoginTime.slice(0, 16).replace('T', ' ') : '从未登录' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="76">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" align="right">
            <template #default="{ row }">
              <div class="row-ops">
                <el-button v-if="canManageUser" link type="primary" @click="openEditUser(row)">编辑</el-button>
                <el-button v-if="canManageUser" link type="warning" @click="doResetPassword(row)">
                  重置口令
                </el-button>
                <el-button
                  v-if="canManageUser"
                  link
                  :type="row.status === 1 ? 'danger' : 'success'"
                  @click="toggleStatus(row)"
                >
                  {{ row.status === 1 ? '停用' : '启用' }}
                </el-button>
                <span v-if="!canManageUser" class="cell-sub">只读</span>
              </div>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无用户</div>
          </template>
        </el-table>

        <div class="pager">
          <el-pagination
            v-model:current-page="userQuery.pageNo"
            v-model:page-size="userQuery.pageSize"
            :total="userTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @size-change="searchUsers"
            @current-change="fetchUsers"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="角色与权限" name="roles">
        <el-table :data="roles" class="flat-table" style="width: 100%">
          <el-table-column label="角色" min-width="180">
            <template #default="{ row }">
              <div class="cell-main">{{ row.roleName }}</div>
              <div class="cell-sub mono">{{ row.roleCode }}</div>
            </template>
          </el-table-column>
          <el-table-column label="默认数据范围" width="130">
            <template #default="{ row }">{{ scopeMap[row.dataScope] || '未设置' }}</template>
          </el-table-column>
          <el-table-column label="用户数" width="90">
            <template #default="{ row }">{{ row.userCount }} 人</template>
          </el-table-column>
          <el-table-column label="权限点" width="90">
            <template #default="{ row }">{{ row.permCount }} 个</template>
          </el-table-column>
          <el-table-column label="说明" min-width="220">
            <template #default="{ row }">{{ row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="104" align="right">
            <template #default="{ row }">
              <el-button v-if="canManageRole" link type="primary" @click="openRolePermissions(row)">
                权限分配
              </el-button>
              <span v-else class="cell-sub">只读</span>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无角色</div>
          </template>
        </el-table>
      </el-tab-pane>

      <el-tab-pane v-if="canAudit" label="登录日志" name="login">
        <div class="toolbar">
          <div class="filters">
            <el-input
              v-model="loginQuery.keyword"
              placeholder="用户名"
              clearable
              style="width: 170px"
              @keyup.enter="searchLoginLogs"
            />
            <el-select v-model="loginQuery.success" placeholder="全部结果" clearable style="width: 120px">
              <el-option label="成功" :value="1" />
              <el-option label="失败" :value="0" />
            </el-select>
            <el-button type="primary" @click="searchLoginLogs">查询</el-button>
          </div>
          <div class="actions">
            <span class="cell-sub">失败原因仅记录粗粒度提示，不记录口令</span>
          </div>
        </div>

        <el-table v-loading="loginLoading" :data="loginRows" class="flat-table" style="width: 100%">
          <el-table-column label="时间" width="138">
            <template #default="{ row }">{{ (row.loginTime || '').slice(0, 16).replace('T', ' ') }}</template>
          </el-table-column>
          <el-table-column label="账号" min-width="130">
            <template #default="{ row }">
              <div class="cell-main">{{ row.username }}</div>
              <div class="cell-sub">#{{ row.userId ?? '-' }} · 部门 {{ row.deptId ?? '-' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.success === 1 ? 'success' : 'danger'">
                {{ row.success === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="ip" label="IP" width="130" />
          <el-table-column label="客户端" min-width="200">
            <template #default="{ row }">
              <span class="cell-sub">{{ row.userAgent || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="失败原因" min-width="130">
            <template #default="{ row }">
              <span class="cell-sub">{{ row.failReason || '-' }}</span>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无登录日志</div>
          </template>
        </el-table>

        <div class="pager">
          <el-pagination
            v-model:current-page="loginQuery.pageNo"
            v-model:page-size="loginQuery.pageSize"
            :total="loginTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @size-change="searchLoginLogs"
            @current-change="fetchLoginLogs"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="userDialog"
      :title="editingUserId ? '编辑用户' : '新增用户'"
      width="640px"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <div class="form-tip">
        功能权限由「角色」决定，可查看的数据由「数据范围」决定；登录口令创建后可在此列表随时重置。
      </div>
      <el-form
        ref="userFormRef"
        :model="userForm"
        :rules="userRules"
        label-position="top"
        :validate-on-rule-change="false"
        @submit.prevent
      >
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="用户名" prop="username">
              <el-input v-model="userForm.username" placeholder="字母开头，3~20 位" clearable />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="姓名" prop="realName">
              <el-input v-model="userForm.realName" placeholder="真实姓名，2~20 位" clearable />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item
              :label="editingUserId ? '新口令（留空不改）' : '初始口令（留空用 123456）'"
              prop="password"
            >
              <el-input
                v-model="userForm.password"
                type="password"
                show-password
                placeholder="6~20 位，可留空"
                clearable
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="所属部门" prop="deptId">
              <el-select
                v-model="userForm.deptId"
                filterable
                placeholder="请选择部门"
                style="width: 100%"
              >
                <el-option
                  v-if="userForm.dataScope === 1"
                  label="全公司（不绑定部门）"
                  :value="0"
                />
                <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="数据范围" prop="dataScope">
              <el-select v-model="userForm.dataScope" style="width: 100%" @change="onScopeChange">
                <el-option label="全部数据" :value="1" />
                <el-option label="本部门" :value="2" />
                <el-option label="仅本人" :value="3" />
              </el-select>
              <div class="field-hint">{{ scopeHints[userForm.dataScope] }}</div>
            </el-form-item>
          </el-col>
          <el-col v-if="userForm.dataScope === 3" :span="24">
            <el-form-item label="关联员工（仅本人范围必填）" prop="employeeId">
              <el-select
                v-model="userForm.employeeId"
                clearable
                filterable
                remote
                :remote-method="searchEmployees"
                :loading="employeeLoading"
                placeholder="搜索姓名或工号"
                style="width: 100%"
                @change="onEmployeeChange"
              >
                <el-option
                  v-for="e in employeeOptions"
                  :key="e.id"
                  :label="`${e.name}（${e.employeeNo}）`"
                  :value="e.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="角色（决定可访问的菜单与功能）" prop="roleIds">
              <el-select
                v-model="userForm.roleIds"
                multiple
                filterable
                placeholder="至少选择一个角色"
                style="width: 100%"
              >
                <el-option
                  v-for="r in roles"
                  :key="r.id"
                  :label="`${r.roleName}（${r.permCount} 个权限点）`"
                  :value="r.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <el-alert
        v-if="saveError"
        :title="saveError"
        type="error"
        show-icon
        :closable="false"
        class="save-error"
      />
      <template #footer>
        <el-button @click="userDialog = false">取消</el-button>
        <el-button v-if="!editingUserId" :loading="userSaving" @click="saveUserData(true)">
          保存并继续新增
        </el-button>
        <el-button type="primary" :loading="userSaving" @click="saveUserData(false)">
          {{ editingUserId ? '保存' : '创建用户' }}
        </el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="permDrawer"
      :title="`权限分配 · ${currentRole?.roleName || ''}`"
      size="680px"
    >
      <div v-loading="permissionLoading">
        <div class="perm-tip">
          勾选即授予该角色对应功能；菜单与接口权限点同时生效，修改后相关用户下一次请求立即按新权限校验。
        </div>
        <div v-for="group in permissionGroups" :key="group.module" class="perm-group">
          <div class="perm-head">
            <div class="group-title">{{ group.label }}（{{ group.permissions.length }}）</div>
            <el-button link type="primary" @click="toggleGroup(group.permissions, true)">全选</el-button>
            <el-button link type="primary" @click="toggleGroup(group.permissions, false)">清空</el-button>
          </div>
          <el-checkbox-group v-model="selectedPermIds" class="perm-checks">
            <el-checkbox v-for="perm in group.permissions" :key="perm.id" :value="perm.id">
              <span class="perm-name">{{ perm.permName }}</span>
              <span class="perm-code mono">{{ perm.permCode }}</span>
            </el-checkbox>
          </el-checkbox-group>
        </div>
      </div>
      <template #footer>
        <el-button @click="permDrawer = false">取消</el-button>
        <el-button v-if="canManageRole" type="primary" :loading="permSaving" @click="savePermissionsData">
          保存权限
        </el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 14px;
}

.stat-card {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 14px 16px;
}

.stat-label {
  font-size: 11.5px;
  color: var(--tp-sub);
}

.stat-value {
  font-size: 24px;
  font-weight: 650;
  margin-top: 6px;
  letter-spacing: -0.03em;
}

.unit {
  font-size: 11px;
  font-weight: 400;
  color: var(--tp-sub);
  margin-left: 4px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.filters,
.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.cell-main {
  font-size: 13px;
  font-weight: 500;
  line-height: 1.4;
}

.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}

.mono {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11.5px;
}

.role-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.row-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.perm-tip {
  font-size: 12px;
  color: var(--tp-sub);
  background: #f7f9fc;
  border-radius: 6px;
  padding: 9px 12px;
  line-height: 1.6;
  margin-bottom: 14px;
}

.form-tip {
  font-size: 12px;
  color: var(--tp-sub);
  background: #f7f9fc;
  border-radius: 6px;
  padding: 9px 12px;
  line-height: 1.6;
  margin-bottom: 14px;
}

.field-hint {
  margin-top: 4px;
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--tp-sub);
}

.save-error {
  margin-top: 4px;
}

.perm-group {
  margin-bottom: 16px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--tp-line);
}

.perm-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.group-title {
  flex: 1;
  font-size: 11px;
  font-weight: 650;
  color: #8a8f99;
  letter-spacing: 0.06em;
}

.perm-checks {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 2px 10px;
}

.perm-name {
  font-size: 12.5px;
  margin-right: 6px;
}

.perm-code {
  color: var(--tp-sub);
}
</style>
