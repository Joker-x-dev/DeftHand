任务：{{task}}
{{#plan}}执行计划（当前第 {{planIndex}} 步）：
{{plan}}
{{/plan}}当前前台应用：{{packageName}}
{{#lastResult}}上一步结果：{{lastResult}}
{{/lastResult}}{{#ineffective}}已确认无效的操作（不要重复，请改用其他元素或动作）：
{{ineffective}}
{{/ineffective}}当前界面元素：
{{elementTable}}
请输出下一步动作 JSON。
