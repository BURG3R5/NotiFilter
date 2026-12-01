package co.adityarajput.notifilter

import android.app.Application
import co.adityarajput.notifilter.data.AppContainer
import co.adityarajput.notifilter.services.Preferences
import co.adityarajput.notifilter.utils.setWidgetPreviews
import co.adityarajput.notifilter.utils.subscribeWidgetsToFlows
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.acra.ACRA
import org.acra.config.dialog
import org.acra.config.mailSender
import org.acra.data.StringFormat
import org.acra.ktx.initAcra

class NotiFilterApplication : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()

        if (ACRA.isACRASenderServiceProcess())
            return

        initAcra {
            buildConfigClass = BuildConfig::class.java
            reportFormat = StringFormat.JSON

            mailSender {
                mailTo = Constants.CRASH_REPORT_EMAIL
                subject = "NotiFilter Crash Report"
                additionalSharedPreferences = listOf(Preferences.STATE, Preferences.SETTINGS)
            }

            dialog {
                title = getString(R.string.app_crashed)
                text = getString(R.string.acra_dialog_text)
                commentPrompt = getString(R.string.comments_prompt)
                positiveButtonText = getString(R.string.send_email)
            }
        }

        Preferences.init(this)

        container = AppContainer(this)

        if (BuildConfig.DEBUG) {
            // INFO: While debugging, populate database with demo data for screenshots
            container.seedDemoData()
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            this@NotiFilterApplication.setWidgetPreviews()
            subscribeWidgetsToFlows(this@NotiFilterApplication)
        }
    }
}
