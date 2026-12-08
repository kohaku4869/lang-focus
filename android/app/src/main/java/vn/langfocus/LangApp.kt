package vn.langfocus

import android.app.Application
import vn.langfocus.block.Notifications
import vn.langfocus.model.Store
import vn.langfocus.update.Updater

class LangApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifications.createChannels(this)
        Updater.scheduleDaily(this)
    }
}
