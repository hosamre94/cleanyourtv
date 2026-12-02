package com.majnioui.tv.prayer;

import java.util.Calendar;

/**
 * Pure Java offline astronomical prayer times calculator (Newcastle / UK unified timetable).
 * Calculates prayer times instantly without requiring internet.
 */
public final class PrayerTimesCalc {

    public static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final double FAJR_ANGLE = 13.6;
    private static final double ISHA_ANGLE = 13.1;
    private static final int DHUHR_MARGIN_MIN = 1;
    private static final int MAGHRIB_MARGIN_MIN = 1;

    private PrayerTimesCalc() {}

    /**
     * Calculates prayer times for a given day and coordinates (Shafi standard Asr).
     * Returns an array of 6 minutes from midnight [Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha].
     */
    public static int[] calculate(Calendar cal, double lat, double lon) {
        return calculate(cal, lat, lon, 0);
    }

    /**
     * Calculates prayer times for a given day, coordinates, and Asr school (0 Shafi, 1 Hanafi).
     * Returns an array of 6 minutes from midnight [Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha].
     */
    public static int[] calculate(Calendar cal, double lat, double lon, int school) {
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);

        double timezone = cal.getTimeZone().getOffset(cal.getTimeInMillis()) / 3600000.0;

        // Julian Date
        if (month <= 2) {
            year -= 1;
            month += 12;
        }
        double a = Math.floor(year / 100.0);
        double b = 2 - a + Math.floor(a / 4.0);
        double jd = Math.floor(365.25 * (year + 4716)) + Math.floor(30.6001 * (month + 1)) + day + b - 1524.5;

        // Equation of time & solar declination
        double d = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double l = fixAngle(q + 1.915 * sin(g) + 0.020 * sin(2 * g));
        double e = 23.439 - 0.00000036 * d;
        double ra = fixAngle(atan2(cos(e) * sin(l), cos(l))) / 15.0;
        double eqt = q / 15.0 - fixHour(ra);
        double decl = asin(sin(e) * sin(l));

        // Noon (Dhuhr)
        double noon = fixHour(12.0 + timezone - lon / 15.0 - eqt);

        // Sunrise and Sunset (standard refraction & sun radius = 0.833 deg)
        double riseAngle = sunAngleTime(0.833, lat, decl);
        double sunriseHour = Double.isNaN(riseAngle) ? fixHour(noon - 6.0) : fixHour(noon - riseAngle);
        double sunsetHour = Double.isNaN(riseAngle) ? fixHour(noon + 6.0) : fixHour(noon + riseAngle);

        double night = sunsetHour > sunriseHour ? (24.0 - (sunsetHour - sunriseHour)) : (sunriseHour - sunsetHour);
        if (night <= 0.0 || night >= 24.0) night = 12.0;

        double fajrAngleHour = sunAngleTime(FAJR_ANGLE, lat, decl);
        double fajrHour = Double.isNaN(fajrAngleHour)
                ? fixHour(sunriseHour - (night * (FAJR_ANGLE / 60.0)))
                : fixHour(noon - fajrAngleHour);

        double ishaAngleHour = sunAngleTime(ISHA_ANGLE, lat, decl);
        double ishaHour = Double.isNaN(ishaAngleHour)
                ? fixHour(sunsetHour + (night * (ISHA_ANGLE / 60.0)))
                : fixHour(noon + ishaAngleHour);

        // Asr (0 = Shafi shadow factor 1.0, 1 = Hanafi shadow factor 2.0)
        double shadowFactor = school == 1 ? 2.0 : 1.0;
        double asrAngle = -arccot(shadowFactor + tan(Math.abs(lat - decl)));
        double asrAngleHour = sunAngleTime(asrAngle, lat, decl);
        double asrHour = Double.isNaN(asrAngleHour)
                ? fixHour(noon + (sunsetHour - noon) * 0.5)
                : fixHour(noon + asrAngleHour);

        int fajrMin = fixMinutes((int) Math.round(fajrHour * 60));
        int sunriseMin = fixMinutes((int) Math.round(sunriseHour * 60));
        int dhuhrMin = fixMinutes((int) Math.round(noon * 60) + DHUHR_MARGIN_MIN);
        int asrMin = fixMinutes((int) Math.round(asrHour * 60));
        int maghribMin = fixMinutes((int) Math.round(sunsetHour * 60) + MAGHRIB_MARGIN_MIN);
        int ishaMin = fixMinutes((int) Math.round(ishaHour * 60));

        return new int[]{fajrMin, sunriseMin, dhuhrMin, asrMin, maghribMin, ishaMin};
    }

    private static double sunAngleTime(double angle, double lat, double decl) {
        double val = (-sin(angle) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl));
        if (val > 1.0 || val < -1.0) return Double.NaN;
        return acos(val) / 15.0;
    }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cos(double deg) { return Math.cos(Math.toRadians(deg)); }
    private static double tan(double deg) { return Math.tan(Math.toRadians(deg)); }
    private static double asin(double x) { return Math.toDegrees(Math.asin(x)); }
    private static double acos(double x) { return Math.toDegrees(Math.acos(x)); }
    private static double atan2(double y, double x) { return Math.toDegrees(Math.atan2(y, x)); }
    private static double arccot(double x) { return Math.toDegrees(Math.atan(1.0 / x)); }

    private static double fixAngle(double a) {
        a = a - 360.0 * Math.floor(a / 360.0);
        return a < 0 ? a + 360.0 : a;
    }

    private static double fixHour(double h) {
        h = h - 24.0 * Math.floor(h / 24.0);
        return h < 0 ? h + 24.0 : h;
    }

    private static int fixMinutes(int m) {
        int r = m % 1440;
        return r < 0 ? r + 1440 : r;
    }
}
