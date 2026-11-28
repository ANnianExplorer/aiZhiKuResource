import { createRouter, createWebHistory } from 'vue-router'
import UserLoginPage from '@/pages/user/UserLoginPage.vue'
import UserRegisterPage from '@/pages/user/UserRegisterPage.vue'
import BindPhonePage from '@/pages/user/BindPhonePage.vue'
import BindEmailPage from '@/pages/user/BindEmailPage.vue'
import BindWechatPage from '@/pages/user/BindWechatPage.vue'
import UserManagePage from '@/pages/admin/UserManagePage.vue'
import PictureManagePage from '@/pages/admin/PictureManagePage.vue'
import HomePage from '@/pages/HomePage.vue'
import ACCESS_ENUM from '@/access/accessEnum'
import NoAuth from '@/views/NoAuth.vue'
import AddPicturePage from '@/pages/picture/addPicturePage.vue'
import SearchPicturePage from '@/components/picture/SearchPicturePage.vue'
import PictureDetailPage from '@/pages/picture/PictureDetailPage.vue'
import No_404 from '@/views/No_404.vue'
import AddPictureBatchPage from '@/pages/admin/addPictureBatchPage.vue'
import SpaceManagePage from '@/pages/admin/SpaceManagePage.vue'
import AddSpacePage from '@/pages/space/AddSpacePage.vue'
import MySpacePage from '@/pages/space/MySpacePage.vue'
import SpaceDetailPage from '@/pages/space/SpaceDetailPage.vue'
import SpaceAnalyzePage from '@/pages/analyze/SpaceAnalyzePage.vue'
import SpaceUserManagePage from '@/pages/admin/SpaceUserManagePage.vue'
import AdminDashboardPage from '@/pages/admin/AdminDashboardPage.vue'
// 9 - 架构优化：系统可观测性优化
import SystemMonitorPage from '@/pages/admin/SystemMonitorPage.vue'
import CategoryManagePage from '@/pages/admin/CategoryManagePage.vue'
import TagManagePage from '@/pages/admin/TagManagePage.vue'
import MyLikesPage from '@/pages/interaction/MyLikesPage.vue'
import MyFavoritesPage from '@/pages/interaction/MyFavoritesPage.vue'
import MyCommentsPage from '@/pages/interaction/MyCommentsPage.vue'
import MyWorkflowPage from '@/pages/interaction/MyWorkflowPage.vue'
import MyViolationPage from '@/pages/interaction/MyViolationPage.vue'
import SpaceWorkflowApprovalPage from '@/pages/space/SpaceWorkflowApprovalPage.vue'
import WorkflowManagePage from '@/pages/admin/WorkflowManagePage.vue'
import WorkflowDefinitionManagePage from '@/pages/admin/WorkflowDefinitionManagePage.vue'
import AiAuditRecordManagePage from '@/pages/admin/AiAuditRecordManagePage.vue'
import AiAuditStatsPage from '@/pages/admin/AiAuditStatsPage.vue'
import ContentViolationLogManagePage from '@/pages/admin/ContentViolationLogManagePage.vue'
import ContentViolationAppealManagePage from '@/pages/admin/ContentViolationAppealManagePage.vue'
import InteractionManagePage from '@/pages/admin/InteractionManagePage.vue'
import CommentManagePage from '@/pages/admin/CommentManagePage.vue'
import SensitiveWordManagePage from '@/pages/admin/SensitiveWordManagePage.vue'
import SpaceMemberUniversePage from '@/pages/admin/SpaceMemberUniversePage.vue'
import SpaceAnalyzeManagePage from '@/pages/admin/SpaceAnalyzeManagePage.vue'
import AddDocumentPage from '@/pages/document/AddDocumentPage.vue'
import DocumentDetailPage from '@/pages/document/DocumentDetailPage.vue'
import DocumentListPage from '@/pages/document/DocumentListPage.vue'
import DocumentManagePage from '@/pages/admin/DocumentManagePage.vue'
import AddVideoPage from '@/pages/video/AddVideoPage.vue'
import VideoDetailPage from '@/pages/video/VideoDetailPage.vue'
import VideoListPage from '@/pages/video/VideoListPage.vue'
import VideoManagePage from '@/pages/admin/VideoManagePage.vue'
import AboutPage from '@/pages/AboutPage.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  /*  routes: [
    {
      path: '/',
      name: 'home',
      component: HomeView,
    },
    {
      path: '/about',
      name: 'about',
      // route level code-splitting
      // this generates a separate chunk (About.[hash].js) for this route
      // which is lazy-loaded when the route is visited.
      component: () => import('../views/AboutView.vue'),
    },
  ],*/
  routes: [
    {
      path: '/',
      name: '主页',
      component: HomePage,
    },
    {
      path: '/about',
      name: '关于平台',
      component: AboutPage,
    },
    {
      path: '/user/login',
      name: '用户登录',
      component: UserLoginPage,
      meta: {
        // standalone：App.vue 中直接渲染，不套 BasicLayout（无顶栏/侧栏）
        layout: 'standalone',
      },
    },
    {
      path: '/user/register',
      name: '用户注册',
      component: UserRegisterPage,
      meta: {
        layout: 'standalone',
      },
    },
    {
      path: '/user/bindphone',
      name: '绑定手机号',
      component: BindPhonePage,
      meta: {
        layout: 'standalone',
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/user/bindemail',
      name: '绑定邮箱',
      component: BindEmailPage,
      meta: {
        layout: 'standalone',
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/user/bindwechat',
      name: '绑定微信',
      component: BindWechatPage,
      meta: {
        layout: 'standalone',
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/admin',
      redirect: '/admin/dashboard',
    },
    {
      path: '/admin/login',
      name: '管理员登录',
      redirect: to => ({
        path: '/user/login',
        query: { redirect: typeof to.query.redirect === 'string' && to.query.redirect.startsWith('/admin/')
          ? to.query.redirect : '/admin/dashboard' },
      }),
      meta: {
        layout: 'standalone',
      },
    },
    {
      path: '/admin/dashboard',
      name: '管理员控制台',
      component: AdminDashboardPage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '管理员控制台',
      },
    },
    {
      path: '/admin/categoryManage',
      name: '分类管理',
      component: CategoryManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '分类管理',
      },
    },
    {
      path: '/admin/tagManage',
      name: '标签管理',
      component: TagManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '标签管理',
      },
    },
    {
      path: '/admin/interactionManage',
      name: '互动管理',
      component: InteractionManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '互动管理',
      },
    },
    {
      path: '/admin/commentManage',
      name: '评论管理',
      component: CommentManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '评论管理',
      },
    },
    {
      path: '/admin/sensitiveWordManage',
      name: '敏感词管理',
      component: SensitiveWordManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '敏感词管理',
      },
    },
    {
      path: '/admin/spaceMemberManage',
      name: '空间成员管理图谱',
      component: SpaceMemberUniversePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '空间成员管理',
      },
    },
    {
      path: '/admin/userManage',
      name: '用户管理',
      component: UserManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '用户管理',
      },
    },
    {
      path: '/admin/pictureManage',
      name: '图片管理',
      component: PictureManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '图片管理',
      },
    },
    {
      path: '/admin/documentManage',
      name: '文档管理',
      component: DocumentManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '文档管理',
      },
    },
    {
      path: '/admin/videoManage',
      name: '视频管理',
      component: VideoManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '视频管理',
      },
    },
    {
      path: '/admin/workflowManage',
      name: '工作流审批',
      component: WorkflowManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '工作流审批',
      },
    },
    {
      path: '/admin/workflowDefinitionManage',
      name: '工作流定义管理',
      component: WorkflowDefinitionManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '工作流定义管理',
      },
    },
    {
      path: '/admin/aiAuditRecord',
      name: 'AI 审核记录',
      component: AiAuditRecordManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: 'AI 审核记录',
      },
    },
    {
      path: '/admin/aiAudit/stats',
      name: 'AI 审核统计',
      component: AiAuditStatsPage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: 'AI 审核统计',
      },
    },
    {
      path: '/admin/contentViolation',
      name: '违规日志',
      component: ContentViolationLogManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '违规日志',
      },
    },
    {
      path: '/admin/contentViolationAppeal',
      name: '复核申请',
      component: ContentViolationAppealManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '复核申请',
      },
    },
    {
      path: '/admin/spaceManage',
      name: '空间管理',
      component: SpaceManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '空间管理',
      },
    },
    {
      path: '/admin/spaceAnalyze',
      name: '后台空间分析',
      component: SpaceAnalyzeManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '空间分析',
      },
    },
    {
      path: '/admin/pictureBatch',
      name: '后台批量创建图片',
      component: AddPictureBatchPage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '批量创建图片',
      },
    },
    {
      path: '/admin/systemMonitor',
      name: '系统监控',
      component: SystemMonitorPage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '系统监控',
      },
    },
    {
      path: '/add_space',
      name: '创建空间',
      component: AddSpacePage,
    },
    {
      path: '/my_space',
      name: '我的空间',
      component: MySpacePage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/space/:id',
      name: '空间详情',
      component: SpaceDetailPage,
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/space/:id/workflow',
      name: '空间审批中心',
      component: SpaceWorkflowApprovalPage,
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/space_analyze',
      name: '空间分析',
      component: SpaceAnalyzePage,
    },
    {
      path: '/spaceUserManage/:id',
      name: '空间成员管理',
      component: SpaceUserManagePage,
      props: true,
    },
    {
      path: '/admin/spaceUserManage/:id',
      name: '后台空间成员管理',
      component: SpaceUserManagePage,
      props: true,
      meta: {
        access: ACCESS_ENUM.ADMIN,
        title: '空间成员管理',
      },
    },
    {
      path: '/add_picture',
      name: '创建图片',
      component: AddPicturePage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/add_document',
      name: '上传文档',
      component: AddDocumentPage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/document',
      name: '文档广场',
      component: DocumentListPage,
    },
    {
      path: '/document/:id',
      name: '文档详情',
      component: DocumentDetailPage,
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/add_video',
      name: '上传视频',
      component: AddVideoPage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/video',
      name: '视频广场',
      component: VideoListPage,
    },
    {
      path: '/video/:id',
      name: '视频详情',
      component: VideoDetailPage,
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/add_picture/batch',
      name: '批量创建图片',
      component: AddPictureBatchPage,
    },
    {
      path: '/picture/:id',
      name: '图片详情',
      component: PictureDetailPage,
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/my/likes',
      name: '我的点赞',
      component: MyLikesPage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/my/favorites',
      name: '我的收藏',
      component: MyFavoritesPage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/my/comments',
      name: '我的评论',
      component: MyCommentsPage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/my/workflow',
      name: '我的审批申请',
      component: MyWorkflowPage,
      meta: {
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/my/violations',
      name: '我的违规内容',
      component: MyViolationPage,
      meta: {
        access: ACCESS_ENUM.USER,
        title: '我的违规内容',
      },
    },
    {
      path: '/search_picture',
      name: '图片搜索',
      component: SearchPicturePage,
    },
    {
      path: '/noAuth',
      name: '无权限',
      component: NoAuth,
    },
    {
      path: '/no404',
      name: '404',
      component: No_404,
    },
  ],
})

export default router
