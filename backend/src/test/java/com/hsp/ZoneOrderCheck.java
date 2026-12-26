package com.hsp;

import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

/**
 * B-080 (F-012 AC-1.7): the order that was red on a computer in India: the class that changes the time zone of the JVM first, then the
 * notice and message tests that write times, and at last a look at every connection that is left. Not part of the normal build (its name
 * ends neither in Test nor in IT), because each class already runs there once. Command in the README, "Tests and the time zone".
 */
@Suite
@SelectClasses(names = {
    "com.hsp.complaint.ComplaintWeeklySummaryIT",
    "com.hsp.notice.NoticeNotificationIT",
    "com.hsp.notice.NoticeTesterIT",
    "com.hsp.notification.SourceGateIT",
    "com.hsp.notification.SourceGatePerPersonIT",
    "com.hsp.common.testsupport.JvmTimeZoneIT"})
class ZoneOrderCheck {
}
