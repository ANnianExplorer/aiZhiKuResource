<template>
  <a-modal v-model:visible="visible" title="批量编辑图片" :footer="false" @cancel="closeModal">
    <a-typography-paragraph type="secondary">* 只对当前页面的图片生效</a-typography-paragraph>
    <!-- 表单项 -->
    <a-form layout="vertical" :model="formData" @finish="handleSubmit">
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
      <a-form-item label="命名规则" name="nameRule">
        <a-input v-model:value="formData.nameRule" placeholder="请输入命名规则，输入 {序号} 可动态生成" />
      </a-form-item>
      <span>
        示例：
        <a-tag color="blue">{男神}</a-tag>
        <a-tag color="green">{女神_}</a-tag>
      </span>
      <a-form-item>
        <a-button type="primary" html-type="submit" style="margin: 30px 200px 30px 200px">提交</a-button>
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup lang="ts">
import { defineProps, ref, withDefaults, defineExpose, reactive, onMounted } from 'vue'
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
const props = withDefaults(defineProps<Props>(), {})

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
