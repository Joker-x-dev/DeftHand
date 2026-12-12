package com.joker.defthand.core.sdk.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.joker.defthand.core.sdk.SdkConfig
import com.tencent.connect.common.Constants
import com.tencent.tauth.IUiListener
import com.tencent.tauth.Tencent
import com.tencent.tauth.UiError
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * QQ 授权客户端。
 *
 * 收敛 QQ SDK 的初始化、授权发起与系统回调转发。业务侧只依赖本客户端，
 * 不直接引用 `com.tencent.` 类型。
 *
 * @author Joker.X
 */
@Singleton
class QqAuthClient @Inject constructor() {

    /** QQ SDK 实例，初始化完成前为 null。 */
    private var tencent: Tencent? = null

    private val _authResult = MutableStateFlow<QqAuthResult?>(null)

    /** 最近一次授权结果，消费后需调用 [clearResult]。 */
    val authResult: StateFlow<QqAuthResult?> = _authResult.asStateFlow()

    /**
     * 初始化 QQ SDK。
     *
     * @param context 应用上下文
     * @author Joker.X
     */
    fun init(context: Context) {
        // 授权页按需申请权限，避免 QQ 客户端内二次弹窗
        Tencent.setIsPermissionGranted(true)
        tencent = Tencent.createInstance(SdkConfig.QQ_APP_ID, context.applicationContext)
    }

    /**
     * 发起 QQ 授权登录。
     *
     * @param activity 当前 Activity
     * @author Joker.X
     */
    fun startAuth(activity: Activity) {
        val client = tencent
        if (client == null) {
            _authResult.value = QqAuthResult.Error("QQ SDK 未初始化")
            return
        }
        client.login(activity, "all", listener)
    }

    /**
     * 转发系统回调给 QQ SDK。
     *
     * @param requestCode 请求码
     * @param resultCode 结果码
     * @param data 回调数据
     * @return 是否属于 QQ SDK 的回调
     * @author Joker.X
     */
    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != Constants.REQUEST_LOGIN && requestCode != Constants.REQUEST_APPBAR) {
            return false
        }
        Tencent.onActivityResultData(requestCode, resultCode, data, listener)
        return true
    }

    /** 清除已消费的授权结果。 */
    fun clearResult() {
        _authResult.value = null
    }

    /** QQ SDK 授权回调。 */
    private val listener = object : IUiListener {

        /**
         * 授权成功，解析令牌与用户标识。
         *
         * @param response QQ 返回的授权数据
         * @author Joker.X
         */
        override fun onComplete(response: Any?) {
            val json = response as? JSONObject
                ?: run {
                    _authResult.value = QqAuthResult.Error("授权结果格式异常")
                    return
                }
            runCatching {
                QqAuthResult.Success(
                    accessToken = json.getString(Constants.PARAM_ACCESS_TOKEN),
                    openId = json.getString(Constants.PARAM_OPEN_ID),
                )
            }.onSuccess { _authResult.value = it }
                .onFailure { _authResult.value = QqAuthResult.Error("解析授权结果失败: ${it.message}") }
        }

        /**
         * 授权失败。
         *
         * @param error QQ 错误信息
         * @author Joker.X
         */
        override fun onError(error: UiError?) {
            _authResult.value = QqAuthResult.Error("授权失败: ${error?.errorMessage}")
        }

        /** 用户取消授权。 */
        override fun onCancel() {
            _authResult.value = QqAuthResult.Cancel
        }

        /**
         * 授权警告，不影响登录流程。
         *
         * @param code 警告码
         * @author Joker.X
         */
        override fun onWarning(code: Int) {
            // 警告不代表失败，登录流程继续等待 onComplete 或 onCancel
        }
    }
}
