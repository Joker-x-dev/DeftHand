# 列表项与表单组件库

从 **设置 → 调试** 打开「列表项规范」或「表单规范」。按操作目的选择示例。业务模块依赖公共组件，示例中的选项和内存保存逻辑仅供演示。

## 列表项

[ListGuideScreen](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/ListGuideScreen.kt) 在同一滚动页中连续展示四类示例，分别对照 [BasicRows](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/BasicRows.kt)、[InteractiveRows](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/InteractiveRows.kt)、[CombinedRows](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/CombinedRows.kt) 和 [ListGuideViewModel](impl/src/main/java/com/joker/defthand/feature/demo/impl/viewmodel/ListGuideViewModel.kt)。

### 列表项和表单的边界

按操作的结果归类。同一种控件在不同场景中可以承担不同职责。

| 判断依据 | 归属 | 示例 |
| --- | --- | --- |
| 查看、展开、进入或处理已有条目 | 列表项 | 左侧打开详情，右侧独立标记、收藏或启用 |
| 输入或选择字段值，包括即时生效的设置 | 表单 | 普通开关、联动字段、单选、多选、下拉、步进和滑块 |
| 选中已有条目后执行一次批量操作 | 列表项 | 长按进入多选，移除所选条目，退出后清空选择 |
| 勾选结果本身作为字段值保留 | 表单 | 多选列表、全选与部分选中，随表单保存 |
| 只影响示例行外观 | 列表项预览参数 | 显示摘要、切换图标、修改徽标，不参与业务保存 |

### 列表项示例

| 类型 | 能直接对照的列表项 |
| --- | --- |
| 基础项 | 仅标题、标题与摘要、长文本、行尾值、图标与时间、图标与数值、状态标签、头尾红点、数字徽标、禁用态 |
| 交互项 | 整行跳转、行尾独立开关、按钮操作、异步状态切换、独立图标按钮 |
| 组合项 | 带图标的双操作、标题展开与独立开关、说明与标签、长按多选、全选、批量移除、空态和恢复 |
| 调参 | 调整摘要、长文本、头尾图标、尾部文字、徽标、点击、选中、启用，实时对照默认边距 |

- 页面使用 `AppScaffold` 与 `MiuixPageLazyColumn`。水平边距取 `SpaceHorizontalMedium`，相邻项间距取 `SpaceVerticalMedium`，当前均为 12 dp。首项是分组标题时使用 `topSpacing = 0.dp`。后续标题保留默认间距，卡片到下一标题共 24 dp，标题到卡片 12 dp。
- 同组项使用 `AppCard { AppListGroup { item(key = …) { … } } }`。保持默认 `insideMargin`，组内不加额外行距或分隔线。大集合按稳定标识惰性加载。
- 静态信息用 `AppBasicComponent`，跳转用 `AppArrowPreference`。标题与尾部独立点击时，开关用 `AppSwitchWithDividerPreference`，文字按钮用 `AppButtonPreference`，自定义尾部操作用 `AppActionWithDividerPreference`。标签和计数只表达状态。

带操作的分组标题参照 COUI 的 `PreferenceCategoryDemo`。使用 `AppPreferenceCategory`，在 `endWidget` 放 `AppCategoryTextButton`。标题和卡片在同一列内紧邻排列，沿用组件内边距和按压反馈。标题操作影响整组，如全选、添加或还原。单行异步操作用 `AppStatusSwitchingPreference` 展示处理过程。

## 表单项

基础输入区展示单行、密码和多行输入。双列区间与动态增减输入项见 [GroupedInputs](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/GroupedInputs.kt)。下方展示动态表单、联动开关、横向与列表式选择、弹窗选择、原位切换和数值调节。点「底部弹层」下的「组合表单」直接打开一张包含必填文本、选填手机号、横向单选与多选、高级选项和备注的表单。确认后回填整页草稿，取消保留原值。未打开弹层也可保存整页。

组合弹层参照 COUI 的 `InputPreferenceDemo`。同卡片的 `AppInputPreference` 不自动绘制组内分隔线。下一行使用 `itemAfterInput` 自动添加内缩分隔线，上一项报错时隐藏，末项下方不加线。普通设置行沿用默认分隔线。

| 控件类型 | 参考实现 | 选择规则 |
| --- | --- | --- |
| 卡片内单行输入 | `AppInputPreference` | 放进 `AppFormGroup`，标题、占位、焦点线、错误由组件管理 |
| 独立单行、多行 | `AppInputView` | 不重复包卡片。长文本允许换行，按需启用清除、计数和字数上限 |
| 密码 | `AppInputView` | 默认遮挡，允许切换显隐。示例中选填，填写时至少 8 位 |
| 选填手机号 | `AppInputPreference` 与 `KeyboardOptions` | 使用电话键盘，弹层确认时检查 11 位数字 |
| 动态表单 | `AppDropdownPreference` 与 `AppExpandableGroupContent` | 「自定义」展开必填行，「默认」收起。行声明常驻，分隔线跟随展开状态。隐藏值只在本次编辑中保留，不参与校验和提交 |
| 开关 | `AppSwitchPreference` | 整行执行同一个切换动作，禁用联动项时不丢失原始选择 |
| 单选框、复选框 | `AppRadioButton` / `AppCheckbox` | 整页与组合弹层共用 `InlineChoices`。简短选项横向排列，窄屏自动换行，图形和文字共享点击区域 |
| 单选列表、多选列表 | `AppRadioButtonPreference` / `AppCheckboxPreference` | 整行可选，单选互斥。全选、部分选中和未选由可选项计算，排除禁用项 |
| 弹窗单选与多选 | `AppListPreference` / `AppMultiSelectListPreference` | 单选点选回填，多选确认后回填。取消保留原值 |
| 原位切换 | `AppSlideSelectPreference` | 少量选项可点按循环切换，摘要说明手势，行尾显示当前值 |
| 下拉、分段、标签 | `AppDropdownPreference`、`AppSegmentButton`、`AppChipGroup` | 空间紧凑用下拉，少量互斥项用分段，标签分别演示单选和多选 |
| 步进、连续与分档滑块 | `AppStepperPreference` / `AppSliderPreference` | 精确增减用步进，连续或少量分档用滑块，行尾显示值 |

**从代码复制最小示例**。[FormGuideScreen](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/FormGuideScreen.kt) 提供页面结构，[SampleCatalog](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/SampleCatalog.kt) 展示组合表单与输入框，[SampleControls](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/SampleControls.kt) 展示选择控件。[FieldSamples](impl/src/main/java/com/joker/defthand/feature/demo/impl/model/FieldSamples.kt) 定义类型和校验，[FormGuideViewModel](impl/src/main/java/com/joker/defthand/feature/demo/impl/viewmodel/FormGuideViewModel.kt) 处理草稿、保存和失败重试。

整页与底部弹层模板见 [BaseForm 接入指南](../../docs/android-project-compose/框架核心/base-form.md)。

### 公共表单的接入方式

| 位置 | 实现 | 约定 |
| --- | --- | --- |
| `:core:base` | `FormController<T, K, E>`、`FormValidator`、`FormRules` | T 是不可变草稿，K 是字段或分组标识，E 是错误值。校验器按展示顺序返回错误映射，首键用于定位 |
| `:core:base` | `BaseFormViewModel<T, K, E>` | 通过 `form.update` 编辑，加载初值用 `form.load`。实现 `persist` 返回实际保存值，保存失败抛出异常。通过 `onResult` 处理提示或导航 |
| `:core:base` | `FormConfirmation` | 整页表单界定的重置与放弃确认状态，由 `FormController` 持有并通过 ViewModel 暴露 |
| `:core:ui` | `AppFormScaffold` | 只渲染确认状态与回调，不保存弹窗标记也不判断 `dirty`。`onSave` 返回首错正文条目的零起始下标，成功发起提交返回 null。隐藏重置按钮时省略 `onResetRequest` |
| `:core:ui` | `showAppFormBottomSheet` | 每次打开新建独立会话。传入初值、校验器与同步回填回调。多条目正文通过 `errorIndex` 映射首错位置，正文预览复用 `AppFormBottomSheet` |
| 功能域 impl | 业务草稿、显示条件、校验与保存 | 已有其他基类的页面可直接组合控制器。草稿含集合时也要使用不可变更新，避免子表单原地修改父对象 |

页面的 Route 收集 `draft`、`errors`、`saving`、`isDirty` 与 `confirmation`。Screen 提供容器，Content 用 `LazyListScope` 声明正文。保存时各输入控件绑定 `enabled = !saving`。返回请求、重置请求和确认动作全部经 ViewModel 处理：`BaseFormViewModel` 根据未保存状态决定直接退出或进入放弃确认，重置只恢复最近一次成功保存或加载的数据。初始数据只在进入编辑时加载，避免重组覆盖未保存的输入。

并排字段使用 `AppFormRow`，带操作的分组使用 `AppFormSection`，短动态组可用 `AppFormRepeatGroup`。Demo 采用 `formRepeatItems` 按稳定 ID 逐行渲染，首错可定位到具体行。卡片内设置项使用 `AppFormGroup`，条件行用 `animatedFormItem` 同步控制分隔线和展开动画。

## 弹层与保存

- 即时设置操作后直接生效，无保存按钮。本页左上角返回，右上角依次为重置和 ✓ 保存。返回与重置的确认状态由 ViewModel 持有，Screen 只按 `confirmation` 渲染两个独立弹窗；重置恢复最近一次保存的内容，首次保存前恢复默认值，同时清除校验提示和失败模拟。保存期间两个操作均禁用。
- [GuideSheet](impl/src/main/java/com/joker/defthand/feature/demo/impl/view/GuideSheet.kt) 通过 `showAppFormBottomSheet` 复用 `AppBottomSheetState`，左 × 取消、右 ✓ 确认。每次打开创建子草稿，取消、返回、下滑或点遮罩关闭不回写，确认仅更新父草稿。页面保存后才更新保存副本。
- 页面处理一次 IME，弹层由宿主处理，正文底部使用 `sheetBottomSpace()`。页面和弹层共用 `FormExampleContent` 及校验规则。
- 首次提交前不报错。提交时同时显示错误并定位首错，修改后复验。保存期间禁止编辑和重复提交，失败保留输入。可在提交区模拟一次失败并重试。真实敏感值不得写入摘要、日志或预览。

## 验收

1. 对照浅色、深色、窄屏和大字号。分别点击行标题、尾部按钮，验证状态和动作不会串联。
2. 点「标记」只更新行尾状态，点左侧进入表单。长按列表项进入多选，核对勾选、退出、批量移除和恢复，切换模式时保持原有摘要和行高。上下滚动检查选择与展开状态。
3. 验证必填、密码长度、手机号格式与整页首错定位。区间可同时留空，填写后检查两端是否为非负整数且下限不大于上限。动态组的每一项使用独立的 `AppInputView`，删除按钮放在 `trailingIcon`，仅剩一项时隐藏。增删行时通过稳定标识定位重复值。测试见 [FieldSamplesTest](impl/src/test/java/com/joker/defthand/feature/demo/impl/model/FieldSamplesTest.kt) 和 [FormGuideViewModelTest](impl/src/test/java/com/joker/defthand/feature/demo/impl/model/FormGuideViewModelTest.kt)。
4. 在「动态表单」切换默认与自定义，检查展开、收起和分隔线。收起再展开保留输入，收起并保存后再展开应为空。横向单选、多选与列表选择互不影响。
5. 在弹层里分别取消、确认和重新打开。检查键盘展开时末项可达、没有额外留白。
6. 在组合弹层展开高级选项，分别轻点加号和减号，每次只变化一步。长按连续变化，松手后立即停止。从步进器区域上下滑动，确认弹层可滚动且数量不误变。
