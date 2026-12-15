package com.ansh.prmaterial.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ansh.prmaterial.MainActivity
import com.ansh.prmaterial.R
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

object NotificationCenter {
    private const val CHANNEL_ID = "prmaterial_updates"
    // shortcut: inspect the latest 10 records to limit Spark reads; raise if bursts exceed the polling interval.
    private const val LIMIT = 10L
    private val lock = Any()
    private var scope: CoroutineScope? = null
    private var groupRefs: ListenerRegistration? = null
    private val groupListeners = mutableMapOf<String, List<ListenerRegistration>>()

    fun start(context: Context, userId: String) {
        stop()
        val appContext = context.applicationContext
        val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = work
        groupRefs = FirebaseFirestore.getInstance().collection("users").document(userId)
            .collection("groupRefs").addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !work.isActive) return@addSnapshotListener
                val groupIds = snapshot.documents.map { it.id }.toSet()
                groupListeners.keys.filter { it !in groupIds }.forEach(::removeGroup)
                groupIds.filterNot(groupListeners::containsKey).forEach { groupId ->
                    groupListeners[groupId] = watchGroup(appContext, work, userId, groupId)
                }
            }
    }

    fun stop() {
        groupRefs?.remove()
        groupRefs = null
        groupListeners.values.flatten().forEach(ListenerRegistration::remove)
        groupListeners.clear()
        scope?.cancel()
        scope = null
    }

    suspend fun poll(context: Context, userId: String) {
        val db = FirebaseFirestore.getInstance()
        val groups = db.collection("users").document(userId).collection("groupRefs").get().await()
        groups.documents.forEach { ref -> syncGroup(context, userId, ref.id) }
    }

    private fun watchGroup(
        context: Context,
        scope: CoroutineScope,
        userId: String,
        groupId: String
    ): List<ListenerRegistration> {
        val listeners = mutableListOf<ListenerRegistration>()
        scope.launch {
            val group = FirebaseFirestore.getInstance().collection("groups").document(groupId).get().await()
            if (group.getBoolean("isActive") != true) return@launch
            val ownerId = group.getString("ownerId").orEmpty()
            val groupName = group.getString("organisationName").orEmpty()
            val groupRef = group.reference
            listeners += groupRef.collection("requests")
                .orderBy("updatedAt", Query.Direction.DESCENDING).limit(LIMIT)
                .addSnapshotListener { requests, error ->
                    if (error == null && requests != null) scope.launch {
                        processRequests(context, userId, groupId, ownerId, groupName, requests.documents)
                    }
                }
            listeners += groupRef.collection("inventoryEvents")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(LIMIT)
                .addSnapshotListener { events, error ->
                    if (error == null && events != null) scope.launch {
                        processInventory(context, userId, groupId, groupName, events.documents)
                    }
                }
            if (groupListeners[groupId] !== listeners) listeners.forEach(ListenerRegistration::remove)
        }
        return listeners
    }

    private suspend fun syncGroup(context: Context, userId: String, groupId: String) {
        val ref = FirebaseFirestore.getInstance().collection("groups").document(groupId)
        val group = ref.get().await()
        if (!group.exists() || group.getBoolean("isActive") != true) return
        val requests = ref.collection("requests").orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(LIMIT).get().await().documents
        val events = ref.collection("inventoryEvents").orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(LIMIT).get().await().documents
        processRequests(context, userId, groupId, group.getString("ownerId").orEmpty(),
            group.getString("organisationName").orEmpty(), requests)
        processInventory(context, userId, groupId, group.getString("organisationName").orEmpty(), events)
    }

    private fun processRequests(
        context: Context,
        userId: String,
        groupId: String,
        ownerId: String,
        groupName: String,
        documents: List<DocumentSnapshot>
    ) = synchronized(lock) {
        val prefs = context.getSharedPreferences("local_notifications", Context.MODE_PRIVATE)
        val key = "requests_${userId}_$groupId"
        val previous = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val current = JSONObject()
        documents.forEach { request ->
            val status = request.getString("status") ?: return@forEach
            val oldStatus = previous.optString(request.id, "")
            val creator = request.getString("createdBy").orEmpty()
            val title = request.getString("title")?.takeIf(String::isNotBlank) ?: "Request"
            when (requestNotificationType(oldStatus, status, creator, userId, ownerId)) {
                "request_submitted" -> {
                    show(context, userId, groupId, request.id, "request_submitted",
                        "$groupName: New request", "${request.getString("createdByName") ?: "A member"} submitted $title.",
                        "request_${request.id}_$status")
                }
                "request_status" -> {
                    show(context, userId, groupId, request.id, "request_status",
                        "$groupName: Request update", "$title is now ${status.replace('_', ' ').lowercase()}.",
                        "request_${request.id}_$status")
                }
                else -> Unit
            }
            current.put(request.id, status)
        }
        prefs.edit().putString(key, current.toString()).apply()
    }

    private fun processInventory(
        context: Context,
        userId: String,
        groupId: String,
        groupName: String,
        documents: List<DocumentSnapshot>
    ) = synchronized(lock) {
        val prefs = context.getSharedPreferences("local_notifications", Context.MODE_PRIVATE)
        val key = "inventory_${userId}_$groupId"
        val previous = prefs.getStringSet(key, null)
        val current = documents.map { it.id }.toSet()
        if (previous != null) documents.filter { it.id !in previous }.forEach { event ->
            val data = event.data ?: return@forEach
            val type = data["type"]?.toString().orEmpty()
            val itemName = data["itemName"]?.toString() ?: "Inventory"
            val actor = data["actorName"]?.toString() ?: "A member"
            val body = when (type) {
                "REQUEST_STOCK_ADDED" -> "$itemName was completed; ${data["itemCount"] ?: 1} items added to inventory."
                "STOCK_TAKEN" -> "$actor took ${data["quantity"] ?: "some"} from $itemName."
                "STOCK_RETURNED" -> "$actor returned ${data["quantity"] ?: "some"} to $itemName."
                else -> "$actor added ${data["quantity"] ?: "some"} ${data["inventorySection"] ?: ""} stock: $itemName."
            }
            show(context, userId, groupId, data["requestId"]?.toString(), "inventory_operation",
                "$groupName: Inventory updated", body, "inventory_${event.id}")
        }
        prefs.edit().putStringSet(key, current).apply()
    }

    private fun show(
        context: Context,
        userId: String,
        groupId: String,
        requestId: String?,
        type: String,
        title: String,
        body: String,
        eventId: String
    ) {
        createChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("push_group_id", groupId)
            putExtra("push_request_id", requestId)
            putExtra("push_type", type)
        }
        val pending = PendingIntent.getActivity(context, eventId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            runCatching { NotificationManagerCompat.from(context).notify(eventId.hashCode(), notification) }
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "PrMaterial updates", NotificationManager.IMPORTANCE_DEFAULT)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun removeGroup(groupId: String) {
        groupListeners.remove(groupId)?.forEach(ListenerRegistration::remove)
    }
}

internal fun requestNotificationType(
    previousStatus: String,
    status: String,
    creatorId: String,
    userId: String,
    ownerId: String
): String? = when {
    previousStatus.isNotEmpty() && previousStatus != status && previousStatus == "DRAFT" &&
        status == "SUBMITTED" && creatorId != userId && userId == ownerId -> "request_submitted"
    previousStatus.isNotEmpty() && previousStatus != status && creatorId == userId && userId != ownerId ->
        "request_status"
    else -> null
}
