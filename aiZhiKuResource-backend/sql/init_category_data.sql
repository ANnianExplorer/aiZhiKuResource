-- ==================== 分类测试数据 ====================
-- 假设管理员 id = 1，如不同请修改 creatorId

-- 一级分类（parentId = 0）
INSERT INTO category (name, parentId, level, path, icon, description, sortOrder, resourceCount, status, creatorId) VALUES
('设计素材', 0, 1, '/1/',    '🎨', '设计相关的素材资源',       100, 0, 1, 1),
('摄影作品', 0, 1, '/2/',    '📷', '高质量摄影作品合集',        90, 0, 1, 1),
('AI 资源',  0, 1, '/3/',    '🤖', 'AI 生成与提示词资源',       80, 0, 1, 1),
('办公模板', 0, 1, '/4/',    '📄', 'PPT、文档等办公模板',       70, 0, 1, 1),
('视频素材', 0, 1, '/5/',    '🎬', '短视频与视频素材',          60, 0, 0, 1);

-- 二级分类 —— 设计素材（parentId = 1）
INSERT INTO category (name, parentId, level, path, icon, description, sortOrder, resourceCount, status, creatorId) VALUES
('UI 设计',  1, 2, '/1/6/',  '🖥️', '界面设计素材与组件',        50, 0, 1, 1),
('插画',     1, 2, '/1/7/',  '✏️', '手绘与矢量插画',            40, 0, 1, 1),
('图标',     1, 2, '/1/8/',  '⭐', '图标库与图标素材',          30, 0, 1, 1);

-- 二级分类 —— 摄影作品（parentId = 2）
INSERT INTO category (name, parentId, level, path, icon, description, sortOrder, resourceCount, status, creatorId) VALUES
('风景',     2, 2, '/2/9/',  '🏔️', '自然风光摄影作品',          50, 0, 1, 1),
('人像',     2, 2, '/2/10/', '👤', '人像摄影作品',              40, 0, 1, 1),
('建筑',     2, 2, '/2/11/', '🏛️', '建筑与城市摄影作品',        30, 0, 1, 1);

-- 二级分类 —— AI 资源（parentId = 3）
INSERT INTO category (name, parentId, level, path, icon, description, sortOrder, resourceCount, status, creatorId) VALUES
('AI 绘画',   3, 2, '/3/12/', '🖼️', 'AI 生成的绘画作品',        50, 0, 1, 1),
('AI 提示词', 3, 2, '/3/13/', '💬', '高质量 Prompt 分享',       40, 0, 1, 1);

-- 二级分类 —— 办公模板（parentId = 4）
INSERT INTO category (name, parentId, level, path, icon, description, sortOrder, resourceCount, status, creatorId) VALUES
('PPT 模板',  4, 2, '/4/14/', '📊', '演示文稿模板',              50, 0, 1, 1),
('文档模板',  4, 2, '/4/15/', '📝', 'Word 等文档模板',           40, 0, 1, 1);
