package io.github.pezmax.one

import android.content.Context
import io.github.pezmax.one.core.net.PezMaxClient
import io.github.pezmax.one.data.AppSettings
import io.github.pezmax.one.data.CredentialStore
import io.github.pezmax.one.data.DownloadManager
import io.github.pezmax.one.data.LibraryRepository
import io.github.pezmax.one.data.LocalStore
import io.github.pezmax.one.data.NoticeRepository
import io.github.pezmax.one.data.SessionEvents
import io.github.pezmax.one.data.SessionRepository
import io.github.pezmax.one.data.UpdateRepository

/**
 * 单例服务定位器：与 Ncrust 一致，不引 DI 框架。
 * 只装生命周期等于进程的东西；按账号 / 按请求的状态不放这里。
 */
object ServiceLocator {
    lateinit var appContext: Context
        private set

    lateinit var settings: AppSettings
        private set

    lateinit var credentials: CredentialStore
        private set

    lateinit var localStore: LocalStore
        private set

    lateinit var client: PezMaxClient
        private set

    lateinit var session: SessionRepository
        private set

    lateinit var library: LibraryRepository
        private set

    lateinit var notices: NoticeRepository
        private set

    lateinit var downloads: DownloadManager
        private set

    lateinit var updates: UpdateRepository
        private set

    fun install(context: Context) {
        if (::client.isInitialized) return
        appContext = context.applicationContext
        localStore = LocalStore(appContext)
        settings = AppSettings(appContext)
        credentials = CredentialStore(appContext)
        client = PezMaxClient(
            baseUrlProvider = { settings.baseUrl },
            tokenProvider = { credentials.token },
            onSessionExpired = {
                // 并发 401 只清一次凭据；界面由 SessionEvents 收口。
                credentials.clear()
                settings.clearSession()
                SessionEvents.notifyExpired()
            },
        )
        session = SessionRepository(client, settings, credentials)
        library = LibraryRepository(client, localStore)
        notices = NoticeRepository(client, settings, localStore)
        downloads = DownloadManager(appContext, client, localStore)
        updates = UpdateRepository(client, settings, localStore, BuildConfig.VERSION_NAME)
    }
}
