# Nex RPGLE-MA 管理后台

该前端由 Nex Application Template 生成，生成后归应用仓库所有。

模板保留共享前端核心，以及 `system`、`infra`、`bpm` 三个平台模块。

## 本地开发

```bash
pnpm install
pnpm dev
```

默认连接 `http://localhost:48080/admin-api`。

## 质量检查

```bash
pnpm lint
pnpm ts:check
pnpm build:prod
```

## 上游来源

本项目基于 `yudao-ui-admin-vue3` 锁定基线改造，保留原项目 MIT LICENSE、作者归属和必要的问题链接：

- 仓库：https://gitee.com/yudaocode/yudao-ui-admin-vue3
- 许可证：见 [LICENSE](./LICENSE)
