package com.joker.defthand.feature.auth.api.datastore

/**
 * 登录凭证本地数据源。
 *
 * 「记住的账号密码」与认证 token 分开存储：token 属于会话，会随登录态变化与退出登录被清除；
 * 记住的凭证属于用户偏好，只在用户主动清除时失效。两者混在同一份存储里会让后续按敏感度
 * 区分加密策略变得困难，因此独立成一个存储契约。
 *
 * 账号与密码提供**分别写入**的方法：短信登录只记住账号，若走「同时写入」会在保存账号时
 * 用空值覆盖账号密码登录已记住的密码。
 *
 * 当前实现与改造前安全级别一致（MMKV 明文），按需加密属后续项，不在本契约承诺范围内。
 *
 * @author Joker.X
 */
interface CredentialStoreDataSource {

    /**
     * 读取记住的账号。
     *
     * @return 记住的账号，未保存时为空字符串
     * @author Joker.X
     */
    suspend fun readRememberedAccount(): String

    /**
     * 读取记住的密码。
     *
     * @return 记住的密码，未保存时为空字符串
     * @author Joker.X
     */
    suspend fun readRememberedPassword(): String

    /**
     * 只写入账号，保留已记住的密码。
     *
     * @param account 账号
     * @author Joker.X
     */
    suspend fun saveRememberedAccount(account: String)

    /**
     * 只写入密码，保留已记住的账号。
     *
     * @param password 密码
     * @author Joker.X
     */
    suspend fun saveRememberedPassword(password: String)
}
