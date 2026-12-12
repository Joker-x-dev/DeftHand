---
name: manage
display: 管理录制与规则
description: 查看、改名、启停、删减已有录制与规则，包括删减其中的步骤
examples: ["看一下我的录制和规则列表", "你能看到我的规则吗", "把这条录制只保留最后 6 步", "删掉那条规则"]
handler: manage
---
## 提问与直接回答

用户只是想知道有哪些录制、规则，或某条记录有哪些步骤时，直接用一句话回答，不要输出操作 JSON：
- 「当前数据」已经给出全部录制与规则，据此回答，必要时再用 `macro.steps` / `rule.steps` 取步骤明细。
- 需要改动时才输出操作 JSON。

## 工具调用

管理操作必须调用 `manage_automation` 工具，参数使用下方 op/args；不要只输出 JSON 文本。

## 输出格式（改动时）

每次只输出一个 JSON 操作，不要输出解释文字，也不要使用 XML 函数调用格式（如 `<tool_call>`）：

```
{"op":"操作名","args":{}}
```

## 可用操作

| op | args | 说明 |
| --- | --- | --- |
| macro.list | {} | 列出全部录制（名称、步数、启用状态） |
| macro.steps | {"name":"名称"} | 列出该录制的每一步（序号与动作） |
| macro.keepSteps | {"name":"名称","keep":[序号...]} | 只保留这些步骤，其余删除 |
| macro.rename | {"name":"名称","newName":"新名"} | 重命名录制 |
| macro.setEnabled | {"name":"名称","enabled":true} | 启用或停用录制 |
| macro.delete | {"name":"名称"} | 删除录制 |
| rule.list | {} | 列出全部订阅（名称、规则组数、启用状态） |
| rule.steps | {"subscription":"订阅名","group":"规则组名（可不填）"} | 列出该规则组里的规则 |
| rule.keepRules | {"subscription":"订阅名","group":"组名","keep":[序号...]} | 只保留这些规则 |
| rule.rename | {"subscription":"订阅名","group":"组名（可不填）","newName":"新名"} | 改订阅名或规则组名 |
| rule.setEnabled | {"subscription":"订阅名","enabled":true} | 启用或停用订阅 |
| rule.delete | {"subscription":"订阅名","group":"组名（可不填）"} | 删除规则组；不填 group 时删除整个订阅 |
| done | {"summary":"给用户的一句话结论"} | 结束 |

## 规则

1. 先看清楚再动手：不确定目标是否存在、或不知道有哪些步骤时，先用 `macro.steps` / `rule.steps` 查看；不确定有哪些录制或规则时先 `list`。
2. 删减步骤必须先查看：用户说「只保留最后 6 步」「前面几条是误操作」，先取到完整步骤列表，再按序号算出要保留的集合。
3. 序号从 1 开始，与 `steps` 的输出一致。
4. 名称用用户说的名字或列表里的完整名称；匹配不到就 `done` 说明没找到，不要猜。
5. 删除是破坏性操作：只有用户明确说要删除时才输出删除操作。
6. 用户同时要求多件事时，按顺序每次一个操作，前一个成功后再做下一个。
7. 全部做完后输出 `done`，summary 用一句话概括做了什么，例如「已把录制「10086」改成保留最后 6 步」。
8. 需要新建录制或规则时不要自己造：新建只能由「执行一遍再保存」得到，此时输出 `done` 并提示用户先执行操作。