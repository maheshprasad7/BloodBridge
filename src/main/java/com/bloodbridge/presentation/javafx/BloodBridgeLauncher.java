package com.bloodbridge.presentation.javafx;

import javafx.application.Application;

/**
 * Standard non-JavaFX-subclass launcher entry point.
 */
public final class BloodBridgeLauncher {

    private BloodBridgeLauncher() {
    }

    public static void main(String[] args) {
        Application.launch(BloodBridgeApp.class, args);
    }
}
