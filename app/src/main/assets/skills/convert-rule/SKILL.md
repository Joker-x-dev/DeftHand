---
name: convert-rule
display: 保存为规则
description: 把刚做过的一遍操作保存成自动执行的规则
examples: ["转换为规则", "把刚才的操作保存成规则", "转成规则模式", "帮我把刚才的操作转存为规则"]
handler: convert_rule
---
## 转存

请用户点击完成操作的那条回复下方的「转为规则」，只选需要的点击和长按，再点确认。不同轮次的按钮对应各自的记录。若用户要舍弃错误步骤，说明应取消哪些序号。未经保存结果确认，不得声称已保存。

规则绑定一个应用。仅当快照能唯一定位目标时才可保存。坐标点击需要同屏快照支持，输入、返回或滑动可选择转存录制。规则默认关闭，提醒核对后启用。

已有界面快照可以用 manage_automation 的 rule.create 新建单个点击规则。更新失效规则用 rule.retarget，先核对订阅、组、包名、步骤和快照。

仅在需要时用 skills_read_resource 读取一章，skillId 为 convert-rule，relativePath 为 references/章节名.md。节点定位选 nodes，重名选 repeated，倒计时选 dynamic，旧规则修复选 repair，结果核对选 verify。
