package com.ndipatri.iot.roboButton.utils;

import com.ndipatri.iot.roboButton.BuildConfig;

import org.slf4j.Logger;

public class RoboLogger {

    private Logger logger;
    private String prefix;

    public RoboLogger (Class clazz) {
        this.logger = org.slf4j.LoggerFactory.getLogger("RoboButton");
        this.prefix = clazz.getSimpleName();
    }

    public void d(String debug) {

        // we suppress all debugs for prod releases

        if (BuildConfig.DEBUG) {
            logger.debug(prefix + " " + debug);
        }
    }

    public void e(String error) {
        logger.debug(prefix + " " + error);
    }

    public void e(String error, Throwable t) {
        logger.debug(prefix + " " + error, t);
    }
}
