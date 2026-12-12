@file:Suppress("CAST_NEVER_SUCCEEDS")

package com.joker.defthand.core.automation.privilege

import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityServiceInfoHidden
import android.app.ActivityManager
import android.app.TaskInfoHidden
import android.app.UiAutomation
import android.app.UiAutomationHidden
import android.content.pm.PackageInfo
import android.content.pm.PackageInfoHidden
import android.view.KeyEvent
import android.view.KeyEventHidden
import android.view.MotionEvent
import android.view.MotionEventHidden
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfoHidden

/**
 * 隐藏 API 类型转换。
 *
 * hidden-api 模块里的 `*Hidden` 类由 remap 插件在编译期重映射为真实隐藏类，
 * 因此运行时可以与本模块中的公开类型直接互转，无需反射。
 *
 * @author Joker.X
 */

/** 转换为公开的 UiAutomation 类型。 */
val UiAutomationHidden.toPublic get() = this as UiAutomation

/** 转换为隐藏 API 的 UiAutomation 类型。 */
val UiAutomation.toHidden get() = this as UiAutomationHidden

/** 转换为隐藏 API 的节点类型，用于读取公开接口未暴露的字段。 */
val AccessibilityNodeInfo.toHidden get() = this as AccessibilityNodeInfoHidden

/** 转换为公开的无障碍服务信息类型。 */
val AccessibilityServiceInfoHidden.toPublic get() = this as AccessibilityServiceInfo

/** 转换为隐藏 API 的无障碍服务信息类型。 */
val AccessibilityServiceInfo.toHidden get() = this as AccessibilityServiceInfoHidden

/** 转换为隐藏 API 的按键事件类型。 */
val KeyEvent.toHidden get() = this as KeyEventHidden

/** 转换为隐藏 API 的触摸事件类型。 */
val MotionEvent.toHidden get() = this as MotionEventHidden

/** 转换为隐藏 API 的包信息类型。 */
val PackageInfo.toHidden get() = this as PackageInfoHidden

/** 转换为隐藏 API 的任务信息类型。 */
val ActivityManager.RunningTaskInfo.toHidden get() = this as TaskInfoHidden
