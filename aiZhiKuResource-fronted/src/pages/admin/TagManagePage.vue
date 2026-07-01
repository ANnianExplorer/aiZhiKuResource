<template>
  <div id="tagManagePage">
    <!-- 标题 + 操作按钮 -->
    <div class="admin-page-heading az-glass heading-row">
      <h2>标签管理</h2>
      <div class="action-bar">
        <a-button type="primary" @click="showAddModal">
          <template #icon><PlusOutlined /></template>
          新增标签
        </a-button>
        <a-button :loading="syncDbLoading" @click="handleSyncToDbCount">
          <template #icon><SyncOutlined /></template>
          同步资源数量
        </a-button>
        <a-button :loading="syncSetLoading" @click="handleSyncRebuildSet">
          <template #icon><CloudSyncOutlined /></template>
          重建 Redis Set
        </a-button>
      </div>
    </div>

    <!-- Tab 切换 -->
    <a-tabs v-model:activeKey="activeTab" class="tag-tabs" @change="handleTabChange">
      <a-tab-pane key="official" tab="官方标签">
        <TagTable
          ref="officialTableRef"
          :is-official="1"
          @edit="showEditModal"
        />
      </a-tab-pane>
      <a-tab-pane key="unofficial" tab="非官方标签">
        <TagTable
          ref="unofficialTableRef"
          :is-official="0"
          :show-review="true"
          @edit="showEditModal"
        />
      </a-tab-pane>
      <a-tab-pane key="hot" tab="热门标签" :force-render="true">
        <TagHotChart ref="hotChartRef" />
      </a-tab-pane>
      <a-tab-pane key="cloud" tab="词云" :force-render="true">
        <TagWordCloudChart ref="cloudChartRef" />
      </a-tab-pane>
    </a-tabs>

    <!-- 新增/编辑弹窗 -->
    <a-modal
      v-model:open="modalVisible"
      :title="isEdit ? '编辑标签' : '新增标签'"
      :confirm-loading="modalLoading"
      @ok="handleModalOk"
      @cancel="handleModalCancel"
      ok-text="确定"
      cancel-text="取消"
      :width="520"
    >
      <a-form
        ref="formRef"
        :model="formData"
        :rules="formRules"
        :label-col="{ span: 5 }"
        :wrapper-col="{ span: 19 }"
      >
        <a-form-item label="标签名称" name="name">
          <a-input v-model:value="formData.name" placeholder="请输入标签名称" :maxlength="64" />
        </a-form-item>
        <a-form-item label="颜色" name="color">
          <div class="color-picker-row">
            <input
              type="color"
              :value="formData.color || '#1677ff'"
              @input="(e: any) => (formData.color = e.target.value)"
              class="color-input"
            />
            <a-input
              v-model:value="formData.color"
              placeholder="#1677ff"
              :maxlength="20"
              style="flex: 1"
            />
          </div>
        </a-form-item>
        <a-form-item label="图标" name="icon">
          <a-input
            v-model:value="formData.icon"
            placeholder="emoji 或图标 URL"
            :maxlength="256"
          />
        </a-form-item>
        <a-form-item label="描述" name="description">
          <a-textarea
            v-model:value="formData.description"
            placeholder="标签描述"
            :rows="3"
            :maxlength="256"
            show-count
          />
        </a-form-item>
        <a-form-item label="来源" name="source">
          <a-select v-model:value="formData.source" placeholder="选择来源">
            <a-select-option value="system">系统预设</a-select-option>
            <a-select-option value="user">用户创建</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="官方标签" name="isOfficial">
          <a-switch
            :checked="formData.isOfficial === 1"
            checked-children="是"
            un-checked-children="否"
            @change="(checked: boolean) => (formData.isOfficial = checked ? 1 : 0)"
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, nextTick } from 'vue'
import { message } from 'ant-design-vue'
import { PlusOutlined, SyncOutlined, CloudSyncOutlined } from '@ant-design/icons-vue'
import { addTag, updateTag, syncTagResourceCount, syncTagResourceSet } from '@/api/tagAdminController'
import type { FormInstance, Rule } from 'ant-design-vue/es/form'
import TagTable from '@/components/tag/TagTable.vue'
import TagHotChart from '@/components/tag/TagHotChart.vue'
import TagWordCloudChart from '@/components/tag/TagWordCloudChart.vue'

// ========== Tab ==========
const activeTab = ref('official')
const officialTableRef = ref<InstanceType<typeof TagTable>>()
const unofficialTableRef = ref<InstanceType<typeof TagTable>>()
const hotChartRef = ref<InstanceType<typeof TagHotChart>>()
const cloudChartRef = ref<InstanceType<typeof TagWordCloudChart>>()

// Tab 切换时，图表 Tab 首次可见时触发 resize，解决隐藏状态渲染尺寸为 0 的问题（T-F9）
const handleTabChange = async (key: string) => {
  await nextTick()
  if (key === 'hot') {
    hotChartRef.value?.resize()
  } else if (key === 'cloud') {
    cloudChartRef.value?.resize()
  }
}

// ========== 新增/编辑弹窗 ==========
const modalVisible = ref(false)
const modalLoading = ref(false)
const isEdit = ref(false)
const currentEditId = ref<number | undefined>(undefined)
const formRef = ref<FormInstance>()

const formData = reactive({
  name: '',
  color: '#1677ff',
  icon: undefined as string | undefined,
  description: undefined as string | undefined,
  source: 'system' as string,
  isOfficial: 1 as number,
})

const formRules: Record<string, Rule[]> = {
  name: [{ required: true, message: '请输入标签名称', trigger: 'blur' }],
}

const resetForm = () => {
  formData.name = ''
  formData.color = '#1677ff'
  formData.icon = undefined
  formData.description = undefined
  formData.source = 'system'
  formData.isOfficial = 1
  currentEditId.value = undefined
}

const showAddModal = () => {
  isEdit.value = false
  resetForm()
  modalVisible.value = true
}

const showEditModal = (record: any) => {
  isEdit.value = true
  currentEditId.value = record.id
  formData.name = record.name ?? ''
  formData.color = record.color ?? '#1677ff'
  formData.icon = record.icon
  formData.description = record.description
  formData.source = record.source ?? 'system'
  formData.isOfficial = record.isOfficial ?? 0
  modalVisible.value = true
}

const refreshActiveTable = () => {
  if (activeTab.value === 'official') {
    officialTableRef.value?.refresh()
  } else if (activeTab.value === 'unofficial') {
    unofficialTableRef.value?.refresh()
  }
}

const handleModalOk = async () => {
  try {
    await formRef.value?.validateFields()
  } catch {
    return
  }

  modalLoading.value = true
  try {
    if (isEdit.value && currentEditId.value) {
      const res = await updateTag({
        id: currentEditId.value,
        name: formData.name,
        color: formData.color,
        icon: formData.icon,
        description: formData.description,
        source: formData.source,
        isOfficial: formData.isOfficial,
      })
      if (res.data.code === 0) {
        message.success('更新成功')
        modalVisible.value = false
        refreshActiveTable()
      } else {
        message.error('更新失败：' + (res.data.message ?? '未知错误'))
      }
    } else {
      const res = await addTag({
        name: formData.name,
        color: formData.color,
        icon: formData.icon,
        description: formData.description,
        source: formData.source,
        isOfficial: formData.isOfficial,
      })
      if (res.data.code === 0) {
        message.success('新增成功')
        modalVisible.value = false
        refreshActiveTable()
      } else {
        message.error('新增失败：' + (res.data.message ?? '未知错误'))
      }
    }
  } catch (e) {
    // 网络异常等意外错误（T-F17）
    message.error('操作失败，请稍后重试')
  } finally {
    modalLoading.value = false
  }
}

const handleModalCancel = () => {
  modalVisible.value = false
  // 关闭时重置校验状态，避免下次打开时显示残留错误（T-F16）
  formRef.value?.resetFields()
}

// ========== 同步操作 ==========
const syncDbLoading = ref(false)
const syncSetLoading = ref(false)

const handleSyncToDbCount = async () => {
  syncDbLoading.value = true
  try {
    const res = await syncTagResourceCount()
    if (res.data.code === 0) {
      message.success('标签资源数量同步成功')
      refreshActiveTable()
    } else {
      message.error('同步失败：' + (res.data.message ?? '未知错误'))
    }
  } catch {
    message.error('同步失败，请稍后重试')
  } finally {
    syncDbLoading.value = false
  }
}

const handleSyncRebuildSet = async () => {
  syncSetLoading.value = true
  try {
    const res = await syncTagResourceSet()
    if (res.data.code === 0) {
      message.success('Redis Set 重建成功')
    } else {
      message.error('重建失败：' + (res.data.message ?? '未知错误'))
    }
  } catch {
    message.error('重建失败，请稍后重试')
  } finally {
    syncSetLoading.value = false
  }
}
</script>

<style scoped>
#tagManagePage {
  height: calc(100vh - 120px);
  overflow-y: auto;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
#tagManagePage::-webkit-scrollbar {
  display: none;
}

.heading-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.heading-row h2 {
  margin: 0;
}

.action-bar {
  display: flex;
  gap: 12px;
}

/* Tab 样式优化 */
.tag-tabs {
  margin-top: 4px;
}
:deep(.ant-tabs-nav) {
  margin-bottom: 16px;
}
:deep(.ant-tabs-tab) {
  font-size: 14px;
  font-weight: 500;
}

/* 颜色选择器 */
.color-picker-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.color-input {
  width: 32px;
  height: 32px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  cursor: pointer;
  padding: 0;
}
</style>
