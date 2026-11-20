<template>
  <a-modal v-model:open="visible" title="批量编辑图片" :width="460" :footer="null" @cancel="closeModal">
    <p class="batch-note">仅编辑当前页的图片</p>
    <a-form class="batch-form" layout="vertical" :model="formData" @finish="handleSubmit">
      <a-form-item label="分类" name="category">
        <a-auto-complete
          v-model:value="formData.category"
          :options="categoryOptions"
          placeholder="请输入分类"
          allowClear
        />
      </a-form-item>
      <a-form-item label="标签" name="tags">
        <a-select
          v-model:value="formData.tags"
          mode="tags"
          placeholder="请输入标签"
          allowClear
        />
      </a-form-item>
      <a-form-item label="可见性" name="visibility">
        <a-select v-model:value="formData.visibility" placeholder="不修改" allowClear>
          <a-select-option value="shared">公开分享</a-select-option>
          <a-select-option value="team">团队可见</a-select-option>
          <a-select-option value="private">仅自己可见</a-select-option>
        </a-select>
      </a-form-item>
      <a-form-item label="命名规则" name="nameRule" class="batch-wide">
        <a-input v-model:value="formData.nameRule" placeholder="例如 摄影作品-{序号}" allow-clear />
      </a-form-item>
      <div class="batch-actions batch-wide">
        <a-button @click="closeModal">取消</a-button>
        <a-button type="primary" html-type="submit">保存修改</a-button>
      </div>
    </a-form>
  </a-modal>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { editPictureByBatch } from '@/api/pictureController'
import { listCategoryForUser } from '@/api/categoryController'
import { message } from 'ant-design-vue'

// 定义组件属性类型
interface Props {
  pictureList: API.PictureVO[]
  spaceId: number
  onSuccess: () => void
}

// 给组件指定初始值
const props = defineProps<Props>()

// 控制弹窗可见性
const visible = ref(false)

// 打开弹窗
const openModal = () => {
  visible.value = true
}

// 关闭弹窗
const closeModal = () => {
  visible.value = false
}

// 暴露函数给父组件
defineExpose({
  openModal,
})

// 初始化表单数据
const formData = reactive({
  category: '', // 分类
  tags: [], // 标签
  nameRule: '', // 命名规则
  visibility: undefined as string | undefined,
})

const categoryOptions = ref<{ value: string; label: string }[]>([])

// 从分类树中提取名称作为下拉选项
const getTagCategoryOptions = async () => {
  try {
    const res = await listCategoryForUser()
    if (res.data.code === 0 && res.data.data) {
      const names: string[] = []
      const walk = (nodes: any[]) => {
        for (const n of nodes) {
          if (n.name) names.push(n.name)
          if (n.children?.length) walk(n.children)
        }
      }
      walk(res.data.data)
      categoryOptions.value = names.map((name) => ({ value: name, label: name }))
    }
  } catch {
    // 降级：分类数据不影响编辑
  }
}

/**
 * 提交表单
 */
const handleSubmit = async (values: any) => {
  if (!props.pictureList || props.pictureList.length === 0) {
    return;
  }
  const res = await editPictureByBatch({
    spaceId: props.spaceId,
    pictureIdList: props.pictureList.map((picture) => picture.id),
    ...values,
  })
  if (res.data.code === 0) {
    message.success('批量编辑成功')
    props.onSuccess()
    closeModal()
  } else {
    message.error('批量编辑失败，' + res.data.message)
  }
}

onMounted(() => {
  getTagCategoryOptions()
})
</script>

<style scoped>
.batch-note {
  margin: 0 0 10px;
  color: var(--az-text-secondary);
  font-size: 13px;
}

.batch-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 12px;
}

.batch-form :deep(.ant-form-item) {
  margin: 0;
}

.batch-form :deep(.ant-form-item-label) {
  padding-bottom: 3px;
}

.batch-wide {
  grid-column: 1 / -1;
}

.batch-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
