-- 在 init_workflow_definition.sql 中执行（首次部署时运行一次）
-- `config` 格式约定：直接存储 JSON 数组字符串，不加外层 `{"steps":[...]}` 包装。
-- `parseSteps` 使用 `JsonUtils.parseArray(config, WorkflowStep.class)` 直接反序列化。
INSERT INTO workflow_definition (name, type, description, config)
VALUES ('系统管理员直审', 'direct_admin_review',
        '公共库或私有空间资源共享，由系统管理员直接审批',
        '[
          {
            "step": 1,
            "name": "系统管理员审核",
            "approverType": "system_admin",
            "required": true
          }
        ]'),

       ('团队资源共享审核', 'team_shared_review',
        '团队空间资源共享，先由团队管理员审批，再由系统管理员终审',
        '[
          {
            "step": 1,
            "name": "团队管理员审核",
            "approverType": "space_admin",
            "required": true
          },
          {
            "step": 2,
            "name": "系统管理员终审",
            "approverType": "system_admin",
            "required": true
          }
        ]');
INSERT INTO workflow_definition (type, name, description, config)
VALUES ('cross_space_share_review',
        '跨空间共享审批',
        '私人空间或团队空间资源共享到另一个指定空间，由目标空间管理员审批',
        '[
          {
            "step": 1,
            "name": "目标空间管理员审批",
            "approverType": "space_admin"
          }
        ]');