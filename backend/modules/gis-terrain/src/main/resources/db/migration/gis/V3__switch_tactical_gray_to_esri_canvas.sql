-- Switch default Tactical Gray basemap from CartoDB (now API-key watermarked) to free Esri World Dark Gray Base
UPDATE base_tile_sources
SET url_template = 'https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}',
    attribution = 'Tiles © Esri — Esri Dark Gray Canvas',
    max_zoom = 16
WHERE code = 'carto-dark-gray';
