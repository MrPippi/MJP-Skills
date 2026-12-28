package com.example.probe.control;

import com.example.probe.Probe;

/** Negative control: one check that passes, one that fails, and a step that throws (which also ends the run). */
public final class ControlProbe extends Probe {

    @Override
    protected void start() {
        check("deliberately passed check", true);
        check("deliberately failed check", false);
        throw new IllegalStateException("deliberate failure in a step");
    }
}
