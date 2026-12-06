-- Prefer healthy Overpass mirror while keeping automatic fallback in MapExtractionService
UPDATE base_tile_sources
SET url_template = 'https://overpass.openstreetmap.fr/api/interpreter'
WHERE code = 'osm-overpass';
