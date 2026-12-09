"use client";

import React, { useEffect, useMemo, useRef, useState } from 'react';

import 'mapbox-gl/dist/mapbox-gl.css';
import mapboxgl from "mapbox-gl";

import DimensionControl from "@/mapbox/DimensionControl";
import StyleControl from "@/mapbox/StyleControl";

const MAPBOX_TOKEN = process.env.NEXT_PUBLIC_MAPBOX_TOKEN;
mapboxgl.accessToken = MAPBOX_TOKEN;

function formatDate(dateStr) {
  const d = new Date(dateStr + 'T00:00:00');
  return d.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' });
}

// Distinct on the green/brown outdoors basemap; cycles when there are more routes than colors.
const ROUTE_COLORS = ["#d62728", "#1f77b4", "#9467bd", "#ff7f0e", "#e377c2", "#17becf", "#8c564b", "#111827"];
const NO_SEASON_COLOR = "#6b7280";

const newestFirst = (a, b) => b.properties.date.localeCompare(a.properties.date);

// Adds a `color` property to each route. "season" colors by the season the trip falls in
// (and returns a legend); "trip" gives each route its own color; anything else uses one color.
function colorRoutes(routeData, colorBy, seasons) {
  const features = routeData.features;
  let colorOf = () => ROUTE_COLORS[0];
  let legend = [];

  if (colorBy === "trip") {
    const byId = {};
    [...features].sort(newestFirst).forEach((f, i) => {
      byId[f.properties.id] = ROUTE_COLORS[i % ROUTE_COLORS.length];
    });
    colorOf = (f) => byId[f.properties.id];
  } else if (colorBy === "season") {
    // ISO date strings compare correctly as plain strings.
    const seasonOf = (f) => seasons.find((s) => s.startDate <= f.properties.date && f.properties.date <= s.endDate);
    const present = [...new Set(features.map(seasonOf).filter(Boolean))]
      .sort((a, b) => a.startDate.localeCompare(b.startDate));
    const colorBySeason = {};
    present.forEach((s, i) => { colorBySeason[s.id] = ROUTE_COLORS[i % ROUTE_COLORS.length]; });
    colorOf = (f) => colorBySeason[seasonOf(f)?.id] ?? NO_SEASON_COLOR;
    legend = present.map((s) => ({
      label: s.label,
      color: colorBySeason[s.id],
      count: features.filter((f) => seasonOf(f) === s).length,
    }));
    const unmatched = features.filter((f) => !seasonOf(f)).length;
    if (unmatched > 0) legend.push({ label: "No season", color: NO_SEASON_COLOR, count: unmatched });
  }

  return {
    data: { ...routeData, features: features.map((f) => ({ ...f, properties: { ...f.properties, color: colorOf(f) } })) },
    legend,
  };
}

// A shared default: a fresh `[]` each render would change the memoized route data and rebuild
// the whole map on every hover.
const NO_SEASONS = [];

// Every [lon, lat] of a LineString or MultiLineString (one line per GPX segment), in order.
function routePoints(geometry) {
  const lines = geometry?.type === "MultiLineString" ? geometry.coordinates
    : geometry?.type === "LineString" ? [geometry.coordinates] : [];
  return lines.flatMap((line) => line ?? []).map((point) => point.slice(0, 2));
}

function boundsOf(points) {
  return points.reduce((b, p) => b.extend(p), new mapboxgl.LngLatBounds(points[0], points[0]));
}

const formatFeet = (feet) => `${Math.round(feet).toLocaleString('en-US')} ft`;

const idFilter = (id) => ['==', ['get', 'id'], id ?? -1];

/**
 * fitRoute: open framed on all the given routes instead of the default view.
 * colorBy: "season" (needs seasons) or "trip"; omit for a single color.
 */
export default function Map({routeData, fitRoute = false, colorBy, seasons = NO_SEASONS}) {
  const mapContainerRef = useRef();
  const mapRef = useRef();
  const [listVisible, setListVisible] = useState(false);
  const [selectedTripId, setSelectedTripId] = useState(null);
  const [hoveredTripId, setHoveredTripId] = useState(null);

  // Memoized so hover/selection re-renders don't rebuild the map.
  const { data, legend } = useMemo(
    () => colorRoutes(routeData, colorBy, seasons),
    [routeData, colorBy, seasons]
  );

  const sortedFeatures = [...data.features].sort(newestFirst);

  const setHover = (id) => {
    setHoveredTripId(id);
    if (mapRef.current?.getLayer('routes-hover')) {
      mapRef.current.setFilter('routes-hover', idFilter(id));
    }
  };

  const handleTripSelect = (feature) => {
    const id = feature.properties.id;
    setSelectedTripId(id);
    // A tap fires mouseenter but never mouseleave once the list closes, so clear the hover here.
    setHover(null);
    for (const layer of ['routes-selected-casing', 'routes-selected']) {
      if (mapRef.current?.getLayer(layer)) mapRef.current.setFilter(layer, idFilter(id));
    }

    // Close the list first, then fit once the map has grown back to full width. Fitting while
    // the list is open fails on phones: the map is too narrow for the padding, so it never moves.
    setListVisible(false);
    setTimeout(() => {
      const map = mapRef.current;
      const points = routePoints(feature.geometry);
      if (!map || points.length === 0) return;
      map.resize();
      const bounds = boundsOf(points);
      const { width, height } = map.getContainer().getBoundingClientRect();
      const padding = Math.min(60, Math.floor(Math.min(width, height) / 6));
      map.fitBounds(bounds, { padding, maxZoom: 14 });
    }, 0);
  };

  const toggleList = () => {
    setListVisible(v => !v);
    setTimeout(() => { if (mapRef.current) mapRef.current.resize(); }, 0);
  };

  useEffect(() => {
    // Without a token, new mapboxgl.Map throws and takes the whole page down with it.
    if (!MAPBOX_TOKEN) return;

    // Open already framed on the route, rather than starting at the default view and panning over.
    const routeCoords = fitRoute
      ? data.features.flatMap((feature) => routePoints(feature.geometry))
      : [];
    const initialView = routeCoords.length > 0
      ? {
          bounds: boundsOf(routeCoords),
          fitBoundsOptions: { padding: 40, maxZoom: 12 },
        }
      : { center: [-111.395, 45.35], zoom: 11.12 };

    mapRef.current = new mapboxgl.Map({
      container: mapContainerRef.current,
      style: 'mapbox://styles/mapbox/outdoors-v12',
      config: {
        basemap: {
          showPedestrianRoads: false,
          showPointOfInterestLabels: true,
          showTransitLabels: false,
          showAdminBoundaries: false,
          font: "Inter",
          showLandmarkIconLabels: true
        }
      },
      ...initialView,
      bearing: 0.00,
      pitch: 0.00,
      keyboard: false,
    });

    mapRef.current.addControl(new mapboxgl.NavigationControl());
    mapRef.current.addControl(new mapboxgl.GeolocateControl());
    mapRef.current.addControl(new mapboxgl.ScaleControl({unit: "imperial"}));

    mapRef.current.addControl(new mapboxgl.FullscreenControl(), "bottom-right");

    mapRef.current.addControl(new DimensionControl());
    mapRef.current.addControl(new StyleControl(), "bottom-left");

    const deltaDistance = 100;
    const deltaDegrees = 25;
    const deltaZoom = 0.5;
    const deltaPitch = 10;

    function easing(t) {
      return t * (2 - t);
    }

    mapRef.current.on('load', () => {
      // Satellite layer, starts off hidden
      mapRef.current.addLayer({
        id: 'satellite-base',
        type: 'raster',
        source: {
          type: 'raster',
          url: 'mapbox://mapbox.satellite',
          tileSize: 256,
        },
        layout: { visibility: 'none' },
      });

      mapRef.current.getCanvas().focus();
      mapRef.current
        .getCanvas()
        .parentNode.classList.remove('mapboxgl-interactive');

      // Add keyboard controls for the map
      mapRef.current.getCanvas().addEventListener(
        'keydown',
        (e) => {
          e.preventDefault();
          if (e.which === 38) {
            mapRef.current.panBy([0, -deltaDistance], {
              easing: easing
            });
          } else if (e.which === 40) {
            mapRef.current.panBy([0, deltaDistance], {
              easing: easing
            });
          } else if (e.which === 37) {
            mapRef.current.easeTo({
              bearing: mapRef.current.getBearing() - deltaDegrees,
              easing: easing
            });
          } else if (e.which === 39) {
            mapRef.current.easeTo({
              bearing: mapRef.current.getBearing() + deltaDegrees,
              easing: easing
            });
          } else if (e.which === 90) { // z key
            mapRef.current.easeTo({
              zoom: mapRef.current.getZoom() + deltaZoom,
              easing: easing
            });
          } else if (e.which === 88) { // x key
            mapRef.current.easeTo({
              zoom: mapRef.current.getZoom() - deltaZoom,
              easing: easing
            });
          }else if (e.which === 65) { // a key
            mapRef.current.easeTo({
              pitch: mapRef.current.getPitch() + deltaPitch,
              easing: easing
            });
          } else if (e.which === 83) { // s key
            mapRef.current.easeTo({
              pitch: mapRef.current.getPitch() - deltaPitch,
              easing: easing
            });
          }
        },
        true
      );

      // Add 3D topography
      mapRef.current.addSource('mapbox-dem', {
        'type': 'raster-dem',
        'url': 'mapbox://mapbox.mapbox-terrain-dem-v1',
        'tileSize': 512,
        'maxzoom': 14
      });

      // Set 3D topography
      mapRef.current.setTerrain({'source': 'mapbox-dem', 'exaggeration': 1.5});

      // Add route data source
      mapRef.current.addSource('routes',{
        type: 'geojson',
        generateId: true,
        data
      });

      const lineLayout = { 'line-join': 'round', 'line-cap': 'round' };

      // Base route layer, each route in its own color
      mapRef.current.addLayer({
        id: 'routes',
        type: 'line',
        source: 'routes',
        layout: lineLayout,
        paint: {
          'line-color': ['get', 'color'],
          'line-width': 3,
        }
      });

      // Hovered route: drawn thicker (initially matches nothing)
      mapRef.current.addLayer({
        id: 'routes-hover',
        type: 'line',
        source: 'routes',
        layout: lineLayout,
        paint: {
          'line-color': ['get', 'color'],
          'line-width': 6,
        },
        filter: idFilter(null),
      });

      // Selected route: thick, with a white outline so it stands out from the others
      mapRef.current.addLayer({
        id: 'routes-selected-casing',
        type: 'line',
        source: 'routes',
        layout: lineLayout,
        paint: {
          'line-color': '#ffffff',
          'line-width': 10,
        },
        filter: idFilter(null),
      });
      mapRef.current.addLayer({
        id: 'routes-selected',
        type: 'line',
        source: 'routes',
        layout: lineLayout,
        paint: {
          'line-color': ['get', 'color'],
          'line-width': 6,
        },
        filter: idFilter(null),
      });

      data.features.forEach(feature => {
        const start = routePoints(feature.geometry)[0];
        if (!start) {
          return;
        }

        const marker = new mapboxgl.Marker({ color: feature.properties.color })
          .setLngLat(start)
          .addTo(mapRef.current);

        marker.getElement().addEventListener('click', () => {
          mapRef.current.flyTo({
            center: start,
            zoom: 12,
            essential: true
          });
        });
      });
    });

    // Add interaction to display route info on click
    mapRef.current.addInteraction('routes-click-interaction', {
      type: 'click',
      target: { layerId: 'routes' },
      handler: (e) => {
        const description = `
        <div class="w-full h-full bg-background">
        <strong class="w-full place-self-center self-center">${e.feature.properties.title}</strong>
        <hr>
        <div class="flex">
          <p class="pr-2">${e.feature.properties.locationName}</p>
          <p class="pl-2 bg-background">${e.feature.properties.date}</p>
        </div>
        ${Number.isFinite(e.feature.properties.distance) ? `<p>${e.feature.properties.distance.toFixed(1)} miles</p>` : ""}
        ${Number.isFinite(e.feature.properties.descent) ? `<p>↑ ${formatFeet(e.feature.properties.climb)} climb · ↓ ${formatFeet(e.feature.properties.descent)} descent</p>` : ""}
        <a href="/trips/${Number(e.feature.properties.id)}" class="hover:underline"><strong>View Post</strong></a>
        </div>
        `;

        new mapboxgl.Popup()
          .setLngLat(e.lngLat)
          .setHTML(description)
          .addTo(mapRef.current);
      }
    });

    // Hovering a route: pointer cursor, thicker line, and highlight it in the trip list.
    mapRef.current.addInteraction('routes-mouseenter-interaction', {
      type: 'mouseenter',
      target: { layerId: 'routes' },
      handler: (e) => {
        mapRef.current.getCanvas().style.cursor = 'pointer';
        const id = e.feature.properties.id;
        mapRef.current.setFilter('routes-hover', idFilter(id));
        setHoveredTripId(id);
      }
    });

    mapRef.current.addInteraction('routes-mouseleave-interaction', {
      type: 'mouseleave',
      target: { layerId: 'routes' },
      handler: () => {
        mapRef.current.getCanvas().style.cursor = '';
        mapRef.current.setFilter('routes-hover', idFilter(null));
        setHoveredTripId(null);
      }
    });

    return () => mapRef.current.remove();
  }, [data, fitRoute]);

  if (!MAPBOX_TOKEN) {
    return (
      <div className="flex h-[600px] items-center justify-center bg-gray-100 text-gray-600">
        Map unavailable
      </div>
    );
  }

  return (
    <>
    <div className="flex h-[600px]">
      {listVisible && (
        <div className="w-52 flex-shrink-0 flex flex-col bg-background border-r border-gray-200 overflow-hidden">
          <div className="flex items-center justify-between px-3 py-2 border-b border-gray-200">
            <span className="font-semibold text-sm">Trips</span>
            <button onClick={toggleList} className="text-xs text-gray-500 hover:text-gray-800">Hide ✕</button>
          </div>
          <ul className="overflow-y-auto flex-1">
            {sortedFeatures.map(feature => {
              const id = feature.properties.id;
              const isSelected = selectedTripId === id;
              const isHovered = hoveredTripId === id;
              return (
                <li key={id}>
                  <button
                    onClick={() => handleTripSelect(feature)}
                    onMouseEnter={() => setHover(id)}
                    onMouseLeave={() => setHover(null)}
                    onFocus={() => setHover(id)}
                    onBlur={() => setHover(null)}
                    className={`w-full text-left px-3 py-2 text-sm border-b border-gray-100 hover:bg-gray-50 ${isSelected ? 'bg-orange-50 border-l-2 border-l-orange-400' : isHovered ? 'bg-gray-50' : ''}`}
                  >
                    <div className="flex items-center gap-2 font-medium">
                      <span aria-hidden="true" className="size-2.5 shrink-0 rounded-full" style={{ backgroundColor: feature.properties.color }} />
                      <span className="truncate">{feature.properties.title}</span>
                    </div>
                    <div className="text-gray-500 text-xs">{formatDate(feature.properties.date)}</div>
                  </button>
                </li>
              );
            })}
          </ul>
        </div>
      )}
      <div className="relative flex-1 h-full">
        {!listVisible && (
          <button
            onClick={toggleList}
            className="absolute top-2 left-2 z-10 bg-white rounded shadow px-2 py-1 text-xs font-medium hover:bg-gray-50"
          >
            ≡ Trips
          </button>
        )}
        <div ref={mapContainerRef} className="map-container w-full h-full" />
      </div>
    </div>
    {legend.length > 0 && (
      <ul aria-label="Route colors by season" className="flex flex-wrap gap-x-5 gap-y-1 px-4 py-2 text-sm">
        {legend.map(({ label, color, count }) => (
          <li key={label} className="flex items-center gap-2">
            <span aria-hidden="true" className="h-1 w-5 rounded-full" style={{ backgroundColor: color }} />
            {label} <span className="text-gray-500">({count} {count === 1 ? "trip" : "trips"})</span>
          </li>
        ))}
      </ul>
    )}
    </>
  );
}
