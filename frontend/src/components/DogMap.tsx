"use client";

import { useEffect, useRef } from "react";
import "leaflet/dist/leaflet.css";
import type { LayerGroup, Map as LeafletMap } from "leaflet";

const DEFAULT_TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
const OSM_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> contributors';

export type DogMapPoint = {
  lat: number;
  lon: number;
};

export type DogMapPlace = {
  id: string;
  name: string;
  address?: string;
  lat: number;
  lon: number;
};

export type DogMapLostPet = {
  id: string;
  reportType: "LOST" | "FOUND";
  petName: string | null;
  approximateArea: string;
  lat: number;
  lon: number;
};

type DogMapProps = {
  center: DogMapPoint | null;
  anchor: DogMapPoint | null;
  results: DogMapPlace[];
  lostPets?: DogMapLostPet[];
};

function configuredTileUrl(): string {
  const value = process.env.NEXT_PUBLIC_MAP_TILE_URL;
  if (value === undefined) return DEFAULT_TILE_URL;
  return value.trim();
}

function tooltipElement(text: string): HTMLElement {
  const span = document.createElement("span");
  span.textContent = text;
  return span;
}

export function DogMap({ center, anchor, results, lostPets = [] }: DogMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const centerLat = center?.lat ?? null;
  const centerLon = center?.lon ?? null;
  const anchorLat = anchor?.lat ?? null;
  const anchorLon = anchor?.lon ?? null;
  const propsRef = useRef({ centerLat, centerLon, anchorLat, anchorLon, results, lostPets });
  const syncRef = useRef<(() => void) | null>(null);

  useEffect(() => {
    let disposed = false;
    let map: LeafletMap | null = null;
    let resultLayer: LayerGroup | null = null;
    let anchorLayer: LayerGroup | null = null;
    let lostPetLayer: LayerGroup | null = null;

    void (async () => {
      const L = (await import("leaflet")).default;
      if (disposed || !containerRef.current) return;

      map = L.map(containerRef.current, {
        zoomControl: true,
        scrollWheelZoom: false,
        attributionControl: true,
      });
      map.attributionControl.setPrefix(false);
      map.attributionControl.addAttribution(OSM_ATTRIBUTION);

      const tileUrl = configuredTileUrl();
      if (tileUrl) {
        L.tileLayer(tileUrl, { maxZoom: 19, minZoom: 3 }).addTo(map);
      }

      resultLayer = L.layerGroup().addTo(map);
      anchorLayer = L.layerGroup().addTo(map);
      lostPetLayer = L.layerGroup().addTo(map);
      const activeMap = map;
      const activeResults = resultLayer;
      const activeAnchor = anchorLayer;
      const activeLostPets = lostPetLayer;

      const sync = () => {
        activeResults.clearLayers();
        activeAnchor.clearLayers();
        activeLostPets.clearLayers();
        const current = propsRef.current;
        const bounds: Array<[number, number]> = [];

        if (current.anchorLat !== null && current.anchorLon !== null) {
          const marker = L.circleMarker([current.anchorLat, current.anchorLon], {
            radius: 10,
            color: "#166b5b",
            weight: 3,
            fillColor: "#166b5b",
            fillOpacity: 0.9,
          });
          marker.bindTooltip(tooltipElement("Точка поиска"), { direction: "top" });
          marker.addTo(activeAnchor);
          bounds.push([current.anchorLat, current.anchorLon]);
        }

        for (const place of current.results) {
          const marker = L.circleMarker([place.lat, place.lon], {
            radius: 8,
            color: "#1f2937",
            weight: 2,
            fillColor: "#f59e0b",
            fillOpacity: 0.95,
          });
          const popup = document.createElement("div");
          const link = document.createElement("a");
          link.href = `/places/${encodeURIComponent(place.id)}`;
          link.textContent = place.name;
          popup.appendChild(link);
          if (place.address) {
            const address = document.createElement("div");
            address.textContent = place.address;
            popup.appendChild(address);
          }
          marker.bindPopup(popup);
          marker.bindTooltip(tooltipElement(place.name), { direction: "top" });
          marker.addTo(activeResults);
          bounds.push([place.lat, place.lon]);
        }

        for (const report of current.lostPets) {
          const marker = L.circleMarker([report.lat, report.lon], {
            radius: 9,
            color: "#7f1d1d",
            weight: 2,
            fillColor: report.reportType === "LOST" ? "#dc2626" : "#0f766e",
            fillOpacity: 0.9,
          });
          const popup = document.createElement("div");
          const link = document.createElement("a");
          link.href = "/lost-pets";
          const kind = report.reportType === "LOST" ? "Пропала собака" : "Найдена собака";
          link.textContent = `${kind}${report.petName ? `: ${report.petName}` : ""}`;
          popup.appendChild(link);
          const area = document.createElement("div");
          area.textContent = report.approximateArea;
          popup.appendChild(area);
          marker.bindPopup(popup);
          marker.bindTooltip(tooltipElement(link.textContent), { direction: "top" });
          marker.addTo(activeLostPets);
          bounds.push([report.lat, report.lon]);
        }

        if (bounds.length >= 2) {
          activeMap.fitBounds(L.latLngBounds(bounds), {
            padding: [32, 32],
            maxZoom: 15,
            animate: false,
          });
        } else if (bounds.length === 1) {
          activeMap.setView(bounds[0], 14, { animate: false });
        } else if (current.centerLat !== null && current.centerLon !== null) {
          activeMap.setView([current.centerLat, current.centerLon], 12, { animate: false });
        }
        activeMap.invalidateSize({ animate: false });
      };

      syncRef.current = sync;
      sync();
    })();

    return () => {
      disposed = true;
      syncRef.current = null;
      map?.stop();
      map?.remove();
    };
  }, []);

  useEffect(() => {
    propsRef.current = { centerLat, centerLon, anchorLat, anchorLon, results, lostPets };
    syncRef.current?.();
  }, [centerLat, centerLon, anchorLat, anchorLon, results, lostPets]);

  return (
    <div
      ref={containerRef}
      className="dog-map"
      role="region"
      aria-label="Карта OpenStreetMap: точка поиска и найденные места"
    />
  );
}
