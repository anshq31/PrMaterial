package com.ansh.prmaterial.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RequestNotificationTypeTest {
    @Test
    fun ownerIsNotifiedWhenMemberSubmitsRequest() {
        assertEquals("request_submitted", requestNotificationType(
            "DRAFT", "SUBMITTED", "member", "owner", "owner"))
    }

    @Test
    fun memberIsNotifiedWhenTheirRequestStatusChanges() {
        assertEquals("request_status", requestNotificationType(
            "SUBMITTED", "APPROVED", "member", "member", "owner"))
    }

    @Test
    fun firstSnapshotAndUnrelatedUpdatesDoNotNotify() {
        assertNull(requestNotificationType("", "SUBMITTED", "member", "owner", "owner"))
        assertNull(requestNotificationType("SUBMITTED", "SUBMITTED", "member", "owner", "owner"))
        assertNull(requestNotificationType("DRAFT", "SUBMITTED", "owner", "owner", "owner"))
    }
}
