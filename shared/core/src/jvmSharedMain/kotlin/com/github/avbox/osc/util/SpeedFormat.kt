package com.github.avbox.osc.util

import java.text.DecimalFormat

object SpeedFormat {

    @JvmStatic
    fun displaySpeed(speed: Long, show: Boolean): String {
        return if (speed > 1048576)
            DecimalFormat("#.00").format(speed / 1048576.0) + "MB/s"
        else if (speed > 1024)
            (speed / 1024).toString() + "KB/s"
        else
            if (speed > 0) speed.toString() + "B/s" else (if (show) "0B/s" else "")
    }
}
