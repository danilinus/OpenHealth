package com.example.openhealth.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Единый набор иконок действий: скруглённые Material Rounded, одинаковая форма и толщина по всему приложению.
 * Экраны берут иконку отсюда, например `ActionIcons.add`.
 */
object ActionIcons {
	val add: ImageVector = Icons.Rounded.Add
	val copy: ImageVector = Icons.Rounded.ContentCopy
	val edit: ImageVector = Icons.Rounded.Edit
	val delete: ImageVector = Icons.Rounded.Delete
	val mark: ImageVector = Icons.Rounded.Check
	val done: ImageVector = Icons.Rounded.CheckCircle
	val take: ImageVector = Icons.Rounded.Check
	val skip: ImageVector = Icons.Rounded.SkipNext
	val postpone: ImageVector = Icons.Rounded.Snooze
	val photo: ImageVector = Icons.Rounded.PhotoCamera
	val image: ImageVector = Icons.Rounded.Image
	val calendar: ImageVector = Icons.Rounded.CalendarMonth
	val schedule: ImageVector = Icons.Rounded.Event
	val chart: ImageVector = Icons.Rounded.BarChart
	val trend: ImageVector = Icons.Rounded.ShowChart
	val record: ImageVector = Icons.Rounded.EditNote
	val analysis: ImageVector = Icons.Rounded.Biotech
	val medication: ImageVector = Icons.Rounded.Medication
	val settings: ImageVector = Icons.Rounded.Settings
	val sort: ImageVector = Icons.Rounded.Sort
	val dragHandle: ImageVector = Icons.Rounded.DragHandle
	val show: ImageVector = Icons.Rounded.Visibility
	val hide: ImageVector = Icons.Rounded.VisibilityOff
	val back: ImageVector = Icons.Rounded.ArrowBack
	val close: ImageVector = Icons.Rounded.Close
	val search: ImageVector = Icons.Rounded.Search
	val more: ImageVector = Icons.Rounded.MoreVert
	val notifications: ImageVector = Icons.Rounded.Notifications
	val history: ImageVector = Icons.Rounded.History
	val undo: ImageVector = Icons.Rounded.Undo
	val archive: ImageVector = Icons.Rounded.Archive
	val unarchive: ImageVector = Icons.Rounded.Unarchive
}
