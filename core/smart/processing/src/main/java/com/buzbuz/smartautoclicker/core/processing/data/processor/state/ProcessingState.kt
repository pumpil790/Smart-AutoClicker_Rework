/*
 * Copyright (C) 2024 Kevin Buzeau
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.buzbuz.smartautoclicker.core.processing.data.processor.state

import android.content.Context

import com.buzbuz.smartautoclicker.core.base.Dumpable
import com.buzbuz.smartautoclicker.core.base.addDumpTabulationLvl
import com.buzbuz.smartautoclicker.core.domain.model.condition.TriggerCondition
import com.buzbuz.smartautoclicker.core.domain.model.counter.Counter
import com.buzbuz.smartautoclicker.core.domain.model.event.Event
import com.buzbuz.smartautoclicker.core.domain.model.event.ScreenEvent
import com.buzbuz.smartautoclicker.core.domain.model.event.TriggerEvent
import com.buzbuz.smartautoclicker.core.domain.wordlists.IWordlistRepository
import com.buzbuz.smartautoclicker.core.processing.domain.SmartProcessingListener
import java.io.PrintWriter

internal class ProcessingState(
    screenEvents: List<ScreenEvent>,
    triggerEvents: List<TriggerEvent>,
    counters: List<Counter>,
    private val progressListener: SmartProcessingListener?,
    wordlistRepository: IWordlistRepository? = null,
    private val eventsState: EventsState = EventsState(screenEvents, triggerEvents),
    private val broadcastsState: BroadcastsState = BroadcastsState(triggerEvents),
    private val countersState: CountersState = CountersState(counters, progressListener),
    private val timersState: TimersState = TimersState(triggerEvents),
    private val cooldownState: CooldownsState = CooldownsState(),
    private val stringVariablesState: StringVariablesState = StringVariablesState(screenEvents, wordlistRepository),
) : IBroadcastsState by broadcastsState, ICountersState by countersState, ITimersState by timersState,
    IEventsState by eventsState, ICooldownsState by cooldownState, IStringVariablesState by stringVariablesState,
    Dumpable {

    init {
        eventsState.setEventStateListener(object : EventStateListener {
            override fun onEventEnabled(event: Event): Unit = this@ProcessingState.onEventEnabled(event)
            override fun onEventDisabled(event: Event): Unit = this@ProcessingState.onEventDisabled(event)
        })
    }

    fun onProcessingStarted(context: Context) {
        broadcastsState.onProcessingStarted(context)
        timersState.onProcessingStarted()
        stringVariablesState.onProcessingStarted()
    }

    fun onProcessingStopped() {
        broadcastsState.onProcessingStopped()
        timersState.onProcessingStopped()
        stringVariablesState.onProcessingStopped()
    }

    fun clearIterationState() {
        broadcastsState.clearReceivedBroadcast()
    }

    private fun onEventEnabled(event: Event) {
        event.conditions.forEach { condition ->
            if (condition is TriggerCondition.OnTimerReached) timersState.setTimerStartToNow(condition)
        }

        progressListener?.onEventStateChanged(event = event, newValue = true)
    }

    private fun onEventDisabled(event: Event) {
        event.conditions.forEach { condition ->
            if (condition is TriggerCondition.OnTimerReached) timersState.setTimerToDisabled(condition.getValidId())
        }

        cooldownState.removeCooldown(event)
        progressListener?.onEventStateChanged(event = event, newValue = false)
    }

    override fun dump(writer: PrintWriter, prefix: CharSequence) {
        val contentPrefix = prefix.addDumpTabulationLvl()
        val itemPrefix = contentPrefix.addDumpTabulationLvl()

        writer.apply {
            append(prefix).println("* ProcessingState:")

            val screenEvents = eventsState.getScreenEvents()
            append(contentPrefix).println("- ScreenEvents (${screenEvents.size}):")
            screenEvents.forEach { event ->
                val status = if (eventsState.isEventEnabled(event.id.databaseId)) "ENABLED" else "DISABLED"
                append(itemPrefix)
                    .append("[$status] id=${event.id.databaseId} prio=${event.priority} name=\"${event.name}\"")
                    .println()
            }

            val triggerEvents = eventsState.getTriggerEvents()
            append(contentPrefix).println("- TriggerEvents (${triggerEvents.size}):")
            triggerEvents.forEach { event ->
                val status = if (eventsState.isEventEnabled(event.id.databaseId)) "ENABLED" else "DISABLED"
                append(itemPrefix)
                    .append("[$status] id=${event.id.databaseId} name=\"${event.name}\"")
                    .println()
            }

            val counters = countersState.getAllCountersSnapshot()
            append(contentPrefix).println("- Counters (${counters.size}):")
            counters.forEach { (name, value) ->
                append(itemPrefix).append("$name=$value").println()
            }

            val stringVars = stringVariablesState.getAllStringVariablesSnapshot()
            append(contentPrefix).println("- StringVariables (${stringVars.size}):")
            stringVars.forEach { (name, value) ->
                append(itemPrefix).append("$name=\"$value\"").println()
            }
        }
    }
}