<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  completeTask,
  deleteCourse,
  deletePathInstance,
  generatePath,
  getPath,
  listCourseCategories,
  listCourses,
  listEffects,
  listPaths,
  listTemplates,
  saveCourse,
  saveCourseCategory,
  simulatePath,
  type CourseCategoryVO,
  type CourseForm,
  type CourseVO,
  type EffectVO,
  type PathInstanceVO,
  type TemplateVO,
} from '@/api/training'
import { listEmployees, listPositions, type EmployeeVO, type Position } from '@/api/archive'
import { listSkills, type SkillItem } from '@/api/skill'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const activeTab = ref('courses')

// ---------- 课程库 ----------
const categories = ref<CourseCategoryVO[]>([])
const courses = ref<CourseVO[]>([])
const skills = ref<SkillItem[]>([])
const positions = ref<Position[]>([])
const courseLoading = ref(false)
const filter = reactive({ keyword: '', categoryId: null as number | null })

const courseVisible = ref(false)
const courseEditingId = ref<number | null>(null)
const courseForm = reactive<CourseForm>({
  categoryId: 0,
  courseName: '',
  courseType: 'ONLINE',
  skillId: null,
  applicablePositionId: null,
  difficulty: 2,
  durationHours: 8,
  provider: '',
  outline: '',
  status: 1,
})

async function loadCourses() {
  courseLoading.value = true
  try {
    courses.value = await listCourses({
      keyword: filter.keyword || undefined,
      categoryId: filter.categoryId ?? undefined,
    })
  } finally {
    courseLoading.value = false
  }
}

async function loadMeta() {
  const [cats, sk, pos] = await Promise.all([listCourseCategories(), listSkills(), listPositions()])
  categories.value = cats
  skills.value = sk
  positions.value = pos
}

function openCourseCreate() {
  courseEditingId.value = null
  Object.assign(courseForm, {
    categoryId: categories.value[0]?.id ?? 0,
    courseName: '',
    courseType: 'ONLINE',
    skillId: null,
    applicablePositionId: null,
    difficulty: 2,
    durationHours: 8,
    provider: '',
    outline: '',
    status: 1,
  })
  courseVisible.value = true
}

function openCourseEdit(row: CourseVO) {
  courseEditingId.value = row.id
  Object.assign(courseForm, {
    categoryId: row.categoryId,
    courseName: row.courseName,
    courseType: row.courseType,
    skillId: null,
    applicablePositionId: row.applicablePositionId,
    difficulty: row.difficulty,
    durationHours: Number(row.durationHours),
    provider: row.provider,
    outline: row.outline,
    status: row.status,
  })
  courseVisible.value = true
}

async function submitCourse() {
  if (!courseForm.courseName.trim()) {
    ElMessage.warning('请输入课程名称')
    return
  }
  await saveCourse(courseEditingId.value, courseForm)
  ElMessage.success('已保存课程')
  courseVisible.value = false
  loadCourses()
  loadMeta()
}

async function removeCourse(row: CourseVO) {
  try {
    await ElMessageBox.confirm(`删除课程「${row.courseName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteCourse(row.id)
  ElMessage.success('已删除')
  loadCourses()
}

const categoryVisible = ref(false)
const categoryForm = reactive({ categoryName: '', sortNo: 0 })

function openCategoryCreate() {
  categoryForm.categoryName = ''
  categoryForm.sortNo = (categories.value.length + 1) * 10
  categoryVisible.value = true
}

async function submitCategory() {
  if (!categoryForm.categoryName.trim()) {
    ElMessage.warning('请输入分类名称')
    return
  }
  await saveCourseCategory(null, { ...categoryForm })
  ElMessage.success('已新增分类')
  categoryVisible.value = false
  loadMeta()
}

// ---------- 学习路径 ----------
const templates = ref<TemplateVO[]>([])
const paths = ref<PathInstanceVO[]>([])
const pathLoading = ref(false)

const genVisible = ref(false)
const genLoading = ref(false)
const employeeOptions = ref<EmployeeVO[]>([])
const employeeKeyword = ref('')
const genForm = reactive({
  employeeId: 0,
  targetPositionId: 0,
  templateId: null as number | null,
  startDate: '',
})

async function searchEmployees(keyword: string) {
  const res = await listEmployees({ keyword: keyword || undefined, pageSize: 20, status: 1 })
  employeeOptions.value = res.records
}

async function openGenerate() {
  genForm.employeeId = 0
  genForm.targetPositionId = 0
  genForm.templateId = null
  genForm.startDate = ''
  employeeKeyword.value = ''
  await searchEmployees('')
  genVisible.value = true
}

async function submitGenerate() {
  if (!genForm.employeeId || !genForm.targetPositionId) {
    ElMessage.warning('请选择员工与目标岗位')
    return
  }
  genLoading.value = true
  try {
    const res = await generatePath({
      employeeId: genForm.employeeId,
      targetPositionId: genForm.targetPositionId,
      templateId: genForm.templateId || null,
      startDate: genForm.startDate || undefined,
    })
    ElMessage.success(res.message)
    genVisible.value = false
    await loadPaths()
    await openDetail(res.instanceId)
  } finally {
    genLoading.value = false
  }
}

async function loadPaths() {
  pathLoading.value = true
  try {
    paths.value = await listPaths()
  } finally {
    pathLoading.value = false
  }
}

async function doDeletePath(id: number, employeeName: string, targetPosition: string) {
  try {
    await ElMessageBox.confirm(
      `确定删除「${employeeName}」针对「${targetPosition}」的学习路径？此操作不可恢复。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deletePathInstance(id)
    ElMessage.success('已删除学习路径')
    paths.value = paths.value.filter((p) => p.id !== id)
    if (detailVisible.value && currentPath.value?.id === id) {
      detailVisible.value = false
      currentPath.value = null
    }
  } catch {
    // API 错误已由拦截器统一提示，这里不再重复
  }
}

// ---------- 路径详情 / 模拟 ----------
const detailVisible = ref(false)
const currentPath = ref<PathInstanceVO | null>(null)
const effects = ref<EffectVO[]>([])

async function openDetail(id: number) {
  currentPath.value = await getPath(id)
  effects.value = await listEffects(id)
  detailVisible.value = true
}

async function finishTask(taskId: number) {
  if (!currentPath.value) return
  let score = 85
  try {
    const input = await ElMessageBox.prompt('输入考核得分（0-100）', '完成任务', {
      inputValue: '85',
      inputPattern: /^\d{1,3}$/,
      inputErrorMessage: '请输入 0-100 的数字',
    })
    score = Number(input.value)
  } catch {
    return
  }
  await completeTask(currentPath.value.id, taskId, score)
  ElMessage.success('已完成')
  currentPath.value = await getPath(currentPath.value.id)
  await loadPaths()
}

const simVisible = ref(false)
const simForm = reactive({ joinRate: 90, passRate: 85 })
const simResult = ref<EffectVO | null>(null)

function openSimulate() {
  simForm.joinRate = 90
  simForm.passRate = 85
  simResult.value = null
  simVisible.value = true
}

async function submitSimulate() {
  if (!currentPath.value) return
  simResult.value = await simulatePath(currentPath.value.id, simForm.joinRate, simForm.passRate)
  effects.value = await listEffects(currentPath.value.id)
}

const difficultyLabel: Record<number, string> = { 1: '入门', 2: '进阶', 3: '高级' }
const statusLabel: Record<number, string> = { 1: '进行中', 2: '已完成', 3: '已终止' }
const taskStatusLabel: Record<number, string> = { 0: '未开始', 1: '进行中', 2: '已完成' }

const totalHours = computed(() =>
  currentPath.value ? currentPath.value.tasks.reduce((s, t) => s + Number(t.durationHours || 0), 0) : 0,
)

onMounted(async () => {
  const canCourses = auth.can('course:list')
  const canPaths = auth.can('path:list')
  activeTab.value = canCourses ? 'courses' : 'paths'

  const jobs: Promise<unknown>[] = []
  if (canCourses) {
    jobs.push(loadMeta(), loadCourses())
  }
  if (canPaths) {
    jobs.push(loadPaths(), listTemplates().then((list) => (templates.value = list)))
  }
  await Promise.all(jobs)
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Learning</div>
    <h2 class="page-title">智能培训</h2>
    <p class="page-sub">课程库 · 短板驱动的学习路径生成 · 培训效果模拟</p>

    <div class="tab-block">
      <el-tabs v-model="activeTab">
        <el-tab-pane v-if="auth.can('course:list')" label="课程库" name="courses">
          <div class="toolbar">
            <el-input
              v-model="filter.keyword"
              placeholder="课程名称"
              clearable
              style="width: 180px"
              @keyup.enter="loadCourses"
            />
            <el-select v-model="filter.categoryId" placeholder="全部分类" clearable style="width: 150px" @change="loadCourses">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
            <el-button type="primary" @click="loadCourses">查询</el-button>
            <div class="spacer" />
            <el-button v-if="auth.can('course:manage')" @click="openCategoryCreate">新增分类</el-button>
            <el-button v-if="auth.can('course:manage')" type="primary" plain @click="openCourseCreate">
              新增课程
            </el-button>
          </div>

          <el-table v-loading="courseLoading" :data="courses" stripe max-height="520">
            <el-table-column prop="courseName" label="课程" min-width="180" />
            <el-table-column prop="categoryName" label="分类" width="110" />
            <el-table-column prop="skillNames" label="对应技能" width="130" />
            <el-table-column label="难度" width="90">
              <template #default="{ row }">{{ difficultyLabel[row.difficulty] }}</template>
            </el-table-column>
            <el-table-column prop="durationHours" label="时长(h)" width="90" />
            <el-table-column prop="provider" label="来源" width="110" />
            <el-table-column label="操作" width="120">
              <template #default="{ row }">
                <el-button v-if="auth.can('course:manage')" link type="primary" @click="openCourseEdit(row)">
                  编辑
                </el-button>
                <el-button v-if="auth.can('course:manage')" link type="danger" @click="removeCourse(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="auth.can('path:list')" label="学习路径" name="paths">
          <div class="toolbar">
            <span class="hint">按目标岗位胜任力诊断短板，自动匹配课程并分阶段排期</span>
            <div class="spacer" />
            <el-button v-if="auth.can('path:generate')" type="primary" @click="openGenerate">生成学习路径</el-button>
          </div>

          <el-table v-loading="pathLoading" :data="paths" stripe>
            <el-table-column prop="employeeName" label="员工" width="100" />
            <el-table-column prop="deptName" label="部门" width="120" />
            <el-table-column prop="targetPositionName" label="目标岗位" min-width="140" />
            <el-table-column prop="gapSkills" label="短板诊断" min-width="260" show-overflow-tooltip />
            <el-table-column label="进度" width="160">
              <template #default="{ row }">
                <el-progress :percentage="Number(row.progress)" :stroke-width="10" />
              </template>
            </el-table-column>
            <el-table-column label="周期" width="200">
              <template #default="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 2 ? 'success' : 'info'">
                  {{ statusLabel[row.status] }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="160" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openDetail(row.id)">查看</el-button>
                <el-button link type="danger" @click="doDeletePath(row.id, row.employeeName, row.targetPositionName)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="courseVisible" :title="courseEditingId ? '编辑课程' : '新增课程'" width="600px">
      <el-form label-position="top">
        <el-form-item label="课程名称">
          <el-input v-model="courseForm.courseName" maxlength="40" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="courseForm.categoryId" style="width: 100%">
                <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="对应技能">
              <el-select v-model="courseForm.skillId" filterable clearable style="width: 100%">
                <el-option v-for="s in skills" :key="s.id" :label="s.name" :value="s.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="适用岗位">
          <el-select v-model="courseForm.applicablePositionId" filterable clearable style="width: 100%">
            <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="难度">
              <el-select v-model="courseForm.difficulty" style="width: 100%">
                <el-option label="入门" :value="1" />
                <el-option label="进阶" :value="2" />
                <el-option label="高级" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="时长(h)">
              <el-input-number
                v-model="courseForm.durationHours"
                :min="1"
                :max="120"
                :precision="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="来源">
          <el-input v-model="courseForm.provider" maxlength="30" />
        </el-form-item>
        <el-form-item label="课程大纲">
          <el-input v-model="courseForm.outline" type="textarea" :rows="3" maxlength="300" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="courseVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCourse">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="categoryVisible" title="新增课程分类" width="420px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="categoryForm.categoryName" maxlength="20" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="categoryForm.sortNo"
            :min="0"
            :max="999"
            :controls="false"
            style="width: 120px"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCategory">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="genVisible" title="生成学习路径" width="600px">
      <el-form label-position="top">
        <el-form-item label="员工">
          <el-select
            v-model="genForm.employeeId"
            filterable
            remote
            :remote-method="searchEmployees"
            placeholder="输入姓名或工号搜索"
            style="width: 100%"
          >
            <el-option
              v-for="e in employeeOptions"
              :key="e.id"
              :label="`${e.name}（${e.deptName} · ${e.positionName}）`"
              :value="e.id"
            />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="目标岗位">
              <el-select v-model="genForm.targetPositionId" filterable style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始日期">
              <el-date-picker v-model="genForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="参考模板">
          <el-select v-model="genForm.templateId" clearable placeholder="可不选，按岗位自动生成" style="width: 100%">
            <el-option v-for="t in templates" :key="t.id" :label="t.templateName" :value="t.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="genVisible = false">取消</el-button>
        <el-button type="primary" :loading="genLoading" @click="submitGenerate">生成</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="`${currentPath?.employeeName || ''} · 学习路径`" size="720px">
      <div v-if="currentPath">
        <div class="path-head">
          <div>
            <div class="label">目标岗位</div>
            <div class="value">{{ currentPath.targetPositionName }}</div>
          </div>
          <div>
            <div class="label">周期</div>
            <div class="value">{{ currentPath.startDate }} ~ {{ currentPath.endDate }}</div>
          </div>
          <div>
            <div class="label">总课时</div>
            <div class="value">{{ totalHours }} h</div>
          </div>
          <el-button v-if="auth.can('effect:simulate')" type="primary" plain @click="openSimulate">
            效果模拟
          </el-button>
        </div>

        <el-alert type="info" :closable="false" :title="`短板诊断：${currentPath.gapSkills}`" style="margin-bottom: 12px" />

        <el-table :data="currentPath.tasks" size="small" stripe>
          <el-table-column label="阶段" width="80">
            <template #default="{ row }">第 {{ row.stageNo }} 阶段</template>
          </el-table-column>
          <el-table-column prop="courseName" label="课程" min-width="200" />
          <el-table-column label="难度" width="80">
            <template #default="{ row }">{{ difficultyLabel[row.difficulty] }}</template>
          </el-table-column>
          <el-table-column prop="durationHours" label="时长(h)" width="90" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.taskStatus === 2 ? 'success' : 'info'">
                {{ taskStatusLabel[row.taskStatus] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="score" label="得分" width="80" />
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button
                v-if="row.taskStatus !== 2 && auth.can('path:generate')"
                link
                type="primary"
                @click="finishTask(row.id)"
              >
                完成
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="effects.length" class="effects">
          <div class="section-title">效果模拟记录</div>
          <el-table :data="effects" size="small">
            <el-table-column prop="joinRate" label="参与率%" width="100" />
            <el-table-column prop="passRate" label="通过率%" width="100" />
            <el-table-column prop="scoreBefore" label="培训前" width="90" />
            <el-table-column prop="scoreAfter" label="培训后" width="90" />
            <el-table-column prop="improveValue" label="提升" width="90" />
            <el-table-column prop="createTime" label="时间" min-width="160" />
          </el-table>
        </div>
      </div>
    </el-drawer>

    <el-dialog v-model="simVisible" title="培训效果模拟" width="480px">
      <el-form label-position="top">
        <el-form-item label="参与率%">
          <el-slider v-model="simForm.joinRate" :min="0" :max="100" show-input :show-input-controls="false" />
        </el-form-item>
        <el-form-item label="通过率%">
          <el-slider v-model="simForm.passRate" :min="0" :max="100" show-input :show-input-controls="false" />
        </el-form-item>
      </el-form>
      <el-alert
        v-if="simResult"
        type="success"
        :closable="false"
        :title="`能力匹配 ${simResult.scoreBefore} → ${simResult.scoreAfter}，提升 ${simResult.improveValue}`"
      />
      <template #footer>
        <el-button @click="simVisible = false">关闭</el-button>
        <el-button type="primary" @click="submitSimulate">开始模拟</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 4px 0 14px;
  flex-wrap: wrap;
}

.spacer {
  flex: 1;
}

.hint {
  font-size: 12px;
  color: var(--tp-sub);
}

.path-head {
  display: flex;
  align-items: center;
  gap: 32px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 14px 18px;
  margin-bottom: 14px;
}

.path-head .label {
  font-size: 12px;
  color: var(--tp-sub);
}

.path-head .value {
  font-size: 14px;
  font-weight: 600;
}

.effects {
  margin-top: 18px;
}

.section-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
</style>
