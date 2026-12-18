package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.repository.AiSpeechCredentialsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 语音凭据状态持有者。
 *
 * 进程级单例，供语音设置页与播报、识别运行时共享。水合在首次注入时异步完成，写入先更新内存再持久化，
 * 读取失败时保留空凭据并等待用户重新填写。
 *
 * @param credentialsRepository 语音凭据仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiSpeechCredentialsState @Inject constructor(
    private val credentialsRepository: AiSpeechCredentialsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 语音凭据可变状态源。 */
    private val _credentials = MutableStateFlow(AiSpeechCredentials())

    /** 对外暴露的语音凭据。 */
    val credentials: StateFlow<AiSpeechCredentials> = _credentials.asStateFlow()

    /** 首次水合完成信号。 */
    private val loadedSignal = CompletableDeferred<Unit>()

    init {
        applicationScope.launch {
            runCatching { credentialsRepository.getCredentials() }
                .onSuccess { credentials -> _credentials.value = credentials }
            loadedSignal.complete(Unit)
        }
    }

    /**
     * 等待首次水合完成。
     *
     * @author Joker.X
     */
    suspend fun awaitLoaded() {
        loadedSignal.await()
    }

    /**
     * 写入单个凭据字段。
     *
     * @param field 凭据字段
     * @param value 新凭据
     * @author Joker.X
     */
    fun update(field: AiSpeechCredentialField, value: String) {
        _credentials.update { credentials -> credentials.withValue(field, value) }
        persist()
    }

    /**
     * 清空指定凭据字段。
     *
     * @param field 凭据字段
     * @author Joker.X
     */
    fun clear(field: AiSpeechCredentialField) {
        _credentials.update { credentials -> credentials.withValue(field, "") }
        persist()
    }

    /**
     * 显式保存已校验的语音凭据。
     *
     * 先持久化，写入成功后再替换运行时内存状态，写入失败时保留已保存的旧值。
     *
     * @param credentials 已通过保存校验的语音凭据
     * @return 持久化结果
     * @author Joker.X
     */
    suspend fun save(credentials: AiSpeechCredentials): Result<Unit> =
        credentialsRepository.saveCredentials(credentials).onSuccess {
            _credentials.value = credentials
        }

    /**
     * 在当前已保存凭据上原子应用变换并持久化。
     *
     * 变换与写入由同一互斥锁保护，并基于锁内读取的最新已保存值计算，
     * 使并发保存只覆盖各自负责的字段。
     *
     * @param transform 基于最新已保存凭据生成完整凭据的变换
     * @return 持久化结果
     * @author Joker.X
     */
    suspend fun updateAndSave(transform: (AiSpeechCredentials) -> AiSpeechCredentials): Result<Unit> =
        saveMutex.withLock {
            val merged = transform(_credentials.value)
            credentialsRepository.saveCredentials(merged).onSuccess {
                _credentials.value = merged
            }
        }

    /** 持久化当前凭据。 */
    private fun persist() {
        val latest = _credentials.value
        applicationScope.launch { credentialsRepository.saveCredentials(latest) }
    }

    /** 合并与写入互斥锁，保证变换读取到最新已保存凭据。 */
    private val saveMutex = Mutex()
}
