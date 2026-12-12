package co.adityarajput.notifilter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.adityarajput.notifilter.services.NotificationListener
import co.adityarajput.notifilter.utils.Logger

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Logger.d("AlarmReceiver", "Received intent with action: ${intent.action}")

        if (intent.action == Constants.ACTION_DISMISS_STALE) {
            if (!NotificationListener.isServiceInitialized) {
                Logger.i(
                    "AlarmReceiver",
                    "Skipping `DISMISS_STALE` because listener is not initialized",
                )
                return
            }

            NotificationListener.instance.dismissNotification(
                key = intent.getStringExtra(Constants.EXTRA_SBN_KEY) ?: return,
                groupKey = intent.getStringExtra(Constants.EXTRA_SBN_GROUP_KEY),
                postTime = intent.getLongExtra(Constants.EXTRA_SBN_POST_TIME, -1L)
                    .takeIf { it >= 0 },
            )
        }
    }
}
