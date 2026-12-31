package com.glintwork.app;
import android.os.SharedMemory;
interface ISound {
    // How loud four parts of the sound are, from bass to treble: one byte each. Never the sound itself.
    oneway void levels(int four);
    // Four bytes the levels are written into instead, so the app needn't be woken for each of them. This side only reads.
    boolean shared(in SharedMemory page);
}
