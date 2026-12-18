package com.joker.defthand.feature.ai.impl.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRepository
import com.joker.defthand.feature.ai.impl.state.ImageGenGalleryUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI 生图图库页 ViewModel。
 *
 * 读取受管生成图片索引与占用容量，提供删除、清空、保存到系统相册与分享动作。
 *
 * @param generatedImageRepository 受管生成图片仓库
 * @param context 应用上下文，用于获取操作提示文案
 * @author Joker.X
 */
@HiltViewModel
internal class ImageGenGalleryViewModel @Inject constructor(
    private val generatedImageRepository: GeneratedImageRepository,
    @param:ApplicationContext private val context: Context,
) : BaseViewModel() {

    /** 图库页阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ImageGenGalleryUiState>(ImageGenGalleryUiState.Loading)

    /** 页面阶段。 */
    val uiState: StateFlow<ImageGenGalleryUiState> = _uiState.asStateFlow()

    /** 生成图片记录可变状态源。 */
    private val _records = MutableStateFlow<List<GeneratedImageRecord>>(emptyList())

    /** 已生成图片记录，按创建时间倒序。 */
    val records: StateFlow<List<GeneratedImageRecord>> = _records.asStateFlow()

    /** 本地图片占用字节数可变状态源。 */
    private val _totalBytes = MutableStateFlow(0L)

    /** 本地图片占用字节数。 */
    val totalBytes: StateFlow<Long> = _totalBytes.asStateFlow()

    /** 一次性提示可变状态源。 */
    private val _message = MutableStateFlow<String?>(null)

    /** 一次性操作提示。 */
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refresh()
    }

    /**
     * 重新读取图库记录与容量。
     *
     * @author Joker.X
     */
    fun refresh() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    generatedImageRepository.listRecords() to generatedImageRepository.totalStorageBytes()
                }
            }.onSuccess { (list, bytes) ->
                _records.value = list
                _totalBytes.value = bytes
                _uiState.value = if (list.isEmpty()) ImageGenGalleryUiState.Empty else ImageGenGalleryUiState.Success
            }.onFailure {
                _uiState.value = ImageGenGalleryUiState.Error
            }
        }
    }

    /**
     * 删除单张生成图片。
     *
     * @param record 待删除记录
     * @author Joker.X
     */
    fun delete(record: GeneratedImageRecord) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { generatedImageRepository.deleteRecord(record.filePath) }
            _message.value = context.getString(
                if (ok) ImplRes.string.imagegen_gallery_deleted else ImplRes.string.imagegen_gallery_delete_failed,
            )
            refresh()
        }
    }

    /**
     * 清空全部本地生成图片。
     *
     * @author Joker.X
     */
    fun clearAll() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { generatedImageRepository.clearAll() }
            _message.value = if (count > 0) {
                context.getString(ImplRes.string.imagegen_gallery_cleared, count)
            } else {
                context.getString(ImplRes.string.imagegen_gallery_nothing_to_clear)
            }
            refresh()
        }
    }

    /**
     * 保存生成图片到系统相册。
     *
     * @param record 目标记录
     * @author Joker.X
     */
    fun saveToGallery(record: GeneratedImageRecord) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { generatedImageRepository.saveToSystemGallery(record.filePath) }
            _message.value = if (result.isSuccess) {
                context.getString(ImplRes.string.imagegen_card_saved_single)
            } else {
                context.getString(ImplRes.string.imagegen_card_save_failed)
            }
        }
    }

    /**
     * 分享生成图片。
     *
     * @param record 目标记录
     * @author Joker.X
     */
    fun share(record: GeneratedImageRecord) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { generatedImageRepository.shareImage(record.filePath) }
            if (result.isFailure) _message.value = context.getString(ImplRes.string.imagegen_card_share_failed)
        }
    }

    /**
     * 消费一次性提示。
     *
     * @author Joker.X
     */
    fun consumeMessage() {
        _message.value = null
    }
}