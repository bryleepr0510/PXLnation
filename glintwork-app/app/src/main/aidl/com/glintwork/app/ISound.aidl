package com.glintwork.app;
interface ISound {
    // How loud four parts of the sound are, from bass to treble: one byte each. Never the sound itself.
    oneway void levels(int four);
}
