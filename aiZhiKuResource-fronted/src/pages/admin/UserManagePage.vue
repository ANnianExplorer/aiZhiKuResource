<template>
  <div id="userManagePage">
    <div class="admin-page-heading az-glass">
      <div>
        <span class="az-pill">Admin Console</span>
        <h2>用户管理</h2>
        <p>管理用户资料、角色和账号状态。</p>
      </div>
    </div>
    <a-form layout="inline" :model="searchParams" @finish="doSearch">
      <a-form-item label="账号">
        <a-input v-model:value="searchParams.userAccount" placeholder="输入账号" />
      </a-form-item>
      <a-form-item label="用户名">
        <a-input v-model:value="searchParams.userName" placeholder="输入用户名" />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
      </a-form-item>
    </a-form>
    <a-table :columns="column" :dataSource="dataList" :pagination="pagination" @change="doTableChange">
      <template #bodyCell="{ column, record }">
        <template v-if="['userAccount', 'userName', 'userProfile'].includes(column.dataIndex)">
          <div>
            <a-input
              v-if="editableData[record.id]"
              v-model:value="editableData[record.id][column.dataIndex]"
              style="margin: -5px 0"
            />
            <template v-else>
              {{ record[column.dataIndex] }}
            </template>
          </div>
        </template>
        <template v-else-if="column.dataIndex === 'userAvatar'">
          <a-image :src="record.userAvatar" :width="120" />
        </template>
        <template v-else-if="column.dataIndex === 'userRole'">
          <div v-if="record.userRole === 'admin'">
            <a-tag color="green">管理员</a-tag>
          </div>
          <div v-else>
            <a-tag color="blue">普通用户</a-tag>
          </div>
        </template>
        <template v-else-if="column.dataIndex === 'createTime'">
          {{ dayjs(record.createTime).format('YYYY-MM-DD HH:mm:ss') }}
        </template>
        <template v-else-if="column.dataIndex === 'updateTime'">
          {{ dayjs(record.updateTime).format('YYYY-MM-DD HH:mm:ss') }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-space>
            <div class="editable-row-operations">
              <span v-if="editableData[record.id]">
                <a-typography-link @click="save(record.id)">保存</a-typography-link>
                <a-divider type="vertical" />
                <a-popconfirm title="确定取消吗?" @confirm="cancel(record.id)">
                  <a>取消</a>
                </a-popconfirm>
              </span>
              <span v-else>
                <a @click="edit(record.id)">行内编辑</a>
              </span>
            </div>
            <a-button type="primary" size="small" @click="showModal(record)">查看</a-button>
            <a-button danger size="small" @click="doDelete(record.id)">删除</a-button>
          </a-space>
        </template>
      </template>
    </a-table>

    <!-- 用户信息弹窗 -->
    <a-modal
      v-model:open="isModalVisible"
      title="用户信息"
      @ok="handleModalUpdate"
      @cancel="handleModalCancel"
      ok-text="更新"
      cancel-text="取消"
    >
      <a-form :model="currentUser" :label-col="{ span: 4 }" :wrapper-col="{ span: 20 }">
        <a-form-item label="账号">
          <a-input v-model:value="currentUser.userAccount" disabled />
        </a-form-item>
        <a-form-item label="用户名">
          <a-input v-model:value="currentUser.userName" />
        </a-form-item>
        <a-form-item label="头像">
          <a-input v-model:value="currentUser.userAvatar" />
        </a-form-item>
        <a-form-item label="简介">
          <a-textarea v-model:value="currentUser.userProfile" />
        </a-form-item>
        <a-form-item label="角色">
          <a-select v-model:value="currentUser.userRole">
            <a-select-option value="user">普通用户</a-select-option>
            <a-select-option value="admin">管理员</a-select-option>
          </a-select>
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { deleteUser, listUserVoByPage, updateUser } from '@/api/adminUserController'
import { computed, onMounted, reactive, ref, type UnwrapRef } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import dayjs from 'dayjs'
import { cloneDeep } from 'lodash-es'

const column = [
  {
    title: 'id',
    dataIndex: 'id',
  },
  {
    title: '账号',
    dataIndex: 'userAccount',
  },
  {
    title: '用户名',
    dataIndex: 'userName',
  },
  {
    title: '头像',
    dataIndex: 'userAvatar',
  },
  {
    title: '简介',
    dataIndex: 'userProfile',
  },
  {
    title: '用户角色',
    dataIndex: 'userRole',
  },
  {
    title: '创建时间',
    dataIndex: 'createTime',
  },
  {
    title: '更新时间',
    dataIndex: 'updateTime',
  },
  {
    title: '操作',
    key: 'action',
  },
]
// 数据
const dataList = ref([])
const total = ref(0)

// reactive和ref的区别
// reactive（表单、固定结构的对象）: 对象内部属性的修改，不会触发视图更新
// ref（基本类型、需要替换的对象）: 对象内部属性的修改，会触发视图更新
// 搜索条件
const searchParams = reactive<API.UserQueryRequest>({
  current: 1,
  pageSize: 10,
})
// 获取数据
const doSearch = () => {
  // 重置页码
  searchParams.current = 1
  fetchData()
}
// 获取数据
const fetchData = async () => {
  const res = await listUserVoByPage({
    ...searchParams
  })
  if (res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
  console.log(dataList.value)
}

// 分页参数
const pagination = computed(() => {
  return {
    current: searchParams.current ?? 1,
    pageSize: searchParams.pageSize ?? 10,
    total: total.value,
    showSizeChanger: true,
    showTotal: (total) => `共 ${total} 条`,
  }
})

// 表格变化处理
const doTableChange = (page: any) => {
  searchParams.current = page.current
  searchParams.pageSize = page.pageSize
  fetchData()
}

const editableData: UnwrapRef<Record<string, any>> = reactive({});

// 编辑数据
const edit = (id: string) => {
  editableData[id] = cloneDeep(dataList.value.find((item: any) => id === item.id));
};

const save = async (id: string) => {
  const updatedUser = { ...editableData[id] };
  Object.assign(dataList.value.find((item: any) => id === item.id), updatedUser);
  delete editableData[id];
  // 调用后端更新API
  const res = await updateUser(updatedUser);
  if (res.data.code === 0) {
    message.success('更新成功');
    fetchData();
  } else {
    message.error('更新失败');
  }
};

const cancel = (id: string) => {
  delete editableData[id];
};

// 弹窗状态和当前用户信息
const isModalVisible = ref(false);
const currentUser = ref<any>({});

const showModal = (record: any) => {
  currentUser.value = cloneDeep(record);
  isModalVisible.value = true;
};

const handleModalUpdate = async () => {
  const res = await updateUser(currentUser.value);
  if (res.data.code === 0) {
    message.success('更新成功');
    isModalVisible.value = false;
    fetchData();
  } else {
    message.error('更新失败，' + res.data.message);
  }
};

const handleModalCancel = () => {
  isModalVisible.value = false;
};

// 删除数据
const doDelete = async (id: string) => {
  if (!id) {
    return
  }
  const res = await deleteUser({ id })
  if (res.data.code === 0) {
    message.success('删除成功')
    // 刷新数据
    fetchData()
  } else {
    message.error('删除失败')
  }
}

// 页面加载时请求一次
const route = useRoute()

onMounted(() => {
  // 支持从外部跳转携带搜索条件（如空间图谱点击成员 → 预填用户名/账号搜索）
  const q = route.query
  if (q.userName) searchParams.userName = String(q.userName)
  if (q.userAccount) searchParams.userAccount = String(q.userAccount)
  fetchData()
})
</script>


<style scoped>
#userManagePage {
  /* 允许容器滚动，防止受外层布局高度缩减影响 */
  height: calc(100vh - 120px);
  overflow-y: auto;
  /* 隐藏滚动条但保留滚动功能 */
  scrollbar-width: none; /* Firefox */
  -ms-overflow-style: none; /* IE and Edge */
}
/* Chrome, Safari, Opera 隐藏滚动条 */
#userManagePage::-webkit-scrollbar {
  display: none;
}
</style>
