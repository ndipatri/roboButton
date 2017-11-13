package com.ndipatri.iot.roboButton.utils

import com.ndipatri.iot.roboButton.BuildConfig

import org.slf4j.Logger

class RoboLogger(clazz: Class<*>) {

    private val logger: Logger = org.slf4j.LoggerFactory.getLogger("RoboButton")
    private val prefix: String = clazz.simpleName

    fun d(debug: String) {

        // we suppress all debugs for prod releases

        if (BuildConfig.DEBUG) {
            logger.debug(prefix + " " + debug)
        }
    }

    fun e(error: String) {
        logger.debug(prefix + " " + error)
    }

    fun e(error: String, t: Throwable) {
        logger.debug(prefix + " " + error, t)
    }
}
