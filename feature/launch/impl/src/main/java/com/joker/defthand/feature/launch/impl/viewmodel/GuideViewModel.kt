package com.joker.defthand.feature.launch.impl.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.launch.api.repository.LaunchStoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * 管理首次启动引导的展示状态。
 * @param launchStoreRepository 引导标记存储仓库
 */
@HiltViewModel
class GuideViewModel @Inject constructor(
    private val launchStoreRepository: LaunchStoreRepository,
) : BaseViewModel() {
    /** 展示时异步保存标记，退出页面无需等待存储操作。 */
    fun markGuideShown() {
        viewModelScope.launch {
            try {
                launchStoreRepository.markGuideShown()
            } catch (error: IOException) {
                // 写入失败时允许下次启动再次展示引导。
                Log.w("GuideViewModel", "无法保存引导展示标记", error)
            }
        }
    }
}
