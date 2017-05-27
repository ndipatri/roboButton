package com.ndipatri.iot.roboButton.utils;


import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;

public class ToneHelper {

    /**
     * @param tone Example tone value is ToneGenerator.TONE_DTMF_0
     * @param durationMillis
     */
    public static void playTone(int tone, long durationMillis) {
        ToneGenerator toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 100);
        toneGen.startTone(tone);
        new Handler().postDelayed(() -> toneGen.stopTone(), durationMillis);
    }
}
