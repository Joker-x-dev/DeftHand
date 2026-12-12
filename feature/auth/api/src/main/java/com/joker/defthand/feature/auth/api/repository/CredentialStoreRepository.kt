package com.joker.defthand.feature.auth.api.repository

import com.joker.defthand.feature.auth.api.datastore.CredentialStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 登录凭证仓库。
 *
 * 收敛「记住账号密码」的读写，与认证 token 仓库（`AuthStoreRepository`）分开：
 * token 随登录态失效被清除，记住的凭证只由用户主动清除。
 *
 * @param credentialStoreDataSource 登录凭证本地数据源
 * @author Joker.X
 */
@Singleton
class CredentialStoreRepository @Inject internal constructor(
    private val credentialStoreDataSource: CredentialStoreDataSource,
) {

    /**
     * 读取记住的登录凭证。
     *
     * @return 账号与密码，未保存时两者均为空字符串
     * @author Joker.X
     */
    suspend fun readRemembered(): RememberedCredential = RememberedCredential(
        account = credentialStoreDataSource.readRememberedAccount(),
        password = credentialStoreDataSource.readRememberedPassword(),
    )

    /**
     * 只保存账号，保留已记住的密码。
     *
     * 短信登录只记住账号，因此需要与密码分开写入。
     *
     * @param account 账号
     * @author Joker.X
     */
    suspend fun saveRememberedAccount(account: String) {
        credentialStoreDataSource.saveRememberedAccount(account)
    }

    /**
     * 只保存密码，保留已记住的账号。
     *
     * @param password 密码
     * @author Joker.X
     */
    suspend fun saveRememberedPassword(password: String) {
        credentialStoreDataSource.saveRememberedPassword(password)
    }
}

/**
 * 记住的登录凭证。
 *
 * @param account 账号，未保存时为空字符串
 * @param password 密码，未保存时为空字符串
 * @author Joker.X
 */
data class RememberedCredential(
    val account: String,
    val password: String,
)
