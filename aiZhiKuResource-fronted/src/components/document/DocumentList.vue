<template>
  <div class="document-list">
    <ResourceListLayout
      :items="dataList"
      :waterfall="waterfall"
      :loading="loading"
    >
      <template #default="{ item }">
        <DocumentCard
          :waterfall="waterfall"
          :document="item"
          :show-op="showOp"
          :can-edit="canEdit"
          :can-delete="canDelete"
          @click="doClick"
          @edit="doEdit"
          @delete="doDelete"
          @share="doShare"
        />
      </template>
    </ResourceListLayout>
    <ShareModal ref="shareModalRef" title="分享文档" :link="shareLink || ''" />
  </div>
</template>

<script setup lang="ts">
import ResourceListLayout from '@/components/resource/ResourceListLayout.vue'
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import DocumentCard from './DocumentCard.vue'
import ShareModal from '@/components/ShareModal.vue'
import { deleteDocument } from '@/api/documentController'

const props = withDefaults(
  defineProps<{
    dataList?: API.DocumentVO[]
    loading?: boolean
    waterfall?: boolean
    showOp?: boolean
    canEdit?: boolean
    canDelete?: boolean
    onReload?: () => void
    /** 进入详情页时写入 query.from，供返回导航使用 */
    navFrom?: 'list' | 'space' | 'home'
  }>(),
  {
    dataList: () => [],
    loading: false,
    showOp: false,
    canEdit: false,
    canDelete: false,
  },
)

const router = useRouter()
const shareModalRef = ref()
const shareLink = ref<string>()

const doClick = (doc: API.DocumentVO) => {
  const query: Record<string, string> = {}
  if (props.navFrom) {
    query.from = props.navFrom
  }
  router.push({ path: `/document/${doc.id}`, query })
}

const doEdit = (doc: API.DocumentVO) => {
  router.push({
    path: '/add_document',
    query: {
      id: doc.id,
      spaceId: doc.spaceId,
    },
  })
}

const doDelete = async (doc: API.DocumentVO) => {
  if (!doc.id) return
  const res = await deleteDocument({ id: doc.id })
  if (res.data.code === 0) {
    message.success('删除成功')
    props.onReload?.()
  } else {
    message.error('删除失败，' + res.data.message)
  }
}

const doShare = (doc: API.DocumentVO) => {
  shareLink.value = `${window.location.protocol}//${window.location.host}/document/${doc.id}`
  shareModalRef.value?.openModal()
}
</script>

<style scoped>
.document-list :deep(.ant-list-item) {
  height: 100%;
}
</style>
