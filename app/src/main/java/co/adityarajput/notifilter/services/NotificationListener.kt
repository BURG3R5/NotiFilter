package co.adityarajput.notifilter.services

import android.app.AlarmManager
import android.app.Notification.FLAG_AUTO_CANCEL
import android.app.Notification.FLAG_GROUP_SUMMARY
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.media.AudioManager
import android.os.Build
import android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import co.adityarajput.notifilter.Constants
import co.adityarajput.notifilter.R
import co.adityarajput.notifilter.data.AppContainer
import co.adityarajput.notifilter.data.Cache
import co.adityarajput.notifilter.data.models.*
import co.adityarajput.notifilter.utils.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit.MILLIS
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class NotificationListener : NotificationListenerService() {
    companion object {
        @Volatile
        private var _instance: NotificationListener? = null

        var instance: NotificationListener
            get() = _instance ?: throw IllegalStateException("NotificationListener not initialized")
            private set(value) {
                _instance = value
            }

        val isServiceInitialized get() = _instance != null

        val activeNotifications
            get() = _instance?.activeNotifications
                ?.filter { it.notification.flags and FLAG_GROUP_SUMMARY == 0 }
                ?.mapIndexed { id, sbn -> Notification(sbn, id) } ?: emptyList()

        const val NOTIFICATION_SOUND_DURATION = 3000L

        private const val DISMISSAL_SNOOZE_DURATION = 5 * 60 * 60 * 1000L
        private const val DISMISSAL_VERIFICATION_ATTEMPTS = 5
        private const val DISMISSAL_VERIFICATION_DELAY_MS = 200L
        private const val DISMISSAL_ABSENT_CHECKS_REQUIRED = 2

        fun createAlertNotificationChannel() {
            if (instance.notificationManager.getNotificationChannel(Constants.ALERT_NOTIFICATION_CHANNEL_ID) == null) {
                instance.notificationManager.createNotificationChannel(
                    NotificationChannel(
                        Constants.ALERT_NOTIFICATION_CHANNEL_ID,
                        instance.getString(R.string.alert_channel_name),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = instance.getString(R.string.alert_channel_description)
                    },
                )
            }
        }

        fun createReplaceNotificationChannel(filterId: Int, openSettings: Boolean = false) {
            val channelId = Constants.getReplaceNotificationChannelId(filterId)
            if (instance.notificationManager.getNotificationChannel(channelId) == null) {
                instance.notificationManager.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        instance.getString(R.string.replace_channel_name, filterId),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = instance.getString(R.string.replace_channel_description)
                    },
                )
            }
            if (openSettings) {
                instance.startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, instance.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }

        fun updateForegroundStatus(runInForeground: Boolean): Boolean {
            if (!isServiceInitialized) {
                Logger.i(
                    "NotificationListener",
                    "Skipping foreground toggle because service is not initialized",
                )
                return false
            }

            if (runInForeground) {
                instance.startForeground()
            } else {
                instance.stopForeground(STOP_FOREGROUND_REMOVE)
            }

            return true
        }
    }

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private val repository by lazy { AppContainer(this).repository }

    private val audioManager by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val notificationManager by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val alarmManager by lazy { getSystemService(ALARM_SERVICE) as AlarmManager }

    @Volatile
    private var filters: List<Filter> = emptyList()

    @Volatile
    private var notifications: List<Notification> = emptyList()

    @Volatile
    private var cooldowns: Map<Int, Long> = emptyMap()

    override fun onCreate() {
        super.onCreate()
        instance = this
        Logger.i("NotificationListener", "Service created")

        if (Preferences.runInForeground)
            startForeground()

        serviceScope.launch {
            notifications = repository.notifications().first()
            repository.filters().collectLatest { newFilters ->
                filters = newFilters
                Logger.d("NotificationListener", "Filters updated: $filters")
            }
        }
    }

    fun startForeground() {
        notificationManager.createNotificationChannel(
            NotificationChannel(
                Constants.FOREGROUND_NOTIFICATION_CHANNEL_ID,
                getString(R.string.foreground_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.foreground_channel_description)
                enableLights(false)
                enableVibration(false)
                setShowBadge(false)
                setSound(null, null)
            },
        )
        startForeground(
            Constants.FOREGROUND_NOTIFICATION_ID,
            NotificationCompat.Builder(this, Constants.FOREGROUND_NOTIFICATION_CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name_launcher))
                .setContentText(getString(R.string.foreground_notification_content))
                .setSmallIcon(R.drawable.notifications_off)
                .setOngoing(true).setSilent(true).build(),
        )
        Logger.i("NotificationListener", "Promoted to foreground")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Logger.i("NotificationListener", "Listener connected")
        serviceScope.launch { TextToSpeech.initialize(this@NotificationListener) }
        setListenerHints(0)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.isGroupSummary) {
            // INFO: Summaries are not filtered directly. `dismissNotification` cancels one
            // after its last child notification has been dismissed.
            Logger.d(
                "NotificationListener",
                "Ignoring group summary notification $sbn",
            )
            return
        }

        Logger.d(
            "NotificationListener",
            "Received $sbn with extras ${sbn.notification.extras.printable}",
        )
        val notification = Notification(sbn)
        val intents = Intents(sbn)
        Logger.d("NotificationListener", "Received $notification")

        // INFO: Snapshot volatiles
        val filters = filters.toList()
        val notifications = notifications.toList()

        val filter = filters.filter {
            (notification.origin == it.app.packageName || it.app == Any)
                    && it.enabled
                    && it.schedule.includesNow()
                    && it.matchesTextOf(notification)
                    && it.isNotOnCooldown(notifications)
        }.minByOrNull { it.priority } ?: return

        Logger.i("NotificationListener", "Matched $filter")
        val shouldRegisterHit = executeFilterOnNotification(filter, sbn)

        if (shouldRegisterHit)
            serviceScope.launch {
                repository.registerHit(
                    filter,
                    notification.copy(
                        filterId = filter.id,
                        showInHistory = filter.historyEnabled,
                        showInWidget = filter.widgetEnabled,
                    ),
                )
                Cache.intents[notification.data.hashCode()] = intents
                this@NotificationListener.notifications = repository.notifications().first()
                Logger.d("NotificationListener", "Notifications updated: $notifications")
            }
    }

    private fun executeFilterOnNotification(
        filter: Filter,
        sbn: StatusBarNotification,
        notification: Notification = Notification(sbn),
        intents: Intents = Intents(sbn),
    ): Boolean {
        when (filter.action) {
            is Action.DISMISS ->
                dismissNotification(sbn.key, sbn.groupKey, snooze = !sbn.isGroupSummary)

            is Action.TAP_NOTIFICATION ->
                try {
                    intents.launchMain()
                } catch (e: Exception) {
                    Logger.e("NotificationListener", "Failed to tap notification", e)
                    return false
                }

            is Action.TAP_BUTTON ->
                try {
                    intents.actions.entries.find {
                        filter.action.buttonRegex.containsMatchIn(it.key)
                    }?.value?.send()
                } catch (e: Exception) {
                    Logger.e("NotificationListener", "Failed to tap button", e)
                    return false
                }

            is Action.BATCH -> {
                val zone = ZoneId.systemDefault()
                val now = ZonedDateTime.now(zone)
                val today = now.toLocalDate().atStartOfDay(zone)
                var batchLength = (filter.action.batchLength * 3_600_000L).toLong()
                if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                    // INFO: While debugging, batch for minutes instead of hours
                    batchLength /= 60
                }

                val untilNextBatch = batchLength - today.until(now, MILLIS) % batchLength

                if ((untilNextBatch < 1000L) || (batchLength - untilNextBatch < 1000L)) {
                    Logger.d("NotificationListener", "Less than 1 second to batch boundary")
                } else if (notifications.any { it.data == notification.data }) {
                    // TODO: The above condition does not use the updated `notification.matches(other, delay)` check.
                    Logger.d("NotificationListener", "Already batched")
                    return false
                } else {
                    snoozeNotification(
                        sbn.key,
                        min(untilNextBatch, now.until(today.plusDays(1), MILLIS)),
                    )
                }
            }

            is Action.DELAY -> {
                val zone = ZoneId.systemDefault()
                val now = ZonedDateTime.now(zone)
                val delay =
                    if (filter.action.delayLength != null)
                        (filter.action.delayLength * 60_000L).toLong()
                    else
                        now.until(
                            now.toLocalDate()
                                .plusDays(if (filter.schedule.end < filter.schedule.start) 1 else 0)
                                .atStartOfDay(zone)
                                .plusMinutes(filter.schedule.end.toLong()),
                            MILLIS,
                        )

                if (delay < 1000L) {
                    Logger.d("NotificationListener", "Less than 1 second of delay")
                } else if (notifications.any { notification.matches(it, delay) }) {
                    Logger.d("NotificationListener", "Already delayed")
                    return false
                } else {
                    snoozeNotification(sbn.key, delay)
                }
            }

            is Action.DEBOUNCE -> {
                if (!cooldowns.containsKey(filter.id)) {
                    Logger.d("NotificationListener", "Setting cooldown")
                    cooldowns += filter.id to (System.currentTimeMillis() + (filter.action.cooldownLength * 60_000L).toLong())
                    muteNotificationsWhileCooldown(filter)
                } else {
                    Logger.i("NotificationListener", "Updating cooldown")
                    cooldowns += filter.id to (System.currentTimeMillis() + (filter.action.cooldownLength * 60_000L).toLong())
                }
            }

            is Action.MUTE -> serviceScope.launch {
                delay(300.milliseconds)
                Logger.i("NotificationListener", "Muting")
                setListenerHints(HINT_HOST_DISABLE_NOTIFICATION_EFFECTS)
                delay(NOTIFICATION_SOUND_DURATION.milliseconds)
                Logger.d("NotificationListener", "Unmuting")
                setListenerHints(0)
            }

            is Action.ALERT -> {
                notificationManager.notify(
                    Constants.ALERT_NOTIFICATION_ID,
                    NotificationCompat.Builder(this, Constants.ALERT_NOTIFICATION_CHANNEL_ID)
                        .setContentTitle(getString(R.string.app_name_launcher))
                        .setSmallIcon(R.drawable.notifications_off)
                        .setAutoCancel(true).build(),
                )
                serviceScope.launch {
                    delay(filter.action.alertLifespan.seconds)
                    notificationManager.cancel(Constants.ALERT_NOTIFICATION_ID)
                }
            }

            is Action.DISTURB -> {
                if (!cooldowns.containsKey(filter.id) && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                    Logger.d("NotificationListener", "Disabling DND")
                    cooldowns += filter.id to (System.currentTimeMillis() + (filter.action.pauseLength * 60_000L).toLong())
                    snoozeNotification(sbn.key, 100)
                    disableDNDWhileCooldown(filter)
                } else {
                    Logger.i("NotificationListener", "Extending disturbance")
                    cooldowns += filter.id to (System.currentTimeMillis() + (filter.action.pauseLength * 60_000L).toLong())
                }
            }

            is Action.DISMISS_STALE -> {
                serviceScope.launch {
                    var retentionLength = (filter.action.retentionLength * 60_000L).toLong()
                    if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                        // INFO: While debugging, retain for shorter intervals
                        retentionLength /= 5
                    }

                    alarmManager.sendIntent(
                        this@NotificationListener,
                        retentionLength,
                        sbn.key.hashCode(),
                    ) {
                        action = Constants.ACTION_DISMISS_STALE
                        putExtra(Constants.EXTRA_SBN_KEY, sbn.key)
                        putExtra(Constants.EXTRA_SBN_GROUP_KEY, sbn.groupKey)
                        putExtra(Constants.EXTRA_SBN_POST_TIME, sbn.postTime)
                        putExtra(Constants.EXTRA_SBN_IS_CLEARABLE, sbn.isClearable)
                    }
                }
            }

            is Action.REPLACE -> {
                createReplaceNotificationChannel(filter.id)
                val allPackages = Cache.getAllPackages(packageManager)

                // INFO: Cancel only. Snoozing here could hide a later message that reuses
                // the same key for `DISMISSAL_SNOOZE_DURATION`.
                dismissNotification(sbn.key, sbn.groupKey, snooze = false)
                notificationManager.notify(
                    Constants.getReplaceNotificationId(filter.id),
                    NotificationCompat
                        .Builder(this, Constants.getReplaceNotificationChannelId(filter.id))
                        .setContentTitle(
                            filter.action.titleTemplate.replaceWithNotificationData(
                                notification, allPackages,
                            ),
                        )
                        .setContentText(
                            filter.action.contentTemplate.replaceWithNotificationData(
                                notification, allPackages,
                            ),
                        )
                        .setAutoCancel(sbn.notification.flags and FLAG_AUTO_CANCEL != 0)
                        .setSmallIcon(R.drawable.notifications_off)
                        .setContentIntent(sbn.notification.contentIntent)
                        .build(),
                )
            }

            is Action.READ -> {
                TextToSpeech.speak(
                    filter.action.speechTemplate.replaceWithNotificationData(
                        notification,
                        Cache.getAllPackages(packageManager),
                    ),
                    sbn.id,
                )
            }
        }

        return true
    }

    /**
     * Acts on active notifications that match the filter.
     *
     * Disregards `filter.enabled`, `filter.schedule`, and `filter.cooldown`.
     */
    fun executeFilterOnActiveNotifications(filter: Filter) =
        super.activeNotifications.filter {
            (it.packageName == filter.app.packageName || filter.app == Any)
                    && filter.matchesTextOf(Notification(it))
        }.forEach { sbn ->
            Logger.i("NotificationListener", "$sbn matched $filter")
            executeFilterOnNotification(filter, sbn)
        }

    /**
     * Cancels a notification and cleans up its group summary once it is gone.
     *
     * [postTime] should be passed by callers that may hold a stale [key], such as
     * `DISMISS_STALE`. If the notification currently using that key has a different post
     * time, the key was reused and the newer notification is left alone.
     *
     * [snooze] is disabled for `REPLACE` and for group summaries, because snoozing either
     * can hide later messages that reuse the same key or group for
     * [DISMISSAL_SNOOZE_DURATION].
     */
    fun dismissNotification(
        key: String,
        groupKey: String? = null,
        postTime: Long? = null,
        snooze: Boolean = true,
    ) {
        val target = activeNotificationsOrNull()?.firstOrNull { it.key == key }

        if (target != null && postTime != null && target.postTime != postTime) {
            Logger.d(
                "NotificationListener",
                "Ignoring stale dismissal for $key because its key was reused",
            )
            cleanUpGroup(groupKey)
            return
        }

        if (snooze)
            cancelAndSnooze(key)
        else
            cancelSafely(key)

        verifyDismissal(
            key = key,
            groupKey = target?.groupKey ?: groupKey,
            originalPostTime = target?.postTime,
            snooze = snooze,
        )
    }

    private fun cancelAndSnooze(key: String) {
        cancelSafely(key)
        snoozeSafely(key)
    }

    private fun cancelSafely(key: String) {
        try {
            Logger.d("NotificationListener", "Canceling notification $key")
            cancelNotification(key)
        } catch (e: Exception) {
            Logger.e("NotificationListener", "Failed to cancel notification $key", e)
        }
    }

    private fun snoozeSafely(key: String) {
        try {
            Logger.d("NotificationListener", "Snoozing notification $key")
            snoozeNotification(key, DISMISSAL_SNOOZE_DURATION)
        } catch (e: Exception) {
            Logger.e("NotificationListener", "Failed to snooze notification $key", e)
        }
    }

    /**
     * Some apps (notably WhatsApp) re-post a notification after its `deleteIntent` runs,
     * so cancelling alone can leave a fresh copy behind. Watch the notification for the
     * whole verification window and snooze it whenever it comes back. Once it has stayed
     * gone for a few checks, cancel a group summary that no longer has any children.
     *
     * An orphaned summary is cancelled but not snoozed: snoozing a summary snoozes every
     * child in its group, and the app re-creates the summary when it needs one.
     */
    private fun verifyDismissal(
        key: String,
        groupKey: String?,
        originalPostTime: Long?,
        snooze: Boolean,
    ) {
        serviceScope.launch {
            var snoozedPostTime = originalPostTime
            var absentChecks = 0
            var groupCleaned = false

            repeat(DISMISSAL_VERIFICATION_ATTEMPTS) {
                delay(DISMISSAL_VERIFICATION_DELAY_MS)

                val active = activeNotificationsOrNull() ?: return@launch
                val live = active.firstOrNull { it.key == key }

                if (live != null) {
                    absentChecks = 0

                    if (snooze && shouldSnoozeAgain(live.postTime, snoozedPostTime)) {
                        Logger.d(
                            "NotificationListener",
                            "Notification $key was posted again; snoozing it",
                        )
                        snoozeSafely(key)
                        snoozedPostTime = live.postTime
                    }

                    return@repeat
                }

                absentChecks++

                // INFO: Require the notification to stay gone before touching its group,
                // so a delayed re-post is not mistaken for a finished dismissal.
                if (!groupCleaned && absentChecks >= DISMISSAL_ABSENT_CHECKS_REQUIRED) {
                    groupCleaned = true
                    cleanUpGroup(groupKey, active)
                }
            }
        }
    }

    private fun cleanUpGroup(
        groupKey: String?,
        active: Array<out StatusBarNotification>? = null,
    ) {
        if (groupKey.isNullOrEmpty())
            return

        val notifications = active ?: activeNotificationsOrNull() ?: return
        val summaryKey = orphanedGroupSummaryKey(
            groupKey = groupKey,
            active = notifications.map {
                GroupedNotification(it.key, it.groupKey, it.isGroupSummary)
            },
        ) ?: return

        Logger.d("NotificationListener", "Dismissing orphaned group summary $summaryKey")
        cancelSafely(summaryKey)
    }

    private fun activeNotificationsOrNull(): Array<out StatusBarNotification>? = try {
        super.activeNotifications
    } catch (e: Exception) {
        Logger.e("NotificationListener", "Failed to read active notifications", e)
        null
    }

    private fun muteNotificationsWhileCooldown(filter: Filter) {
        serviceScope.launch {
            delay(NOTIFICATION_SOUND_DURATION.milliseconds) // INFO: Wait for original notification sound
            Logger.d("NotificationListener", "Applying cooldown")
            setListenerHints(HINT_HOST_DISABLE_NOTIFICATION_EFFECTS)
            try {
                while (true) {
                    val cooldownEnd = cooldowns[filter.id] ?: break
                    if (System.currentTimeMillis() > cooldownEnd) break
                    delay(500.milliseconds)
                }
            } finally {
                Logger.d("NotificationListener", "Cooldown ended")
                cooldowns -= filter.id
                setListenerHints(0)
            }
        }
    }

    private fun disableDNDWhileCooldown(filter: Filter) {
        val originalInterruptionFilter = notificationManager.currentInterruptionFilter
        val originalRingerMode = audioManager.ringerMode

        audioManager.setRingerMode(AudioManager.RINGER_MODE_NORMAL)
        if (Build.VERSION.SDK_INT <= VANILLA_ICE_CREAM) {
            notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        }

        serviceScope.launch {
            try {
                while (true) {
                    val cooldownEnd = cooldowns[filter.id] ?: break
                    if (System.currentTimeMillis() > cooldownEnd) break
                    delay(500.milliseconds)
                }
            } finally {
                Logger.d("NotificationListener", "Disturbance ended")
                cooldowns -= filter.id

                audioManager.ringerMode = originalRingerMode
                if (Build.VERSION.SDK_INT <= VANILLA_ICE_CREAM) {
                    notificationManager.setInterruptionFilter(originalInterruptionFilter)
                }
            }
        }
    }

    private fun setListenerHints(hints: Int) {
        try {
            requestListenerHints(hints)
        } catch (e: SecurityException) {
            Logger.e("NotificationListener", "Couldn't request hints", e)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance == this) _instance = null
        Logger.i("NotificationListener", "Listener disconnected")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (_instance == this) _instance = null
        if (Preferences.runInForeground)
            stopForeground(STOP_FOREGROUND_REMOVE)
        serviceJob.cancel()
    }
}

private val StatusBarNotification.isGroupSummary
    get() = notification.flags and FLAG_GROUP_SUMMARY != 0

internal data class GroupedNotification(
    val key: String,
    val groupKey: String?,
    val isGroupSummary: Boolean,
)

/**
 * Returns the key of the group summary in [groupKey] when the group has no child
 * notifications left, or `null` when there is nothing to dismiss.
 */
internal fun orphanedGroupSummaryKey(
    groupKey: String?,
    active: List<GroupedNotification>,
): String? {
    if (groupKey.isNullOrEmpty())
        return null

    val group = active.filter { it.groupKey == groupKey }
    val summary = group.firstOrNull { it.isGroupSummary } ?: return null
    val hasChildren = group.any { !it.isGroupSummary }

    return summary.key.takeUnless { hasChildren }
}

/**
 * Returns whether a live notification should be snoozed again. A `null` [snoozedPostTime]
 * means the original post time is unknown, so the notification is treated as posted again.
 */
internal fun shouldSnoozeAgain(livePostTime: Long, snoozedPostTime: Long?): Boolean =
    snoozedPostTime == null || livePostTime > snoozedPostTime

