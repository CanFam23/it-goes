"use client";

import React, { useEffect, useRef, useState } from 'react';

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

export default function Map({routeData, fitRoute = false}) {
  const mapContainerRef = useRef();
  const mapRef = useRef();
  const [listVisible, setListVisible] = useState(false);
  const [selectedTripId, setSelectedTripId] = useState(null);

  const sortedFeatures = [...routeData.features].sort((a, b) =>
    new Date(b.properties.date) - new Date(a.properties.date)
  );

  const handleTripSelect = (feature) => {
    const id = feature.properties.id;
    setSelectedTripId(id);
    if (mapRef.current && feature.geometry.coordinates.length > 0) {
      const coords = feature.geometry.coordinates.map(c => c.slice(0, 2));
      const bounds = coords.reduce(
        (b, c) => b.extend(c),
        new mapboxgl.LngLatBounds(coords[0], coords[0])
      );
      mapRef.current.fitBounds(bounds, { padding: 60, maxZoom: 14 });
    }
    if (mapRef.current && mapRef.current.getLayer('routes-selected')) {
      mapRef.current.setFilter('routes-selected', ['==', ['get', 'id'], id]);
    }
  };

  const toggleList = () => {
    setListVisible(v => !v);
    setTimeout(() => { if (mapRef.current) mapRef.current.resize(); }, 0);
  };

  useEffect(() => {
    // Without a token, new mapboxgl.Map throws and takes the whole page down with it.
    if (!MAPBOX_TOKEN) return;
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
      center: [-111.395, 45.35],
      zoom: 11.12,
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
      if (fitRoute) {
        const bounds = new mapboxgl.LngLatBounds();
        routeData.features[0].geometry.coordinates.forEach((point) => bounds.extend(point.slice(0, 2)));
        mapRef.current.fitBounds(bounds, { padding: 40, maxZoom: 12 });
      }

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
        data:routeData
      });

      // Base route layer
      mapRef.current.addLayer({
        id: 'routes',
        type: 'line',
        source: 'routes',
        paint: {
          'line-color': "#ff0000",
          'line-width': 2,
        }
      });

      // Highlight layer for selected route (initially matches nothing)
      mapRef.current.addLayer({
        id: 'routes-selected',
        type: 'line',
        source: 'routes',
        paint: {
          'line-color': "#ff6600",
          'line-width': 4,
        },
        filter: ['==', ['get', 'id'], -1],
      });

      routeData.features.forEach(feature => {
        if (!feature.geometry.coordinates || feature.geometry.coordinates.length === 0) {
          return;
        }

        const marker = new mapboxgl.Marker()
          .setLngLat(feature.geometry.coordinates[0].slice(0,2))
          .addTo(mapRef.current);

        marker.getElement().addEventListener('click', () => {
          mapRef.current.flyTo({
            center: feature.geometry.coordinates[0].slice(0,2),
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
        ${Number.isFinite(e.feature.properties.distance) ? `<p>${e.feature.properties.distance.toFixed(2)} miles</p>` : ""}
        ${Number.isFinite(e.feature.properties.elevation) ? `<p>${e.feature.properties.elevation.toFixed(2)} ft elevation gain</p>` : ""}
        <a href="/trips/${Number(e.feature.properties.id)}" class="hover:underline"><strong>View Post</strong></a>
        </div>
        `;

        new mapboxgl.Popup()
          .setLngLat(e.lngLat)
          .setHTML(description)
          .addTo(mapRef.current);
      }
    });

    // Change the cursor to a pointer when the mouse is over a POI.
    mapRef.current.addInteraction('routes-mouseenter-interaction', {
      type: 'mouseenter',
      target: { layerId: 'routes' },
      handler: () => {
        mapRef.current.getCanvas().style.cursor = 'pointer';
      }
    });

    // Change the cursor back to a pointer when it stops hovering over a POI.
    mapRef.current.addInteraction('routes-mouseleave-interaction', {
      type: 'mouseleave',
      target: { layerId: 'routes' },
      handler: () => {
        mapRef.current.getCanvas().style.cursor = '';
      }
    });

    return () => mapRef.current.remove();
  }, [routeData, fitRoute]);

  if (!MAPBOX_TOKEN) {
    return (
      <div className="flex h-[600px] items-center justify-center bg-gray-100 text-gray-600">
        Map unavailable
      </div>
    );
  }

  return (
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
              return (
                <li key={id}>
                  <button
                    onClick={() => handleTripSelect(feature)}
                    className={`w-full text-left px-3 py-2 text-sm border-b border-gray-100 hover:bg-gray-50 ${isSelected ? 'bg-orange-50 border-l-2 border-l-orange-400' : ''}`}
                  >
                    <div className="font-medium truncate">{feature.properties.title}</div>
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
  );
}
