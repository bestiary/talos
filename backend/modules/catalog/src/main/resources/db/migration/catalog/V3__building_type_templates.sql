-- Building archetypes for OSM import & 3D rendering.
-- Each template can later be bound to a custom .glb (default_asset_id) in Catalog Studio:
-- every OSM building matched to that template then uses the model automatically.

-- Residential template now covers multi-storey housing only; private houses get their own template.
UPDATE map_object_templates
SET name = 'Багатоквартирна / житлова будівля',
    description = 'Багатоповерхова або панельна житлова забудова (блокує LOS, укриття для піхоти)',
    physics_jsonb = jsonb_set(
        jsonb_set(physics_jsonb, '{osmMatchTags}',
            '["building=residential","building=apartments","building=dormitory","building=hotel"]'::jsonb),
        '{heightM}', '15.0'::jsonb),
    updated_at = NOW()
WHERE id = '36000000-0000-4000-8000-000000000001';

INSERT INTO map_object_templates (
    id, code, name, description, category, sidc_20, vector_style_jsonb,
    default_asset_id, default_material_id, physics_jsonb, tags_jsonb, created_by
) VALUES
(
    '36000000-0000-4000-8000-000000000013', 'MAPOBJ-BLDG-HOUSE', 'Приватний будинок',
    'Одно-двоповерховий садибний будинок (сільська та приміська забудова, схил даху залежить від OSM-тегів)',
    'BUILDING', NULL, '{"fillColor":"#6a6258","strokeColor":"#3b362f","opacity":0.85}'::jsonb,
    NULL, NULL,
    '{"heightM":6.0,"widthM":9.0,"lengthM":12.0,"blocksLos":true,"losOpacity":1.0,"passability":"IMPASSABLE","coverLevel":0.6,"protectionRhaMm":30.0,"maxHp":260.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":6,"osmMatchTags":["building=house","building=detached","building=semidetached_house","building=bungalow","building=terrace","building=farm","building=yes"]}'::jsonb,
    '["будівля","будинок","село","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000014', 'MAPOBJ-BLDG-OUTBUILDING', 'Господарська споруда / Гараж',
    'Сарай, гараж, стодола, літня кухня або інша мала господарська будівля',
    'BUILDING', NULL, '{"fillColor":"#605a50","strokeColor":"#37332c","opacity":0.80}'::jsonb,
    NULL, NULL,
    '{"heightM":3.2,"widthM":4.0,"lengthM":6.0,"blocksLos":true,"losOpacity":0.9,"passability":"IMPASSABLE","coverLevel":0.35,"protectionRhaMm":10.0,"maxHp":90.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":2,"osmMatchTags":["building=shed","building=garage","building=garages","building=barn","building=farm_auxiliary","building=cabin","building=hut","building=roof","building=carport","building=greenhouse","building=service","building=stable","building=cowshed"]}'::jsonb,
    '["сарай","гараж","господарська","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000015', 'MAPOBJ-BLDG-PUBLIC', 'Громадська / адміністративна будівля',
    'Школа, церква, лікарня, магазин, офіс або адміністративна будівля',
    'BUILDING', NULL, '{"fillColor":"#68645e","strokeColor":"#3a3733","opacity":0.85}'::jsonb,
    NULL, NULL,
    '{"heightM":9.0,"widthM":16.0,"lengthM":24.0,"blocksLos":true,"losOpacity":1.0,"passability":"IMPASSABLE","coverLevel":0.7,"protectionRhaMm":40.0,"maxHp":420.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":20,"osmMatchTags":["building=church","building=chapel","building=cathedral","building=school","building=kindergarten","building=university","building=hospital","building=public","building=civic","building=government","building=commercial","building=retail","building=office","building=supermarket","building=train_station","building=religious"]}'::jsonb,
    '["школа","церква","громадська","адміністрація","OSM"]'::jsonb, 'system'
);

UPDATE map_object_templates
SET physics_jsonb = jsonb_set(physics_jsonb, '{osmMatchTags}',
        '["building=industrial","building=warehouse","building=factory","building=manufacture","building=hangar"]'::jsonb),
    updated_at = NOW()
WHERE id = '36000000-0000-4000-8000-000000000002';
