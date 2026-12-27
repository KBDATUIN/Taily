package com.example.pawtrack.model;

/** Simple stats calculated from one day of route points. */
public class DayStats {

    public final double distanceMeters;
    public final long activeMillis;
    public final double maxSpeedKmh;
    public final int pointCount;

    public DayStats(double distanceMeters, long activeMillis, double maxSpeedKmh, int pointCount) {
        this.distanceMeters = distanceMeters;
        this.activeMillis = activeMillis;
        this.maxSpeedKmh = maxSpeedKmh;
        this.pointCount = pointCount;
    }
}
