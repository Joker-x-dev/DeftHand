// 虚拟屏承载服务。
//
// 运行在 shell 身份进程内，为应用侧提供建屏、启动应用与定向输入注入三项能力：
// 这三件事都需要普通应用无法获得的系统权限，因此统一放到特权进程执行。
package com.joker.defthand.core.automation.display;

import android.view.Surface;

interface IDisplayHost {
    // 建一块对外可见的虚拟屏，画面输出到给定 Surface；返回屏号，失败返回 -1
    // packageName 用于系统侧归属与审计，由调用方传入自己的包名
    int createDisplay(in Surface surface, int width, int height, int dpi, String packageName) = 1;

    // 释放指定虚拟屏
    void releaseDisplay(int displayId) = 2;

    // 把目标应用启动到指定虚拟屏；0=已启动 1=已释放的屏 2=没有可启动入口 3=失败
    int startApp(int displayId, String packageName) = 3;

    // 向指定虚拟屏注入一根手指的一笔触摸；times 为相对按下的毫秒偏移
    boolean injectStroke(int displayId, in int[] xs, in int[] ys, in long[] times) = 4;

    // 向指定虚拟屏注入一次按键；metaState 用于组合键（如 Ctrl+V 粘贴）
    boolean injectKey(int displayId, int keyCode, int metaState) = 5;

    // 释放本服务建过的全部虚拟屏
    void releaseAll() = 6;
}
