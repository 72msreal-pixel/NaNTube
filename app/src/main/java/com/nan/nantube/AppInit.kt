package com.nan.nantube

import android.content.Context
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.general.GeneralPrefs
import com.nan.nantube.data.HomeCache
import com.nan.nantube.data.NanStorage
import com.nan.nantube.data.PipPrefs
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.data.SavedComments
import com.nan.nantube.data.ShortDetector
import com.nan.nantube.data.ShortsSeen
import com.nan.nantube.data.TvStore
import com.nan.nantube.data.MusicDetector
import com.nan.nantube.data.ChannelAvatars
import com.nan.nantube.data.LanguagePrefs

/**
 * Khởi tạo dữ liệu dùng chung. Gọi từ MainActivity và cả từ MusicPlaybackService khi hệ thống khởi động lại
 * service sau khi app bị kill (lúc đó chưa có Activity nào chạy).
 */
object AppInit {
    @Volatile
    private var done = false

    @Synchronized
    fun ensure(context: Context) {
        if (done) return
        done = true
        val app = context.applicationContext
        NanStorage.init(app)
        NanStorage.removeAccountBackup()
        AccountStore.init(app)
        LanguagePrefs.refreshDevice(app)
        ChannelAvatars.init(app)
        com.nan.nantube.data.InnerTube.initVisitor(app)
        com.nan.nantube.data.PlaybackIdentity.init(app)
        com.nan.nantube.data.SabrPrefs.init(app)
        com.nan.nantube.data.PoToken.warmUp(app)
        com.nan.nantube.data.PlayerJs.warmUp(app)
        HomeCache.init(app)
        ShortsSeen.init(app)
        SavedComments.init(app)
        ShortDetector.init(app)
        MusicDetector.init(app)
        TvStore.init(app)
        PipPrefs.init(app)
        GeneralPrefs.init(app)
        PrivacyPrefs.init(app)
    }
}
