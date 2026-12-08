package com.seismoguard.app
/** Process-local, single-consumer handoff; no persistent sensor storage. */
object ComparisonWindowStore {
    private var window:ComparisonCapture.Window?=null
    @Synchronized fun publish(value:ComparisonCapture.Window){window=value}
    @Synchronized fun peek():ComparisonCapture.Window?=window
    @Synchronized fun take():ComparisonCapture.Window?=window.also{window=null}
    @Synchronized fun clear(){window=null}
}
