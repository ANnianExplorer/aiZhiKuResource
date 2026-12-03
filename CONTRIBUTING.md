# 贡献指南（Contributing to aiZhiKuResource）

感谢你对 **aiZhiKuResource** 的关注！为保证主仓库代码质量与架构一致性，所有变更均由项目维护者（`@ANnianExplorer`）审核把关。

## 如何参与

1. **反馈问题与建议**：请先在 [Issues](https://github.com/ANnianExplorer/aiZhiKuResource/issues) 提交清晰的复现步骤、环境信息或需求背景。
2. **提交代码（Pull Request）**：
   - 先 Fork 本仓库，并从 `main` 切出独立功能/修复分支（如 `feat/xxx`、`fix/xxx`）；
   - `main` 分支已启用保护规则（禁止强制推送，所有合入必须通过 Pull Request 并经维护者审核批准）。

## 开发与提交规范

- **遵循既有约定**：修改前请先阅读 [AGENTS.md](./AGENTS.md) 及目标模块同类代码，沿用项目既有的目录分层、命名风格、响应封装（`BaseResponse` / `ResultUtils`）与测试写法。
- **最小改动原则**：单次 PR 聚焦一个明确目标，避免夹带无关格式化或大范围重构；非必要不引入新依赖。
- **验证要求**：提交前请在本地完成后端定向单测 / 编译验证或前端构建检查，并在 PR 描述中如实列出改动范围与验证结果。
- **安全红线**：严禁在代码、配置文件、日志或截图中包含任何 API Key、云存储 AK/SK、密码或个人隐私信息（本地密钥仅放于被 `.gitignore` 忽略的 `application-local.yml`）。

## 许可协议

向本仓库提交 Pull Request 即表示你同意自己的贡献以本项目的 [Apache License 2.0](./LICENSE) 协议授权并合入。
