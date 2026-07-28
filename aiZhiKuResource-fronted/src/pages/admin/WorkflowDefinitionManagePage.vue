<template>
  <div id="workflowDefinitionManagePage" class="az-page">
    <a-flex justify="space-between" align="center">
      <h2>工作流定义管理</h2>
    </a-flex>

    <!-- 搜索表单 -->
    <a-form layout="inline" :model="searchParams" @finish="doSearch" class="search-form">
      <a-form-item label="类型">
        <a-select
          v-model:value="searchParams.type"
          placeholder="全部类型"
          allow-clear
          style="min-width: 180px"
        >
          <a-select-option
            v-for="(label, value) in WF_DEF_TYPE_MAP"
            :key="value"
            :value="value"
          >{{ label }}</a-select-option>
        </a-select>
      </a-form-item>
      <a-form-item label="关键词">
        <a-input
          v-model:value="searchParams.searchText"
          placeholder="搜索名称或描述"
          allow-clear
          style="width: 200px"
        />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
      </a-form-item>
    </a-form>

    <!-- 表格 -->
    <a-table
      :columns="columns"
      :data-source="dataList"
      :pagination="pagination"
      :loading="loading"
      :scroll="{ x: 'max-content' }"
      @change="handleTableChange"
      row-key="id"
    >
      <template #bodyCell="{ column, record }">
        <!-- 类型 -->
        <template v-if="column.dataIndex === 'type'">
          <a-tag :color="record.type === 'direct_admin_review' ? 'blue' : 'green'">
            {{ WF_DEF_TYPE_MAP[record.type] || record.type }}
          </a-tag>
        </template>

        <!-- 状态 -->
        <template v-if="column.dataIndex === 'status'">
          <a-switch
            :checked="record.status === 1"
            :loading="statusLoadingMap[record.id]"
            checked-children="启用"
            un-checked-children="禁用"
            @change="(checked: boolean) => handleToggleStatus(record, checked)"
          />
        </template>

        <!-- 步骤配置预览 -->
        <template v-if="column.dataIndex === 'stepsPreview'">
          <a-space wrap v-if="getStepConfig(record).length > 0">
            <a-tag
              v-for="(step, idx) in getStepConfig(record)"
              :key="idx"
              :bordered="false"
            >
              {{ idx + 1 }}. {{ step.name }}
            </a-tag>
          </a-space>
          <span v-else style="color: var(--az-text-tertiary)">未配置</span>
        </template>

        <!-- 创建/更新时间 -->
        <template v-if="column.dataIndex === 'createTime' || column.dataIndex === 'updateTime'">
          {{ formatTime(record[column.dataIndex]) }}
        </template>

        <!-- 操作 -->
        <template v-if="column.dataIndex === 'actions'">
          <a-space>
            <a-button type="link" size="small" @click="openEditModal(record)">编辑</a-button>
          </a-space>
        </template>
      </template>
    </a-table>

    <!-- 编辑弹窗 -->
    <a-modal
      :open="modalVisible"
      title="编辑工作流定义"
      ok-text="保存"
      cancel-text="取消"
      @ok="handleSave"
      @cancel="closeModal"
      :confirm-loading="saving"
      width="640px"
      destroy-on-close
    >
      <a-form layout="vertical" :model="formState">
        <a-form-item label="名称" required>
          <a-input v-model:value="formState.name" placeholder="例如：公共库直接审核" :maxlength="128" />
        </a-form-item>

        <a-form-item label="类型" required>
          <a-select
            v-model:value="formState.type"
            placeholder="选择工作流类型"
            disabled
          >
            <a-select-option
              v-for="(label, value) in WF_DEF_TYPE_MAP"
              :key="value"
              :value="value"
            >{{ label }}</a-select-option>
          </a-select>
        </a-form-item>

        <a-form-item label="描述">
          <a-textarea
            v-model:value="formState.description"
            placeholder="工作流用途说明"
            :rows="3"
            :maxlength="512"
          />
        </a-form-item>

        <a-divider>审批步骤配置</a-divider>

        <div class="steps-editor">
          <div
            v-for="(step, idx) in formState.steps"
            :key="idx"
            class="step-item"
          >
            <div class="step-header">
              <span class="step-number">步骤 {{ idx + 1 }}</span>
              <a-button
                type="link"
                size="small"
                danger
                @click="removeStep(idx)"
                :disabled="formState.steps.length <= 1"
              >
                <template #icon><DeleteOutlined /></template>
              </a-button>
            </div>
            <a-row :gutter="12">
              <a-col :span="12">
                <a-form-item label="步骤名称">
                  <a-input
                    v-model:value="step.name"
                    placeholder="例如：系统管理员审核"
                    :maxlength="64"
                  />
                </a-form-item>
              </a-col>
              <a-col :span="12">
                <a-form-item label="审批人类型">
                  <a-select v-model:value="step.approverType" placeholder="选择审批人类型">
                    <a-select-option
                      v-for="(label, value) in WF_APPROVER_TYPE_MAP"
                      :key="value"
                      :value="value"
                    >{{ label }}</a-select-option>
                  </a-select>
                </a-form-item>
              </a-col>
            </a-row>
          </div>

          <a-button
            type="dashed"
            block
            @click="addStep"
            style="margin-top: 8px"
          >
            <template #icon><PlusOutlined /></template>
            添加审批步骤
          </a-button>
        </div>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { PlusOutlined, DeleteOutlined } from '@ant-design/icons-vue'
import {
  listWorkflowDefinitions,
  getWorkflowDefinitionById,
  updateWorkflowDefinition,
  updateWorkflowDefinitionStatus,
} from '@/api/adminWorkflowController'
import { WF_APPROVER_TYPE_MAP } from '@/constants/workflow'
import dayjs from 'dayjs'

// ── 工作流类型映射 ──
const WF_DEF_TYPE_MAP: Record<string, string> = {
  direct_admin_review: '公共库直接审核',
  team_shared_review: '团队空间审核',
}

// ── 列表 ──
const loading = ref(false)
const dataList = ref<API.WorkflowDefinition[]>([])
const total = ref(0)

const searchParams = reactive<API.WorkflowDefinitionQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  type: undefined,
  searchText: undefined,
})

const pagination = computed(() => ({
  current: searchParams.current ?? 1,
  pageSize: searchParams.pageSize ?? 10,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const columns = [
  { title: '名称', dataIndex: 'name', key: 'name', width: 200, ellipsis: true },
  { title: '类型', dataIndex: 'type', key: 'type', width: 150 },
  { title: '描述', dataIndex: 'description', key: 'description', width: 200, ellipsis: true },
  { title: '步骤预览', dataIndex: 'stepsPreview', key: 'stepsPreview', width: 220 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 100 },
  { title: '创建时间', dataIndex: 'createTime', key: 'createTime', width: 140 },
  { title: '更新时间', dataIndex: 'updateTime', key: 'updateTime', width: 140 },
  { title: '操作', dataIndex: 'actions', key: 'actions', width: 100, fixed: 'right' },
]

// ── 状态切换 ──
const statusLoadingMap = reactive<Record<number, boolean>>({})

const getStepConfig = (record: API.WorkflowDefinition): API.WorkflowStep[] => {
  const config = record.config
  if (Array.isArray(config)) return config
  if (typeof config === 'object' && config !== null) {
    // config 可能是嵌套的 { config: [...] } 或 { steps: [...] }
    const inner = (config as any).config || (config as any).steps
    if (Array.isArray(inner)) return inner
  }
  return []
}

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// ── 数据加载 ──
const fetchData = async () => {
  loading.value = true
  try {
    const res = await listWorkflowDefinitions({ ...searchParams })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取工作流列表失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const handleTableChange = (pag: { current: number; pageSize: number }) => {
  searchParams.current = pag.current
  searchParams.pageSize = pag.pageSize
  fetchData()
}

// ── 状态切换 ──
const handleToggleStatus = async (record: API.WorkflowDefinition, checked: boolean) => {
  if (!record.id) return
  statusLoadingMap[record.id] = true
  try {
    const res = await updateWorkflowDefinitionStatus({
      id: record.id,
      status: checked ? 1 : 0,
    })
    if (res.data.code === 0) {
      message.success(checked ? '已启用' : '已禁用')
      fetchData()
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + (e.message || '网络错误'))
  } finally {
    statusLoadingMap[record.id] = false
  }
}

// ── 编辑弹窗 ──
const modalVisible = ref(false)
const saving = ref(false)
const editingId = ref<number>()

interface StepForm {
  name: string
  approverType: string
  required: boolean
}

const formState = reactive<{
  name: string
  type: string
  description: string
  steps: StepForm[]
}>({
  name: '',
  type: '',
  description: '',
  steps: [],
})

const resetForm = () => {
  formState.name = ''
  formState.type = ''
  formState.description = ''
  formState.steps = [{ name: '', approverType: 'system_admin', required: true }]
}

const addStep = () => {
  formState.steps.push({ name: '', approverType: '', required: true })
}

const removeStep = (idx: number) => {
  if (formState.steps.length <= 1) return
  formState.steps.splice(idx, 1)
}

const openEditModal = async (record: API.WorkflowDefinition) => {
  if (!record.id) return
  editingId.value = record.id

  // 先从列表数据填充
  formState.name = record.name || ''
  formState.type = record.type || ''
  formState.description = record.description || ''

  const configSteps = getStepConfig(record)
  if (configSteps.length > 0) {
    formState.steps = configSteps.map((s) => ({
      name: s.name || '',
      approverType: s.approverType || '',
      required: s.required ?? true,
    }))
  } else {
    formState.steps = [{ name: '', approverType: '', required: true }]
  }

  modalVisible.value = true

  // 异步获取完整详情（确保拿到最新 config）
  try {
    const res = await getWorkflowDefinitionById({ id: record.id })
    if (res.data.code === 0 && res.data.data) {
      const full = res.data.data
      formState.name = full.name || ''
      formState.type = full.type || ''
      formState.description = full.description || ''
      const steps = getStepConfig(full)
      if (steps.length > 0) {
        formState.steps = steps.map((s) => ({
          name: s.name || '',
          approverType: s.approverType || '',
          required: s.required ?? true,
        }))
      }
    }
  } catch {
    // 降级使用列表数据
  }
}

const closeModal = () => {
  modalVisible.value = false
}

const handleSave = async () => {
  if (!formState.name.trim()) {
    message.warning('请输入工作流名称')
    return
  }
  if (!formState.type) {
    message.warning('请选择工作流类型')
    return
  }
  if (formState.steps.length === 0 || !formState.steps[0].name.trim()) {
    message.warning('请至少配置一个审批步骤')
    return
  }

  saving.value = true
  try {
    const body: API.WorkflowDefinitionUpdateRequest = {
      id: editingId.value,
      name: formState.name.trim(),
      type: formState.type,
      description: formState.description.trim() || undefined,
      config: formState.steps
        .filter((s) => s.name.trim())
        .map((s, idx) => ({
          step: idx + 1,
          name: s.name.trim(),
          approverType: s.approverType,
          required: s.required,
        })),
    }

    const res = await updateWorkflowDefinition(body)
    if (res.data.code === 0) {
      message.success('保存成功')
      closeModal()
      fetchData()
    } else {
      message.error('保存失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('保存失败：' + (e.message || '网络错误'))
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped>
#workflowDefinitionManagePage {
  padding-bottom: 24px;
}

.search-form {
  padding: 16px;
  margin: 16px 0;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
  flex-wrap: wrap;
  gap: 8px 0;
}

.steps-editor {
  padding: 4px 0;
}

.step-item {
  padding: 12px 14px;
  margin-bottom: 10px;
  border-radius: 12px;
  border: 1px solid var(--az-border-subtle);
  background: rgba(255, 255, 255, 0.4);
}

.step-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.step-number {
  font-size: 13px;
  font-weight: 700;
  color: var(--az-accent-strong);
}
</style>
