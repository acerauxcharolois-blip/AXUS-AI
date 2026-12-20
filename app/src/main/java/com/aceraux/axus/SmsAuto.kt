package com.aceraux.axus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicInteger

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        S.ensure(c)
        if (!S.smsOn) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(i) ?: return
        val parNum = LinkedHashMap<String, StringBuilder>()
        for (m in msgs) {
            val n = m.originatingAddress ?: continue
            parNum.getOrPut(n) { StringBuilder() }.append(m.messageBody ?: "")
        }
        for ((n, t) in parNum) {
            val s = Intent(c, SmsService::class.java).putExtra("n", n).putExtra("t", t.toString())
            ContextCompat.startForegroundService(c, s)
        }
    }
}

class SmsService : Service() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val actifs = AtomicInteger(0)

    companion object {
        val recents = HashMap<String, ArrayList<Long>>()
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        notifier()
        val n = i?.getStringExtra("n")
        val t = i?.getStringExtra("t")
        if (n == null || t == null) { stopSelf(); return START_NOT_STICKY }
        S.ensure(this)
        actifs.incrementAndGet()
        scope.launch {
            try { traiter(n, t) } catch (e: Exception) {} finally {
                if (actifs.decrementAndGet() <= 0) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun notifier() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("sms", "Assistant SMS", NotificationManager.IMPORTANCE_LOW))
        }
        val n = Notification.Builder(this, "sms")
            .setContentTitle("AXUS répond à un SMS")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .build()
        startForeground(7, n)
    }

    private suspend fun traiter(n: String, t: String) {
        val chiffres = n.filter { it.isDigit() }
        if (n.any { it.isLetter() } || chiffres.length < 7) return
        if (S.key.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(recents) {
            val l = recents.getOrPut(n) { ArrayList() }
            l.removeAll { now - it > 60000 }
            l.add(now)
            if (l.size > 5) return
        }
        val ch = withContext(Dispatchers.Main) { S.chatSms(n) }
        val hist = withContext(Dispatchers.Main) {
            ch.msgs.add(Msg(true, t))
            S.save()
            ch.msgs.toList().takeLast(12)
        }
        val rep = Ai.repondreSms(hist)
        if (rep.isBlank()) return
        envoyer(n, rep)
        withContext(Dispatchers.Main) { ch.msgs.add(Msg(false, rep)); S.save() }
    }

    @Suppress("DEPRECATION")
    private fun envoyer(n: String, t: String) {
        val sm = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        sm.sendMultipartTextMessage(n, null, sm.divideMessage(t), null, null)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
