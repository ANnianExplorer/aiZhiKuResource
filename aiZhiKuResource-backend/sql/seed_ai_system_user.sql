-- V1_XXX__seed_ai_system_user.sql
-- AI 审核机器人系统账号（本项目审核体系必需的固定账号）
-- 该账号 user_role='admin'，走 workflowService.approve/reject 时通过 SYSTEM_ADMIN 校验
-- BCrypt 哈希不可能通过正常密码登录（专用系统账号）
INSERT INTO user (id, userAccount, userPassword, userName, userAvatar, userProfile, userRole, createTime, updateTime,
                  isDelete)
VALUES (1,
        'ai_system',
        '$2a$10$__unable_to_login_placeholder_hash__system_ai_only__',
        'AI 审核机器人',
        '/static/avatar/ai_system.png', -- 或指向 COS 上传的机器人头像
        '系统内置账号，用于 AI 自动审核工作流。不可登录。',
        'admin',
        NOW(), NOW(), 0)
ON DUPLICATE KEY UPDATE userRole   = 'admin',
                        userName   = 'AI 审核机器人',
                        updateTime = NOW();