package org.openstrap.app.ui.workout

import org.openstrap.app.presentation.WorkoutCopy
import org.openstrap.app.presentation.WorkoutCopy.ReadyHero
import org.openstrap.core.strap.ConnectionState
import org.openstrap.ui.words.*

/*
 * Ready's hero from the strap's connection. Here rather than in [WorkoutCopy], since presentation reads nothing from
 * device: the words stay pure, this picks them by the connection. The text is in res/values/strings_workout_start.xml.
 */

/** "Strap connected" and "Live from your strap.", with the battery when low; "Strap not connected" otherwise. */
fun WorkoutCopy.readyHero(connection: ConnectionState, bpm: Int?, strings: Strings = Strings.app): ReadyHero = when (connection) {
    is ConnectionState.Connected -> {
        val low = connection.batteryPercent?.takeIf { it <= READY_LOW_BATTERY && !connection.charging }
        val line = when {
            low == null -> strings.get(if (bpm != null) Res.string.workout_ready_live else Res.string.workout_ready_waiting)
            bpm != null -> strings.format(Res.string.workout_ready_live_battery, low)
            else -> strings.format(Res.string.workout_ready_waiting_battery, low)
        }
        ReadyHero(strings.get(Res.string.workout_ready_connected), line, live = true)
    }
    ConnectionState.Connecting, ConnectionState.Authenticating ->
        ReadyHero(strings.get(Res.string.workout_ready_connecting), strings.get(Res.string.workout_ready_anyway), live = false)
    ConnectionState.NotPaired ->
        ReadyHero(strings.get(Res.string.workout_ready_not_paired), strings.get(Res.string.workout_ready_anyway), live = false)
    ConnectionState.Disconnected, ConnectionState.BluetoothOff, is ConnectionState.Failed ->
        ReadyHero(strings.get(Res.string.workout_ready_not_connected), strings.get(Res.string.workout_ready_anyway), live = false)
}
