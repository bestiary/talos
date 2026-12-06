-- Seed default configurable basemap, RGB-DEM, and OSM Overpass sources

INSERT INTO base_tile_sources (
    id, code, name, kind, category, url_template, attribution, min_zoom, max_zoom, enabled, is_default
) VALUES
(
    '40000000-0000-4000-8000-000000000001',
    'esri-satellite',
    'Супутник (ESRI World Imagery)',
    'RASTER_XYZ',
    'SATELLITE',
    'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
    'Tiles © Esri — Source: Esri, Maxar, Earthstar Geographics',
    0, 18, TRUE, TRUE
),
(
    '40000000-0000-4000-8000-000000000002',
    'opentopomap',
    'Топографічна карта (OpenTopoMap)',
    'RASTER_XYZ',
    'TOPO',
    'https://tile.opentopomap.org/{z}/{x}/{y}.png',
    'Map data: © OpenStreetMap contributors, SRTM | Style: © OpenTopoMap',
    0, 17, TRUE, FALSE
),
(
    '40000000-0000-4000-8000-000000000003',
    'osm-standard',
    'Дорожня карта (OSM Standard)',
    'RASTER_XYZ',
    'OSM',
    'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
    '© OpenStreetMap contributors',
    0, 19, TRUE, FALSE
),
(
    '40000000-0000-4000-8000-000000000004',
    'carto-dark-gray',
    'Сіра тактична (CartoDB Dark)',
    'RASTER_XYZ',
    'TACTICAL_GRAY',
    'https://basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png',
    '© OpenStreetMap contributors © CARTO',
    0, 19, TRUE, FALSE
),
(
    '40000000-0000-4000-8000-000000000005',
    'aws-terrarium-dem',
    'Рельєф висот (AWS Terrarium RGB-DEM)',
    'DEM_TERRARIUM',
    'DEM',
    'https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png',
    'Elevation tiles © Mapzen / AWS Terrain',
    0, 15, TRUE, TRUE
),
(
    '40000000-0000-4000-8000-000000000006',
    'osm-overpass',
    'Об''єкти місцевості (OSM Overpass API)',
    'OVERPASS_API',
    'OSM_OVERPASS',
    'https://overpass-api.de/api/interpreter',
    '© OpenStreetMap contributors',
    0, 18, TRUE, TRUE
);
