package com.rez.notif.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * The old "شاخ گاو" widget. The app is a money manager now, so it shows the same calendar widget
 * as [CalendarWidget] (today's Persian date, prices, the next things on the calendar); both are kept in step.
 */
class NotifWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        CalendarWidget.refreshSoon(context)
    }
}
