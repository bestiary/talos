-- Seed TALOS Phase 3 Starter Tactical & Border Operations Catalog
-- Counts: 13 ammo, 12 weapons, 9 sensors, 5 comms, 4 ew, 15 unit templates, 12 map object templates

-- ==================== 1. AMMO DEFS (13) ====================
INSERT INTO ammo_defs (
    id, code, name, description, caliber_mm, ammo_type, muzzle_velocity_ms, weight_kg,
    penetration_curve_jsonb, blast_radius_m, frag_radius_m, smoke_duration_sec, smoke_radius_m,
    damage_hp, non_lethal, tags_jsonb
) VALUES
(
    '30000000-0000-4000-8000-000000000001', 'AMMO-545-PS', '5.45×39мм ПС / БС',
    'Штатний проміжний патрон для штурмових гвинтівок', 5.45, 'SMALL_ARMS', 890, 0.011,
    '[{"distanceM":100,"rhaMm":12},{"distanceM":300,"rhaMm":8},{"distanceM":500,"rhaMm":4}]'::jsonb,
    0, 0, 0, 0, 14, FALSE, '["стрілецька","5.45","піхота"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000002', 'AMMO-762-54R', '7.62×54R ЛПС / Б-32',
    'Гвинтівково-кулеметний патрон (ПКМ, СВД)', 7.62, 'SMALL_ARMS', 830, 0.022,
    '[{"distanceM":100,"rhaMm":18},{"distanceM":500,"rhaMm":12},{"distanceM":1000,"rhaMm":6}]'::jsonb,
    0, 0, 0, 0, 24, FALSE, '["кулемет","снайпер","7.62"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000003', 'AMMO-30-AP', '30×165мм БТ (3УБР6/8)',
    'Бронебійно-трасуючий снаряд автогармати БМП/БТР', 30.0, 'APFSDS', 970, 0.40,
    '[{"distanceM":500,"rhaMm":55},{"distanceM":1000,"rhaMm":42},{"distanceM":1500,"rhaMm":32},{"distanceM":2000,"rhaMm":22}]'::jsonb,
    0.5, 2.0, 0, 0, 65, FALSE, '["30мм","БТ","автогармата"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000004', 'AMMO-30-HE', '30×165мм ОФЗ (3УОФ8)',
    'Осколково-фугасно-запалювальний снаряд автогармати', 30.0, 'HE', 960, 0.39,
    '[{"distanceM":500,"rhaMm":10},{"distanceM":1500,"rhaMm":8}]'::jsonb,
    3.5, 14.0, 0, 0, 55, FALSE, '["30мм","ОФ","автогармата"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000005', 'AMMO-125-APFSDS', '125мм БОПС (3БМ42 «Манго»)',
    'Бронебійний підкаліберний оперений снаряд для танкової гармати', 125.0, 'APFSDS', 1700, 20.4,
    '[{"distanceM":500,"rhaMm":520},{"distanceM":1000,"rhaMm":490},{"distanceM":2000,"rhaMm":450},{"distanceM":3000,"rhaMm":400}]'::jsonb,
    1.0, 3.0, 0, 0, 280, FALSE, '["125мм","БОПС","танк"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000006', 'AMMO-125-HEAT', '125мм Кумулятивний (3БК18М)',
    'Кумулятивний бронебійний танковий снаряд', 125.0, 'HEAT', 905, 19.0,
    '[{"distanceM":500,"rhaMm":550},{"distanceM":2000,"rhaMm":550},{"distanceM":3500,"rhaMm":550}]'::jsonb,
    3.0, 12.0, 0, 0, 250, FALSE, '["125мм","кумулятивний","танк"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000007', 'AMMO-125-HE', '125мм ОФС (3ОФ26)',
    'Осколково-фугасний танковий снаряд проти піхоти та укріплень', 125.0, 'HE', 850, 23.0,
    '[{"distanceM":500,"rhaMm":25},{"distanceM":3000,"rhaMm":25}]'::jsonb,
    9.0, 38.0, 0, 0, 210, FALSE, '["125мм","ОФ","танк"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000008', 'AMMO-ATGM-130', 'ПТКР 130мм тандемна (РК-2С)',
    'Протитанкова керована ракета з тандемною кумулятивною БЧ', 130.0, 'HEAT', 240, 29.5,
    '[{"distanceM":500,"rhaMm":800},{"distanceM":2500,"rhaMm":800},{"distanceM":5000,"rhaMm":800}]'::jsonb,
    4.0, 15.0, 0, 0, 320, FALSE, '["ПТКР","тандемна","Стугна"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000009', 'AMMO-120-HE', '120мм ОФ мінометна міна',
    'Осколково-фугасна міна для 120мм міномета', 120.0, 'HE', 325, 16.0,
    '[{"distanceM":500,"rhaMm":20},{"distanceM":6000,"rhaMm":20}]'::jsonb,
    11.0, 45.0, 0, 0, 220, FALSE, '["120мм","міномет","ОФ"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000010', 'AMMO-120-SMOKE', '120мм Димова міна',
    'Димова міна для постановки маскувальної завіси (блокує оптичний LOS)', 120.0, 'SMOKE', 320, 16.2,
    '[]'::jsonb,
    2.0, 5.0, 120.0, 45.0, 15, FALSE, '["120мм","дим","завіса"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000011', 'AMMO-155-HE', '155мм ОФ снаряд (M795 / L15)',
    'Осколково-фугасний артилерійський снаряд стандарту НАТО 155мм', 155.0, 'HE', 827, 46.7,
    '[{"distanceM":1000,"rhaMm":35},{"distanceM":24000,"rhaMm":35}]'::jsonb,
    16.0, 68.0, 0, 0, 360, FALSE, '["155мм","артилерія","НАТО","ОФ"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000012', 'AMMO-FPV-PG7', 'FPV БЧ ПГ-7В / ВОГ-25',
    'Кумулятивно-осколкова бойова частина для FPV-дронів та скидів БПЛА', 85.0, 'HEAT', 45, 1.8,
    '[{"distanceM":50,"rhaMm":350},{"distanceM":5000,"rhaMm":350}]'::jsonb,
    4.5, 18.0, 0, 0, 240, FALSE, '["FPV","ПГ-7","ВОГ","БПЛА"]'::jsonb
),
(
    '30000000-0000-4000-8000-000000000013', 'AMMO-NONLETHAL-STOP', 'Нелетальний спецзасіб зупинки / затримання',
    'Засіб примусової зупинки транспорту, світлошумові та спецзасоби затримання', 40.0, 'NON_LETHAL', 80, 0.5,
    '[]'::jsonb,
    3.0, 8.0, 0, 0, 5, TRUE, '["нелетальний","ДПСУ","КПП","затримання"]'::jsonb
);

-- ==================== 2. WEAPON DEFS (12) ====================
INSERT INTO weapon_defs (
    id, code, name, description, category, guidance_type, compatible_ammo_ids_jsonb,
    min_range_m, effective_range_m, max_range_m, rate_of_fire_rpm, burst_size,
    reload_time_sec, cep_m, stabilized, indirect_fire, projectile_flight_speed_ms, tags_jsonb
) VALUES
(
    '31000000-0000-4000-8000-000000000001', 'WPN-AK74-M4', 'Автомат АК-74 / M4A1',
    'Індивідуальна штурмова гвинтівка піхоти та прикордонних нарядів', 'SMALL_ARMS', 'MANUAL',
    '["30000000-0000-4000-8000-000000000001"]'::jsonb,
    0, 350, 600, 600, 3, 2.5, 0.8, FALSE, FALSE, 890, '["стрілецька","піхота"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000002', 'WPN-PKM-762', 'Кулемет ПКМ 7.62мм',
    'Єдиний або спарений кулемет підтримки піхоти та бронетехніки', 'MACHINE_GUN', 'MANUAL',
    '["30000000-0000-4000-8000-000000000002"]'::jsonb,
    0, 800, 1500, 650, 8, 6.0, 1.5, FALSE, FALSE, 825, '["кулемет","7.62"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000003', 'WPN-2A42-30', '30мм Автогармата 2А42 / ЗТМ-1',
    'Стабілізована автоматична гармата БМП-2 та БТР-4', 'AUTOCANNON', 'OPTICAL',
    '["30000000-0000-4000-8000-000000000003","30000000-0000-4000-8000-000000000004"]'::jsonb,
    20, 1800, 3500, 300, 5, 12.0, 2.2, TRUE, FALSE, 965, '["30мм","БМП","автогармата"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000004', 'WPN-2A46-125', '125мм Танкова гармата 2А46М',
    'Гладкоствольна стабілізована гармата ОБТ з автоматом заряджання', 'TANK_GUN', 'LASER',
    '["30000000-0000-4000-8000-000000000005","30000000-0000-4000-8000-000000000006","30000000-0000-4000-8000-000000000007"]'::jsonb,
    50, 2800, 4500, 8, 1, 7.5, 1.2, TRUE, FALSE, 1400, '["125мм","танк","гармата"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000005', 'WPN-STUGNA-P', 'ПТРК «Стугна-П» (130мм)',
    'Переносний або возимий протитанковий ракетний комплекс із лазерним наведенням', 'ATGM', 'LASER',
    '["30000000-0000-4000-8000-000000000008"]'::jsonb,
    100, 4000, 5000, 2, 1, 25.0, 0.6, FALSE, FALSE, 240, '["ПТРК","протитанкова","Стугна"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000006', 'WPN-MANPADS', 'ПЗРК «Ігла» / FIM-92 Stinger',
    'Переносний зенітний ракетний комплекс з інфрачервоною ГСН проти БПЛА та авіації', 'MANPADS_SAM', 'IR',
    '["30000000-0000-4000-8000-000000000008"]'::jsonb,
    400, 3800, 5200, 2, 1, 20.0, 1.5, FALSE, FALSE, 600, '["ППО","ПЗРК","ІЧ"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000007', 'WPN-MORTAR-120', '120мм Міномет МП-120 / 2С12',
    'Батальйонний міномет закритих вогневих позицій (ОФ та димові міни)', 'MORTAR', 'BALLISTIC',
    '["30000000-0000-4000-8000-000000000009","30000000-0000-4000-8000-000000000010"]'::jsonb,
    450, 5500, 7100, 12, 3, 5.0, 18.0, FALSE, TRUE, 240, '["120мм","міномет","навісний"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000008', 'WPN-HOWITZER-155', '155мм Гаубиця САУ (2С22 «Богдана» / M109)',
    'Самохідна артилерійська гаубиця 155мм стандарту НАТО', 'HOWITZER_MLRS', 'BALLISTIC',
    '["30000000-0000-4000-8000-000000000011"]'::jsonb,
    2500, 22000, 35000, 6, 3, 10.0, 22.0, FALSE, TRUE, 580, '["155мм","САУ","артилерія"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000009', 'WPN-FPV-KAMIKAZE', 'Ударний FPV-дрон камікадзе',
    'Одноразовий високоточний ударний FPV-дрон з кумулятивною БЧ', 'FPV_LOITERING', 'FPV',
    '["30000000-0000-4000-8000-000000000012"]'::jsonb,
    50, 6000, 10000, 1, 1, 60.0, 0.5, TRUE, TRUE, 35, '["FPV","камікадзе","дрон"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000010', 'WPN-UAV-DROP', 'Система скиду ВОГ із БПЛА',
    'Скид боєприпасів із мультироторного розвідувально-ударного БПЛА', 'AERIAL_DROP', 'OPTICAL',
    '["30000000-0000-4000-8000-000000000012"]'::jsonb,
    10, 2500, 4000, 4, 1, 15.0, 3.0, TRUE, TRUE, 25, '["БПЛА","скид","ВОГ"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000011', 'WPN-SNIPER-762', 'Снайперська гвинтівка 7.62мм (UAR-10 / СВД)',
    'Високоточна піхотна марксманська / снайперська гвинтівка', 'SMALL_ARMS', 'OPTICAL',
    '["30000000-0000-4000-8000-000000000002"]'::jsonb,
    20, 800, 1200, 20, 1, 3.0, 0.3, FALSE, FALSE, 840, '["снайпер","7.62","високоточна"]'::jsonb
),
(
    '31000000-0000-4000-8000-000000000012', 'WPN-NONLETHAL-BORDER', 'Комплект примусової зупинки / затримання',
    'Нелетальні засоби блокування, зупинки ТЗ та затримання порушників кордону', 'NON_LETHAL', 'MANUAL',
    '["30000000-0000-4000-8000-000000000013"]'::jsonb,
    0, 35, 60, 10, 1, 5.0, 1.0, FALSE, FALSE, 60, '["нелетальний","ДПСУ","КПП","затримання"]'::jsonb
);

-- ==================== 3. SENSOR DEFS (9) ====================
INSERT INTO sensor_defs (
    id, code, name, description, sensor_type, detection_range_m, recognition_range_m,
    identification_range_m, fov_deg, night_effectiveness, foliage_penetration,
    smoke_weather_penetration, detects_footprints, passive, requires_los, tags_jsonb
) VALUES
(
    '32000000-0000-4000-8000-000000000001', 'SENS-OPTICAL-DAY', 'Денна оптика / Бінокль 8×',
    'Базове візуальне спостереження командира, патруля або екіпажу', 'OPTICAL',
    2200, 1400, 800, 120, 0.15, 0.15, 0.15, TRUE, TRUE, TRUE, '["оптика","день","бінокль"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000002', 'SENS-NVG-GEN3', 'Прилад нічного бачення (ПНБ Gen 3)',
    'Пасивне підсилення світла для нічних дій піхоти та прикордонних нарядів', 'NVG',
    1200, 750, 420, 90, 0.80, 0.18, 0.20, TRUE, TRUE, TRUE, '["ПНБ","ніч","піхота"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000003', 'SENS-FLIR-ARMOR', 'Тепловізійний приціл FLIR (ТПВ)',
    'Охолоджуваний тепловізор бронетехніки з пробиттям диму й темряви', 'FLIR',
    4500, 3000, 1900, 60, 0.96, 0.45, 0.78, FALSE, TRUE, TRUE, '["FLIR","тепловізор","ніч","бронетехніка"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000004', 'SENS-RADAR-GROUND', 'РЛС наземної розвідки (СБР / Фара)',
    'Портативна або возима станція ближньої радіолокаційної розвідки рухомих цілей', 'RADAR_GROUND',
    8000, 5000, 2500, 120, 1.00, 0.35, 0.92, FALSE, FALSE, TRUE, '["РЛС","наземна","розвідка"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000005', 'SENS-RADAR-CB', 'Контрбатарейна РЛС (AN/TPQ-36/50)',
    'Радіолокаційне засікання позицій мінометів і артилерії за траєкторією пострілу', 'RADAR_COUNTER_BATTERY',
    24000, 18000, 12000, 360, 1.00, 0.90, 0.95, FALSE, FALSE, FALSE, '["РЛС","контрбатарейна","артилерія"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000006', 'SENS-SIGINT-DF', 'Комплекс радіотехнічної розвідки (РТР / SIGINT)',
    'Пасивна пеленгація радіостанцій, пультів БПЛА та активних РЛС', 'SIGINT',
    15000, 9000, 4000, 360, 1.00, 0.95, 0.98, FALSE, TRUE, FALSE, '["РТР","SIGINT","пеленгація"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000007', 'SENS-K9-TRACKER', 'Кінолог зі службовим собакою (K9)',
    'Виявлення свіжих слідів на КСС, замаскованої ДРГ у лісосмузі та контрабанди', 'K9',
    280, 180, 90, 360, 0.95, 0.92, 0.85, TRUE, TRUE, FALSE, '["K9","кінолог","КСС","сліди","ДРГ"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000008', 'SENS-CAMTRAP-SEISMIC', 'Фотопастка / Сейсмодатчик периметра',
    'Автономний датчик руху й вібрації ґрунту для охорони кордону та стежок', 'CAMERA_TRAP',
    120, 80, 45, 110, 0.88, 0.70, 0.75, TRUE, TRUE, FALSE, '["фотопастка","сейсмодатчик","кордон"]'::jsonb
),
(
    '32000000-0000-4000-8000-000000000009', 'SENS-UAV-EO-FLIR', 'Гіростабілізована камера БПЛА (EO + FLIR)',
    'Двоспектральний оптико-тепловізійний підвіс БПЛА із зумом та ЛД', 'FLIR',
    6000, 4000, 2400, 75, 0.94, 0.55, 0.80, TRUE, TRUE, TRUE, '["БПЛА","EO","FLIR","аеророзвідка"]'::jsonb
);

-- ==================== 4. COMMS DEFS (5) ====================
INSERT INTO comms_defs (
    id, code, name, description, frequency_band, power_watts, max_range_km,
    ew_resistance, encrypted, can_relay, uav_relay_capable, tags_jsonb
) VALUES
(
    '33000000-0000-4000-8000-000000000001', 'COMMS-VHF-HANDHELD', 'Портативна цифрова УКХ радіостанція (Motorola / Harris)',
    'Носимий захищений звʼязок рівня відділення / взводу / наряду ДПСУ', 'VHF/UHF 136-470 MHz',
    5.0, 5.5, 0.55, TRUE, FALSE, FALSE, '["УКХ","портативна","піхота"]'::jsonb
),
(
    '33000000-0000-4000-8000-000000000002', 'COMMS-VEH-VHF-HF', 'Возима радіостанція УКХ/КХ (бронетехніка)',
    'Бортова станція підвищеної потужності з ППРЧ для звʼязку взвод–рота–батальйон', 'VHF/HF 30-108 MHz',
    50.0, 22.0, 0.72, TRUE, FALSE, FALSE, '["возима","УКХ","ППРЧ"]'::jsonb
),
(
    '33000000-0000-4000-8000-000000000003', 'COMMS-HQ-MESH', 'Штабна захищена мережа управління (КСП)',
    'Широкосмуговий захищений командно-штабний вузол звʼязку', 'SHF/UHF Encrypted Mesh',
    100.0, 45.0, 0.88, TRUE, TRUE, FALSE, '["штаб","КСП","захищена"]'::jsonb
),
(
    '33000000-0000-4000-8000-000000000004', 'COMMS-GROUND-RELAY', 'Наземний ретранслятор (щогловий)',
    'Високоточкова ретрансляція сигналу УКХ для подолання складок рельєфу', 'VHF/UHF Relay',
    40.0, 35.0, 0.78, TRUE, TRUE, FALSE, '["ретранслятор","щогла","звʼязок"]'::jsonb
),
(
    '33000000-0000-4000-8000-000000000005', 'COMMS-UAV-RELAY', 'Повітряний БПЛА-ретранслятор',
    'Ретрансляція каналів управління БПЛА/FPV та тактичного УКХ з висоти польоту', 'UHF/2.4GHz Airborne Relay',
    12.0, 30.0, 0.74, TRUE, TRUE, TRUE, '["БПЛА","ретранслятор","FPV"]'::jsonb
);

-- ==================== 5. EW DEFS (4) ====================
INSERT INTO ew_defs (
    id, code, name, description, pattern, radius_m, sector_angle_deg, jamming_power,
    suppresses_uav, suppresses_fpv, suppresses_gnss, suppresses_vhf_uhf, tags_jsonb
) VALUES
(
    '34000000-0000-4000-8000-000000000001', 'EW-TRENCH-DOME', 'Окопний купольний РЕБ проти FPV',
    'Локальний захисний купол придушення каналів управління FPV-дронів', 'DOME',
    350, 360, 0.72, TRUE, TRUE, FALSE, FALSE, '["РЕБ","купол","FPV","окопний"]'::jsonb
),
(
    '34000000-0000-4000-8000-000000000002', 'EW-ANTIDRONE-GUN', 'Секторна антидрон-рушниця',
    'Спрямоване придушення БПЛА та GPS/GLONASS у вузькому секторі', 'SECTOR',
    1200, 40, 0.80, TRUE, TRUE, TRUE, FALSE, '["РЕБ","рушниця","сектор","антидрон"]'::jsonb
),
(
    '34000000-0000-4000-8000-000000000003', 'EW-BATTALION-COMPLEX', 'Батальйонний комплекс РЕБ («Буковель»)',
    'Мобільна станція виявлення та широкосмугового придушення БПЛА й навігації', 'DOME',
    6500, 360, 0.90, TRUE, TRUE, TRUE, TRUE, '["РЕБ","батальйон","Буковель","GNSS"]'::jsonb
),
(
    '34000000-0000-4000-8000-000000000004', 'EW-GNSS-VHF-JAMMER', 'Комплекс придушення GNSS / УКХ звʼязку',
    'Секторне придушення тактичних радіомереж УКХ та супутникової навігації', 'SECTOR',
    10000, 90, 0.86, TRUE, FALSE, TRUE, TRUE, '["РЕБ","GNSS","УКХ","придушення"]'::jsonb
);

-- ==================== 6. UNIT TEMPLATES (15) ====================
INSERT INTO unit_templates (
    id, code, name, description, category, sidc_20, default_amplifiers_jsonb,
    default_asset_id, default_material_id, armor_jsonb, mobility_jsonb,
    equipment_jsonb, capabilities_jsonb, optical_signature, thermal_signature,
    radar_cross_section_m2, tags_jsonb, created_by
) VALUES
(
    '35000000-0000-4000-8000-000000000001', 'UNIT-MBT-T64BV', 'ОБТ Т-64БВ',
    'Основний бойовий танк з динамічним захистом, 125мм гарматою та тепловізором FLIR',
    'ARMOR', '10031500331202000000', '{"type":"Т-64БВ"}'::jsonb, NULL, NULL,
    '{"frontKeMm":480,"sideKeMm":110,"rearKeMm":55,"topKeMm":45,"frontCeMm":650,"sideCeMm":220,"rearCeMm":70,"topCeMm":60,"hasEra":true,"hasAps":false,"crewCount":3,"maxHp":500,"criticalModules":["engine","tracks","turret","gun","optics"]}'::jsonb,
    '{"domain":"TRACKED","maxSpeedRoadKmh":60,"maxSpeedOffroadKmh":42,"maxSlopeDeg":30,"rangeKm":500,"enduranceMin":480,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000004","mountLabel":"Башта 125мм","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000005","count":14},{"ammoId":"30000000-0000-4000-8000-000000000006","count":8},{"ammoId":"30000000-0000-4000-8000-000000000007","count":14}]},{"weaponId":"31000000-0000-4000-8000-000000000002","mountLabel":"Спарений ПКМ","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000002","count":1250}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000003","mountLabel":"Приціл ТПВ"},{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Оптика командира"}],"commsIds":["33000000-0000-4000-8000-000000000002"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.85, 0.92, 14.0, '["танк","ОБТ","Т-64","бронетехніка"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000002', 'UNIT-IFV-BMP2', 'БМП-2 механізована',
    'Бойова машина піхоти з 30мм автогарматою, ПТРК та десантним відділенням на 7 бійців',
    'MECHANIZED', '10031500331201000000', '{"type":"БМП-2"}'::jsonb, NULL, NULL,
    '{"frontKeMm":33,"sideKeMm":18,"rearKeMm":15,"topKeMm":10,"frontCeMm":45,"sideCeMm":24,"rearCeMm":18,"topCeMm":12,"hasEra":false,"hasAps":false,"crewCount":3,"maxHp":280,"criticalModules":["engine","tracks","turret","gun","optics"]}'::jsonb,
    '{"domain":"AMPHIBIOUS","maxSpeedRoadKmh":65,"maxSpeedOffroadKmh":45,"maxSlopeDeg":32,"rangeKm":600,"enduranceMin":540,"maxAltitudeM":0,"amphibious":true}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000003","mountLabel":"Башта 30мм 2А42","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000003","count":160},{"ammoId":"30000000-0000-4000-8000-000000000004","count":340}]},{"weaponId":"31000000-0000-4000-8000-000000000005","mountLabel":"ПУ ПТРК","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000008","count":4}]},{"weaponId":"31000000-0000-4000-8000-000000000002","mountLabel":"Спарений ПКМ","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000002","count":2000}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Приціл БПК"},{"sensorId":"32000000-0000-4000-8000-000000000002","mountLabel":"Нічний канал"}],"commsIds":["33000000-0000-4000-8000-000000000002"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":7,"cargoAmmoKg":200,"cargoFuelL":0,"medevacSlots":2,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.76, 0.80, 10.5, '["БМП","механізована","десант","амфібія"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000003', 'UNIT-MRAP-COZAK', 'Бронеавтомобіль MRAP («Козак-2М» / MaxxPro)',
    'Протимінний бронеавтомобіль із кулеметною туреллю та десантом на 8 бійців',
    'MECHANIZED', '10031500321201000000', '{"type":"MRAP"}'::jsonb, NULL, NULL,
    '{"frontKeMm":24,"sideKeMm":18,"rearKeMm":15,"topKeMm":10,"frontCeMm":30,"sideCeMm":22,"rearCeMm":18,"topCeMm":12,"hasEra":false,"hasAps":false,"crewCount":2,"maxHp":240,"criticalModules":["engine","wheels","turret"]}'::jsonb,
    '{"domain":"WHEELED","maxSpeedRoadKmh":105,"maxSpeedOffroadKmh":55,"maxSlopeDeg":28,"rangeKm":700,"enduranceMin":600,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000002","mountLabel":"Турель ПКМ","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000002","count":1500}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Огляд екіпажу"},{"sensorId":"32000000-0000-4000-8000-000000000002","mountLabel":"ПНБ водія"}],"commsIds":["33000000-0000-4000-8000-000000000002"],"ewIds":["34000000-0000-4000-8000-000000000001"]}'::jsonb,
    '{"troopCapacity":8,"cargoAmmoKg":300,"cargoFuelL":100,"medevacSlots":3,"canLayMines":false,"canClearMines":false,"canInspectDrg":true,"canDetain":true,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.72, 0.74, 8.5, '["MRAP","бронеавтомобіль","десант","колісна"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000004', 'UNIT-INF-SQUAD', 'Піхотне відділення',
    'Механізоване / стрілецьке відділення (8 бійців) зі стрілецькою зброєю, ПКМ та інженерними мінами',
    'INFANTRY', '10031000121211000000', '{"uniqueDesignation":"1 ВІДД"}'::jsonb, NULL, NULL,
    '{"frontKeMm":6,"sideKeMm":6,"rearKeMm":6,"topKeMm":4,"frontCeMm":6,"sideCeMm":6,"rearCeMm":6,"topCeMm":4,"hasEra":false,"hasAps":false,"crewCount":8,"maxHp":140,"criticalModules":["comms"]}'::jsonb,
    '{"domain":"INFANTRY","maxSpeedRoadKmh":6,"maxSpeedOffroadKmh":4.5,"maxSlopeDeg":40,"rangeKm":35,"enduranceMin":720,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000001","mountLabel":"Стрілецька зброя відділення","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000001","count":2400}]},{"weaponId":"31000000-0000-4000-8000-000000000002","mountLabel":"Кулеметник ПКМ","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000002","count":600}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Візуальне спостереження"},{"sensorId":"32000000-0000-4000-8000-000000000002","mountLabel":"ПНБ"}],"commsIds":["33000000-0000-4000-8000-000000000001"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":40,"cargoFuelL":0,"medevacSlots":0,"canLayMines":true,"canClearMines":true,"canInspectDrg":true,"canDetain":true,"canDeploySensors":true,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.32, 0.36, 1.2, '["піхота","відділення","міни","штурм"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000005', 'UNIT-ATGM-TEAM', 'Розрахунок ПТРК («Стугна-П»)',
    'Мобільний протитанковий розрахунок для знищення бронетехніки до 5 км',
    'INFANTRY', '10031000111204000000', '{"uniqueDesignation":"ПТРК"}'::jsonb, NULL, NULL,
    '{"frontKeMm":4,"sideKeMm":4,"rearKeMm":4,"topKeMm":4,"frontCeMm":4,"sideCeMm":4,"rearCeMm":4,"topCeMm":4,"hasEra":false,"hasAps":false,"crewCount":3,"maxHp":90,"criticalModules":["optics","gun"]}'::jsonb,
    '{"domain":"INFANTRY","maxSpeedRoadKmh":5,"maxSpeedOffroadKmh":3.5,"maxSlopeDeg":35,"rangeKm":20,"enduranceMin":600,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000005","mountLabel":"ПУ ПТРК «Стугна-П»","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000008","count":4}]},{"weaponId":"31000000-0000-4000-8000-000000000001","mountLabel":"Особиста зброя","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000001","count":540}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000003","mountLabel":"Тепловізійний модуль ПТРК"}],"commsIds":["33000000-0000-4000-8000-000000000001"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.25, 0.28, 0.8, '["ПТРК","протитанковий","засідка"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000006', 'UNIT-SPG-155', 'САУ 155мм (2С22 «Богдана» / M109)',
    'Самохідна артилерійська установка 155мм для вогневої підтримки на дальності до 35 км',
    'ARTILLERY', '10031500331303000000', '{"type":"155мм САУ"}'::jsonb, NULL, NULL,
    '{"frontKeMm":25,"sideKeMm":16,"rearKeMm":12,"topKeMm":10,"frontCeMm":30,"sideCeMm":20,"rearCeMm":15,"topCeMm":12,"hasEra":false,"hasAps":false,"crewCount":5,"maxHp":260,"criticalModules":["engine","gun","comms"]}'::jsonb,
    '{"domain":"TRACKED","maxSpeedRoadKmh":62,"maxSpeedOffroadKmh":38,"maxSlopeDeg":25,"rangeKm":500,"enduranceMin":480,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000008","mountLabel":"155мм Гаубиця","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000011","count":36}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Панорамний приціл"}],"commsIds":["33000000-0000-4000-8000-000000000002"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.88, 0.90, 16.0, '["САУ","155мм","артилерія","навісний"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000007', 'UNIT-MORTAR-120', 'Мінометний розрахунок 120мм',
    'Вогневий розрахунок 120мм міномета з осколково-фугасними та димовими мінами',
    'ARTILLERY', '10031000111308000000', '{"type":"120мм"}'::jsonb, NULL, NULL,
    '{"frontKeMm":4,"sideKeMm":4,"rearKeMm":4,"topKeMm":4,"frontCeMm":4,"sideCeMm":4,"rearCeMm":4,"topCeMm":4,"hasEra":false,"hasAps":false,"crewCount":5,"maxHp":110,"criticalModules":["gun","comms"]}'::jsonb,
    '{"domain":"WHEELED","maxSpeedRoadKmh":70,"maxSpeedOffroadKmh":35,"maxSlopeDeg":25,"rangeKm":450,"enduranceMin":480,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000007","mountLabel":"120мм Міномет","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000009","count":40},{"ammoId":"30000000-0000-4000-8000-000000000010","count":10}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Бусоль / Оптика"}],"commsIds":["33000000-0000-4000-8000-000000000001"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.45, 0.42, 3.0, '["міномет","120мм","дим","підтримка"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000008', 'UNIT-UAV-RECON', 'Розвідувальний БПЛА EO/FLIR',
    'Багатоцільовий квадрокоптер / БПЛА аеророзвідки з денною + тепловізійною камерою та ретранслятором',
    'UAV_FPV', '10030100001103000000', '{"uniqueDesignation":"БПЛА-EO/FLIR"}'::jsonb, NULL, NULL,
    '{"frontKeMm":1,"sideKeMm":1,"rearKeMm":1,"topKeMm":1,"frontCeMm":1,"sideCeMm":1,"rearCeMm":1,"topCeMm":1,"hasEra":false,"hasAps":false,"crewCount":0,"maxHp":25,"criticalModules":["rotors","optics","comms"]}'::jsonb,
    '{"domain":"UAV_MULTIROTOR","maxSpeedRoadKmh":68,"maxSpeedOffroadKmh":68,"maxSlopeDeg":90,"rangeKm":18,"enduranceMin":48,"maxAltitudeM":1500,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000010","mountLabel":"Скид ВОГ","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000012","count":2}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000009","mountLabel":"Підвіс EO/FLIR"}],"commsIds":["33000000-0000-4000-8000-000000000005"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":true,"civilianDisguiseCapable":false}'::jsonb,
    0.15, 0.22, 0.15, '["БПЛА","FLIR","аеророзвідка","ретранслятор"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000009', 'UNIT-UAV-FPV', 'Ударний FPV-дрон',
    'Високошвидкісний FPV-дрон камікадзе для точкового ураження бронетехніки та вогневих точок',
    'UAV_FPV', '10030100001103000100', '{"uniqueDesignation":"FPV"}'::jsonb, NULL, NULL,
    '{"frontKeMm":1,"sideKeMm":1,"rearKeMm":1,"topKeMm":1,"frontCeMm":1,"sideCeMm":1,"rearCeMm":1,"topCeMm":1,"hasEra":false,"hasAps":false,"crewCount":0,"maxHp":15,"criticalModules":["rotors","comms"]}'::jsonb,
    '{"domain":"UAV_MULTIROTOR","maxSpeedRoadKmh":120,"maxSpeedOffroadKmh":120,"maxSlopeDeg":90,"rangeKm":12,"enduranceMin":18,"maxAltitudeM":1000,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000009","mountLabel":"Ударна БЧ ПГ-7","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000012","count":1}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Курсова камера FPV"}],"commsIds":["33000000-0000-4000-8000-000000000001"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.12, 0.25, 0.08, '["FPV","камікадзе","БПЛА","ударний"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000010', 'UNIT-EW-COMPLEX', 'Комплекс РЕБ батальйонний',
    'Станція радіоелектронної боротьби та РТР для придушення БПЛА, FPV і навігації противника',
    'EW_RECON', '10031000111505000000', '{"uniqueDesignation":"РЕБ"}'::jsonb, NULL, NULL,
    '{"frontKeMm":12,"sideKeMm":10,"rearKeMm":8,"topKeMm":6,"frontCeMm":12,"sideCeMm":10,"rearCeMm":8,"topCeMm":6,"hasEra":false,"hasAps":false,"crewCount":3,"maxHp":180,"criticalModules":["engine","ew","comms"]}'::jsonb,
    '{"domain":"WHEELED","maxSpeedRoadKmh":95,"maxSpeedOffroadKmh":50,"maxSlopeDeg":25,"rangeKm":650,"enduranceMin":720,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000006","mountLabel":"РТР-пеленгатор"}],"commsIds":["33000000-0000-4000-8000-000000000003"],"ewIds":["34000000-0000-4000-8000-000000000003"]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.70, 0.78, 9.0, '["РЕБ","РТР","антидрон","придушення"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000011', 'UNIT-BORDER-K9', 'Прикордонний наряд K9',
    'Пошуково-кінологічний прикордонний наряд ДПСУ для роботи по слідах на КСС, викриття ДРГ і затримання',
    'BORDER_GUARD', '10032700001105000000', '{"uniqueDesignation":"НАРЯД-K9"}'::jsonb, NULL, NULL,
    '{"frontKeMm":5,"sideKeMm":5,"rearKeMm":5,"topKeMm":3,"frontCeMm":5,"sideCeMm":5,"rearCeMm":5,"topCeMm":3,"hasEra":false,"hasAps":false,"crewCount":3,"maxHp":100,"criticalModules":["comms"]}'::jsonb,
    '{"domain":"INFANTRY","maxSpeedRoadKmh":7,"maxSpeedOffroadKmh":5.5,"maxSlopeDeg":42,"rangeKm":40,"enduranceMin":720,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000001","mountLabel":"АК-74 наряду","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000001","count":540}]},{"weaponId":"31000000-0000-4000-8000-000000000012","mountLabel":"Засоби затримання","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000013","count":6}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000007","mountLabel":"Службовий собака K9"},{"sensorId":"32000000-0000-4000-8000-000000000002","mountLabel":"ПНБ патруля"}],"commsIds":["33000000-0000-4000-8000-000000000001"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":20,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":true,"canDetain":true,"canDeploySensors":true,"canTrackFootprints":true,"civilianDisguiseCapable":false}'::jsonb,
    0.26, 0.30, 0.9, '["ДПСУ","K9","кінолог","КСС","кордон"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000012', 'UNIT-BORDER-MOBILE-PICKUP', 'Мобільна група ДПСУ (Пікап 4×4)',
    'Мобільна прикордонна група реагування для перевірки на КПП, перехоплення порушників і перекидання наряду',
    'BORDER_GUARD', '10031000121412000000', '{"uniqueDesignation":"МГ-ДПСУ"}'::jsonb, NULL, NULL,
    '{"frontKeMm":8,"sideKeMm":6,"rearKeMm":6,"topKeMm":4,"frontCeMm":8,"sideCeMm":6,"rearCeMm":6,"topCeMm":4,"hasEra":false,"hasAps":false,"crewCount":2,"maxHp":140,"criticalModules":["engine","wheels","comms"]}'::jsonb,
    '{"domain":"WHEELED","maxSpeedRoadKmh":120,"maxSpeedOffroadKmh":65,"maxSlopeDeg":30,"rangeKm":750,"enduranceMin":600,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000001","mountLabel":"Стрілецька зброя","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000001","count":720}]},{"weaponId":"31000000-0000-4000-8000-000000000012","mountLabel":"Примусова зупинка","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000013","count":8}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Бінокль"},{"sensorId":"32000000-0000-4000-8000-000000000003","mountLabel":"Ручний тепловізор"}],"commsIds":["33000000-0000-4000-8000-000000000001","33000000-0000-4000-8000-000000000002"],"ewIds":["34000000-0000-4000-8000-000000000002"]}'::jsonb,
    '{"troopCapacity":4,"cargoAmmoKg":150,"cargoFuelL":80,"medevacSlots":1,"canLayMines":false,"canClearMines":false,"canInspectDrg":true,"canDetain":true,"canDeploySensors":true,"canTrackFootprints":true,"civilianDisguiseCapable":false}'::jsonb,
    0.60, 0.65, 5.5, '["ДПСУ","пікап","КПП","перехоплення","десант"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000013', 'UNIT-HOSTILE-DRG', 'Ворожа ДРГ (маскування під цивільних)',
    'Диверсійно-розвідувальна група противника, здатна діяти приховано під виглядом цивільних',
    'SPECIAL_FORCES', '10061000111208000000', '{"uniqueDesignation":"ДРГ","hostile":"ENY"}'::jsonb, NULL, NULL,
    '{"frontKeMm":6,"sideKeMm":6,"rearKeMm":6,"topKeMm":4,"frontCeMm":6,"sideCeMm":6,"rearCeMm":6,"topCeMm":4,"hasEra":false,"hasAps":false,"crewCount":5,"maxHp":125,"criticalModules":["comms"]}'::jsonb,
    '{"domain":"INFANTRY","maxSpeedRoadKmh":6.5,"maxSpeedOffroadKmh":5.0,"maxSlopeDeg":42,"rangeKm":45,"enduranceMin":960,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[{"weaponId":"31000000-0000-4000-8000-000000000001","mountLabel":"Безшумна стрілецька","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000001","count":1200}]},{"weaponId":"31000000-0000-4000-8000-000000000011","mountLabel":"Снайпер ДРГ","ammoLoadout":[{"ammoId":"30000000-0000-4000-8000-000000000002","count":120}]}],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000002","mountLabel":"ПНБ ДРГ"}],"commsIds":["33000000-0000-4000-8000-000000000001"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":0,"cargoAmmoKg":60,"cargoFuelL":0,"medevacSlots":0,"canLayMines":true,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":true}'::jsonb,
    0.20, 0.24, 0.7, '["ДРГ","противник","диверсанти","маскування"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000014', 'UNIT-LOGISTICS-MEDEVAC', 'Машина логістики / Медевак',
    'Вантажопасажирська машина підвозу боєприпасів, пального та медичної евакуації',
    'LOGISTICS', '10031000111600000000', '{"uniqueDesignation":"ЛОГ-1"}'::jsonb, NULL, NULL,
    '{"frontKeMm":8,"sideKeMm":6,"rearKeMm":6,"topKeMm":4,"frontCeMm":8,"sideCeMm":6,"rearCeMm":6,"topCeMm":4,"hasEra":false,"hasAps":false,"crewCount":2,"maxHp":160,"criticalModules":["engine","wheels"]}'::jsonb,
    '{"domain":"WHEELED","maxSpeedRoadKmh":90,"maxSpeedOffroadKmh":48,"maxSlopeDeg":24,"rangeKm":800,"enduranceMin":720,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Кабіна водія"}],"commsIds":["33000000-0000-4000-8000-000000000002"],"ewIds":[]}'::jsonb,
    '{"troopCapacity":4,"cargoAmmoKg":4500,"cargoFuelL":2500,"medevacSlots":6,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.78, 0.72, 11.0, '["логістика","медевак","підвіз","БК","пальне"]'::jsonb, 'system'
),
(
    '35000000-0000-4000-8000-000000000015', 'UNIT-CIVILIAN-CAR', 'Цивільний автомобіль',
    'Нейтральний цивільний транспортний засіб для імітації трафіку та перевірок на КПП',
    'CIVILIAN', '10041500311400000000', '{"uniqueDesignation":"ЦИВ"}'::jsonb, NULL, NULL,
    '{"frontKeMm":2,"sideKeMm":2,"rearKeMm":2,"topKeMm":1,"frontCeMm":2,"sideCeMm":2,"rearCeMm":2,"topCeMm":1,"hasEra":false,"hasAps":false,"crewCount":1,"maxHp":80,"criticalModules":["engine","wheels"]}'::jsonb,
    '{"domain":"WHEELED","maxSpeedRoadKmh":110,"maxSpeedOffroadKmh":30,"maxSlopeDeg":20,"rangeKm":600,"enduranceMin":540,"maxAltitudeM":0,"amphibious":false}'::jsonb,
    '{"weapons":[],"sensors":[{"sensorId":"32000000-0000-4000-8000-000000000001","mountLabel":"Огляд водія"}],"commsIds":[],"ewIds":[]}'::jsonb,
    '{"troopCapacity":4,"cargoAmmoKg":0,"cargoFuelL":0,"medevacSlots":0,"canLayMines":false,"canClearMines":false,"canInspectDrg":false,"canDetain":false,"canDeploySensors":false,"canTrackFootprints":false,"civilianDisguiseCapable":false}'::jsonb,
    0.58, 0.55, 4.5, '["цивільний","транспорт","КПП","трафік"]'::jsonb, 'system'
);

-- ==================== 7. MAP OBJECT TEMPLATES (12) ====================
INSERT INTO map_object_templates (
    id, code, name, description, category, sidc_20, vector_style_jsonb,
    default_asset_id, default_material_id, physics_jsonb, tags_jsonb, created_by
) VALUES
(
    '36000000-0000-4000-8000-000000000001', 'MAPOBJ-BLDG-RESIDENTIAL', 'Житлова будівля',
    'Цегляна або панельна житлова забудова (блокує LOS, укриття для піхоти)',
    'BUILDING', NULL, '{"fillColor":"#555b64","strokeColor":"#33373d","opacity":0.85}'::jsonb,
    NULL, NULL,
    '{"heightM":10.0,"widthM":12.0,"lengthM":16.0,"blocksLos":true,"losOpacity":1.0,"passability":"IMPASSABLE","coverLevel":0.75,"protectionRhaMm":45.0,"maxHp":450.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":16,"osmMatchTags":["building=residential","building=house","building=apartments"]}'::jsonb,
    '["будівля","житлова","місто","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000002', 'MAPOBJ-BLDG-INDUSTRIAL', 'Промислова будівля / Ангар',
    'Великогабаритна виробнича споруда або ангар техніки',
    'BUILDING', NULL, '{"fillColor":"#4e535c","strokeColor":"#2c3036","opacity":0.88}'::jsonb,
    NULL, NULL,
    '{"heightM":12.0,"widthM":22.0,"lengthM":36.0,"blocksLos":true,"losOpacity":1.0,"passability":"IMPASSABLE","coverLevel":0.70,"protectionRhaMm":35.0,"maxHp":650.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":30,"osmMatchTags":["building=industrial","building=warehouse"]}'::jsonb,
    '["промзона","ангар","склад","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000003', 'MAPOBJ-OBS-TOWER', 'Спостережна вежа',
    'Прикордонна або тактична вежа спостереження та розміщення ретрансляторів',
    'OBSERVATION_TOWER', '10032000001205000000', '{"fillColor":"#5e646d","strokeColor":"#363a42","opacity":0.90}'::jsonb,
    NULL, NULL,
    '{"heightM":18.0,"widthM":4.5,"lengthM":4.5,"blocksLos":false,"losOpacity":0.35,"passability":"IMPASSABLE","coverLevel":0.45,"protectionRhaMm":15.0,"maxHp":220.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":4,"osmMatchTags":["man_made=tower","tower:type=observation"]}'::jsonb,
    '["вежа","спостереження","кордон","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000004', 'MAPOBJ-CHECKPOINT', 'КПП / Блокпост',
    'Контрольно-пропускний пункт перевірки транспорту та документів із бетонними блоками',
    'CHECKPOINT', '10032000001107000000', '{"fillColor":"#5a6068","strokeColor":"#2d3138","opacity":0.85}'::jsonb,
    NULL, NULL,
    '{"heightM":3.5,"widthM":10.0,"lengthM":14.0,"blocksLos":true,"losOpacity":0.65,"passability":"SLOW","coverLevel":0.65,"protectionRhaMm":55.0,"maxHp":380.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":10,"osmMatchTags":["barrier=border_control","barrier=checkpoint"]}'::jsonb,
    '["КПП","блокпост","ДПСУ","перевірка","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000005', 'MAPOBJ-FORT-VOP', 'ВОП / Окоп / Бліндаж',
    'Фортифікаційна позиція взводу або відділення з перекритим бліндажем',
    'FORTIFICATION', '10032000001112000000', '{"fillColor":"#5a564c","strokeColor":"#3c3932","opacity":0.80}'::jsonb,
    NULL, NULL,
    '{"heightM":2.0,"widthM":15.0,"lengthM":25.0,"blocksLos":false,"losOpacity":0.30,"passability":"SLOW","coverLevel":0.85,"protectionRhaMm":80.0,"maxHp":600.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":18,"osmMatchTags":["military=trench","military=bunker"]}'::jsonb,
    '["ВОП","окоп","бліндаж","фортифікація"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000006', 'MAPOBJ-FORT-DOT', 'Залізобетонний ДОТ',
    'Довготривала вогнева точка з посиленим залізобетонним захистом',
    'FORTIFICATION', '10032000001112000000', '{"fillColor":"#4c4f54","strokeColor":"#26282c","opacity":0.95}'::jsonb,
    NULL, NULL,
    '{"heightM":3.2,"widthM":7.0,"lengthM":7.0,"blocksLos":true,"losOpacity":1.0,"passability":"IMPASSABLE","coverLevel":0.95,"protectionRhaMm":220.0,"maxHp":1200.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":8,"osmMatchTags":["military=pillbox"]}'::jsonb,
    '["ДОТ","бетон","фортифікація","укріплення"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000007', 'MAPOBJ-BRIDGE-ROAD', 'Автомобільний міст',
    'Капітальна мостова переправа вантажопідйомністю до 60 т (ОБТ, БМП, авто)',
    'BRIDGE', '10032000001207000000', '{"fillColor":"#636870","strokeColor":"#32363c","opacity":0.90}'::jsonb,
    NULL, NULL,
    '{"heightM":2.5,"widthM":10.0,"lengthM":40.0,"blocksLos":false,"losOpacity":0.15,"passability":"BRIDGE_LOAD","coverLevel":0.20,"protectionRhaMm":120.0,"maxHp":1000.0,"destructible":true,"bridgeCapacityTons":60.0,"garrisonCapacity":0,"osmMatchTags":["bridge=yes"]}'::jsonb,
    '["міст","переправа","вантажопідйомність","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000008', 'MAPOBJ-FOREST', 'Ліс / Лісосмуга',
    'Деревна рослинність із частковим затіненням оптичного LOS та укриттям для піхоти',
    'TREE_FOREST', NULL, '{"fillColor":"#3e4c3f","strokeColor":"#2a352b","opacity":0.68}'::jsonb,
    NULL, NULL,
    '{"heightM":14.0,"widthM":25.0,"lengthM":40.0,"blocksLos":true,"losOpacity":0.72,"passability":"SLOW","coverLevel":0.55,"protectionRhaMm":8.0,"maxHp":300.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":0,"osmMatchTags":["landuse=forest","natural=wood","natural=tree_row"]}'::jsonb,
    '["ліс","лісосмуга","зеленка","маскування","OSM"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000009', 'MAPOBJ-KSS-STRIP', 'Контрольно-слідова смуга (КСС)',
    'Спеціально підготовлена зорана прикордонна смуга, що фіксує сліди перетину порушників і ДРГ',
    'KSS_STRIP', NULL, '{"fillColor":"#6e6150","strokeColor":"#4d4336","opacity":0.75}'::jsonb,
    NULL, NULL,
    '{"heightM":0.1,"widthM":8.0,"lengthM":100.0,"blocksLos":false,"losOpacity":0.0,"passability":"PASSABLE","coverLevel":0.0,"protectionRhaMm":0.0,"maxHp":500.0,"destructible":false,"bridgeCapacityTons":0.0,"garrisonCapacity":0,"osmMatchTags":[]}'::jsonb,
    '["КСС","сліди","кордон","ДПСУ"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000010', 'MAPOBJ-MINEFIELD', 'Протитанкове / Протипіхотне мінне поле',
    'Інженерне мінно-вибухове загородження (уповільнює рух, потребує розмінування саперами)',
    'BARRIER_MINEFIELD', NULL, '{"fillColor":"#6b4b4b","strokeColor":"#4d3232","opacity":0.55}'::jsonb,
    NULL, NULL,
    '{"heightM":0.2,"widthM":30.0,"lengthM":60.0,"blocksLos":false,"losOpacity":0.0,"passability":"SLOW","coverLevel":0.0,"protectionRhaMm":0.0,"maxHp":250.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":0,"osmMatchTags":[]}'::jsonb,
    '["міни","загородження","інженерне"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000011', 'MAPOBJ-BARBED-WIRE', 'Колючий дріт / Інженерне загородження',
    'Спіраль Бруно / єгоза для затримки піших порушників та штурмових груп',
    'BARRIER_MINEFIELD', NULL, '{"fillColor":"#595d63","strokeColor":"#383c42","opacity":0.70}'::jsonb,
    NULL, NULL,
    '{"heightM":1.4,"widthM":3.0,"lengthM":50.0,"blocksLos":false,"losOpacity":0.10,"passability":"SLOW","coverLevel":0.05,"protectionRhaMm":2.0,"maxHp":150.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":0,"osmMatchTags":[]}'::jsonb,
    '["дріт","єгоза","загородження","кордон"]'::jsonb, 'system'
),
(
    '36000000-0000-4000-8000-000000000012', 'MAPOBJ-STATIC-SENSOR', 'Стаціонарна фотопастка / Сейсмодатчик',
    'Малопомітний автономний сенсор охорони периметра й прикордонних стежок',
    'STATIC_SENSOR', '10031500002001000000', '{"fillColor":"#4e5863","strokeColor":"#2f3740","opacity":0.85}'::jsonb,
    NULL, NULL,
    '{"heightM":1.2,"widthM":0.4,"lengthM":0.4,"blocksLos":false,"losOpacity":0.0,"passability":"PASSABLE","coverLevel":0.0,"protectionRhaMm":2.0,"maxHp":30.0,"destructible":true,"bridgeCapacityTons":0.0,"garrisonCapacity":0,"osmMatchTags":[]}'::jsonb,
    '["фотопастка","сейсмодатчик","сенсор","ДПСУ"]'::jsonb, 'system'
);
