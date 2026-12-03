package com.sportradar.gatez.service.gamelogic.enumerated;

public enum MultiplierAggregation {

    ADDITIVE("Multiplier symbols found on screen sum their values into a combined multiplier applied to the win."),

    // NOT YET IMPLEMENTED
    MULTIPLICATIVE("Multiplier symbols found on screen multiply their values together into a combined multiplier."),

    // NOT YET IMPLEMENTED
    CUSTOM("Multiplier aggregation defined by custom game-specific logic.");

    public final String howItWorks;

    MultiplierAggregation(String howItWorks) {
        this.howItWorks = howItWorks;
    }
}
