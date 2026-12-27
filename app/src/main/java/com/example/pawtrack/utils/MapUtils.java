package com.example.pawtrack.utils;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.pawtrack.BuildConfig;
import com.example.pawtrack.R;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.model.LocationPayload;

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.MapTileIndex;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.Polyline;

import java.util.ArrayList;
import java.util.List;

/** Helpers for styling osmdroid maps and overlays. */
public final class MapUtils {

    private MapUtils() {
        // Utility class.
    }

    /** Esri World Imagery is free to use with attribution and needs no API key. */
    private static final OnlineTileSourceBase ESRI_SATELLITE = new OnlineTileSourceBase(
            "EsriWorldImagery",
            1,
            19,
            256,
            ".jpg",
            new String[]{"https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"},
            "Ac Esri") {
        @Override
        public String getTileURLString(long tileIndex) {
            return getBaseUrl()
                    + MapTileIndex.getZoom(tileIndex) + "/"
                    + MapTileIndex.getY(tileIndex) + "/"
                    + MapTileIndex.getX(tileIndex)
                    + imageFilenameEnding();
        }
    };

    /**
     * CARTO basemaps serve the same OpenStreetMap data from a CDN. Since September 2026
     * raster tiles require an API key (see carto.com/basemaps/apikey, free for
     * non-commercial use). The key is supplied via local.properties and injected as
     * {@code BuildConfig.CARTO_API_KEY}; when absent the map falls back to MAPNIK.
     */
    private static String cartoKeySuffix() {
        String key = BuildConfig.CARTO_API_KEY;
        return (key != null && !key.isEmpty()) ? "?key=" + key : "";
    }

    private static OnlineTileSourceBase cartoSource(String name, String path) {
        return new OnlineTileSourceBase(
                name,
                0,
                20,
                256,
                ".png",
                new String[]{"https://basemaps.cartocdn.com/rastertiles/" + path + "/"},
                "© OpenStreetMap contributors © CARTO") {
            @Override
            public String getTileURLString(long tileIndex) {
                return getBaseUrl()
                        + MapTileIndex.getZoom(tileIndex) + "/"
                        + MapTileIndex.getX(tileIndex) + "/"
                        + MapTileIndex.getY(tileIndex)
                        + imageFilenameEnding()
                        + cartoKeySuffix();
            }
        };
    }

    private static final OnlineTileSourceBase CARTO_LIGHT = cartoSource("CartoLight", "light_all");
    private static final OnlineTileSourceBase CARTO_DARK = cartoSource("CartoDark", "dark_all");

    private static boolean isNightMode(Context context) {
        int nightMode = context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public static void applyMapType(MapView map, String mapType) {
        if (map == null) {
            return;
        }
        if (Constants.MAP_SATELLITE.equals(mapType)) {
            map.setTileSource(ESRI_SATELLITE);
        } else if (Constants.MAP_TERRAIN.equals(mapType)) {
            map.setTileSource(TileSourceFactory.OpenTopo);
        } else {
            boolean hasCartoKey = BuildConfig.CARTO_API_KEY != null && !BuildConfig.CARTO_API_KEY.isEmpty();
            if (hasCartoKey) {
                map.setTileSource(isNightMode(map.getContext()) ? CARTO_DARK : CARTO_LIGHT);
            } else {
                map.setTileSource(TileSourceFactory.MAPNIK);
            }
        }
        map.invalidate();
    }

    public static void configureMap(MapView map) {
        map.setMultiTouchControls(true);
        map.setBuiltInZoomControls(false);
        map.setTilesScaledToDpi(true);
        map.getController().setZoom(16.0);
        map.getController().setCenter(new GeoPoint(Constants.DEFAULT_LAT, Constants.DEFAULT_LNG));
        map.getOverlays().add(new org.osmdroid.views.overlay.CopyrightOverlay(map.getContext()));
    }

    public static Drawable pawMarker(Context context) {
        return ResourcesCompat.getDrawable(context.getResources(), R.drawable.ic_paw_marker, null);
    }

    public static Marker createPetMarker(MapView map, Context context, String title) {
        Marker marker = new Marker(map);
        marker.setIcon(pawMarker(context));
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        marker.setTitle(title);
        marker.setInfoWindow(null);
        return marker;
    }

    public static Polyline createTrail(Context context) {
        Polyline line = new Polyline();
        line.getOutlinePaint().setColor(ContextCompat.getColor(context, R.color.trail_orange));
        line.getOutlinePaint().setStrokeWidth(8f);
        line.getOutlinePaint().setStrokeCap(android.graphics.Paint.Cap.ROUND);
        line.getOutlinePaint().setStrokeJoin(android.graphics.Paint.Join.ROUND);
        return line;
    }

    public static List<GeoPoint> toGeoPoints(List<LocationPayload> points) {
        List<GeoPoint> result = new ArrayList<>();
        if (points != null) {
            for (LocationPayload p : points) {
                if (p.hasValidGps()) {
                    result.add(new GeoPoint(p.lat, p.lng));
                }
            }
        }
        return result;
    }

    public static List<GeoPoint> toGeoPointsFromFences(List<GeoFence> fences) {
        List<GeoPoint> result = new ArrayList<>();
        if (fences != null) {
            for (GeoFence f : fences) {
                result.add(new GeoPoint(f.lat, f.lng));
            }
        }
        return result;
    }

    public static Polygon fenceCircle(Context context, GeoFence fence, boolean preview) {
        Polygon circle = new Polygon();
        circle.setPoints(Polygon.pointsAsCircle(new GeoPoint(fence.lat, fence.lng), fence.radius));
        boolean active = preview || fence.active;
        circle.setStrokeColor(ContextCompat.getColor(context,
                active ? R.color.fence_teal_stroke : R.color.fence_inactive_stroke));
        circle.setFillColor(ContextCompat.getColor(context,
                active ? R.color.fence_teal_fill : R.color.fence_inactive_fill));
        circle.setStrokeWidth(preview ? 6f : 4f);
        circle.setTitle(fence.name);
        return circle;
    }

    /** Zooms to show all supplied points with some padding. */
    public static void fitPoints(MapView map, List<GeoPoint> points, int paddingPx) {
        if (map == null || points == null || points.isEmpty()) {
            return;
        }
        // zoomToBoundingBox can loop indefinitely while the map has no size.
        if (map.getWidth() <= 0 || map.getHeight() <= 0) {
            return;
        }
        if (points.size() == 1) {
            map.getController().animateTo(points.get(0));
            map.getController().setZoom(17.0);
            return;
        }
        try {
            BoundingBox box = BoundingBox.fromGeoPoints(points);
            int safePadding = Math.max(0, Math.min(paddingPx,
                    Math.min(map.getWidth(), map.getHeight()) / 4));
            map.zoomToBoundingBox(box, true, safePadding);
        } catch (Exception ignored) {
            // Some points can be invalid; failing to zoom is not fatal.
        }
    }

    public static int scrimColor() {
        return Color.argb(90, 0, 0, 0);
    }
}
