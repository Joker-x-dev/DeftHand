---
name: skill-creator
display: 创建技能
description: 创建或更新有效的技能。当用户想要为工具工作流或可复用领域知识添加新技能或改进现有技能时使用。
examples: ["帮我创建一个技能", "写一个技能来...", "改进这个技能", "这个技能怎么改更好"]
---

# 技能创建器

当任务是创建、完善或维护技能时使用此工作流。

技能存放在工作区的 `skills/<skill-id>/` 目录下，通过 SKILL.md 的 frontmatter 以及 bundled scripts/、references/ 或 assets/ 被发现。

## 核心规则

1. frontmatter 要精确。
2. 正文要简短且流程化。
3. 将详细参考资料放入 `references/`，而不是让 SKILL.md 臃肿。
4. 当相同步骤会重复时，优先使用可复用的脚本或模板。
5. 为真实运行时设计：root shell、工作区文件、内置工具和 Android 自动化。

## 技能结构

每个技能需要一个 `SKILL.md` 文件。

推荐布局：

```
skill-id/
├── SKILL.md
├── scripts/
├── references/
└── assets/
```

只使用实际需要的文件夹。

## Frontmatter

使用 YAML frontmatter，只包含这些字段：

```yaml
---
name: my-skill
description: 技能做什么以及在什么情况下 agent 应该使用它。
---
```

将 description 写成触发契约：

- 清楚说明任务类型
- 说明应触发该技能的信号
- 当环境或工具很重要时提及

不好的 description：

```
Helpful utility for many tasks.
```

好的 description：

```
Create or update deployment runbooks for workspaces. Use when the user asks to document setup, workspace paths, scheduled runs, or recovery steps for on-device agents.
```

## 正文指导

将正文写成给另一个 agent 的指令。

优先：

- 祈使步骤
- 简短启发式规则
- 对具体文件或目录的引用
- 显式的失败处理

避免：

- 长篇产品介绍
- 模型已知的重复基础知识
- 面向用户的营销文本
- 属于 `references/` 的重复内容

## 资源选择

当以下情况使用 `scripts/`：

- 流程脆弱
- 否则会被反复重写相同代码
- 需要确定性输出

当以下情况使用 `references/`：

- 技能需要 schemas、API 注释、策略文本或领域文档
- 每次只需部分材料

当以下情况使用 `assets/`：

- 技能需要模板、 starter 项目、图标或示例文件需要复制编辑

## 创建工作流

1. 理解技能应帮助解决的重复任务。
2. 收集几个应触发该技能的真实用户请求。
3. 决定哪些知识属于 `SKILL.md`，哪些属于 bundled resources。
4. 在 `skills/<skill-id>/` 下创建技能目录。
5. 用强 description 和紧凑正文编写 `SKILL.md`。
6. 添加所需 `scripts/`、`references/` 或 `assets/`。
7. 重读结果，删掉任何明显、重复或过于通用的内容。

## 命名规则

- 只使用小写字母、数字和短横线
- ID 简短且描述性强
- 优先动作导向的名称，如 `skill-creator`、`calendar-helper`、`workspace-audit`

## 审核清单

完成前验证：

- 技能 ID 与文件夹名匹配
- `SKILL.md` 存在
- description 说明了何时使用该技能
- 正文告诉 agent 下一步做什么
- bundled resources 仅在需要时引用
- 没有无正当理由添加的额外文档文件

## 编辑现有技能

更新技能时：

1. 除非用户明确要求更改，否则保留触发意图。
2. 如果技能触发过宽或过窄，收紧 description。
3. 当 SKILL.md 开始难以扫描时，将冗长细节移到外部。
4. 保持示例真实并与运行时对齐。

## 输出期望

当被要求创建或修订技能时，在工作区中生成实际技能文件，而不仅仅是描述它们。
