package com.github.avbox.osc.sourcedata

import java.awt.EventQueue

internal actual fun isUiThread(): Boolean = EventQueue.isDispatchThread()
