package ua.talos.data;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.*;
import ua.talos.scenario.ScenarioService;
import ua.talos.scenario.model.*;
import ua.talos.sim.SimulationEngine;
import ua.talos.terrain.MapService;
import ua.talos.terrain.TerrainGenerator;
import ua.talos.terrain.model.TerrainMap;

import java.util.List;

@Component
public class DefaultContentSeeder implements ApplicationRunner {

    private final CatalogService catalog;
    private final MapService mapService;
    private final ScenarioService scenarioService;
    private final SimulationEngine simulationEngine;

    public DefaultContentSeeder(
            CatalogService catalog,
            MapService mapService,
            ScenarioService scenarioService,
            SimulationEngine simulationEngine
    ) {
        this.catalog = catalog;
        this.mapService = mapService;
        this.scenarioService = scenarioService;
        this.simulationEngine = simulationEngine;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (catalog.isEmpty()) {
            seedCatalog();
        }
        if (mapService.isEmpty()) {
            seedMaps();
        }
        if (scenarioService.isEmpty()) {
            seedScenarios();
        }
        // Load default scenario on startup so classrooms see an active tactical picture immediately
        var scenarios = scenarioService.listScenarios();
        if (!scenarios.isEmpty() && simulationEngine.getActiveScenarioId() == null) {
            String initialId = scenarios.stream()
                    .filter(s -> s.id().equals("scen-battalion-defense"))
                    .findFirst()
                    .orElse(scenarios.get(0))
                    .id();
            simulationEngine.loadScenario(initialId);
        }
    }

    private void seedCatalog() {
        List<WeaponDef> weapons = List.of(
                new WeaponDef("wpn-ak74", "АК-74 / M4A1 (5.45/5.56мм)", WeaponCategory.DIRECT_FIRE, 5.45, 0, 350, 550, 6, 14, 1.5, 0.16, 120, 880, 3, 240, false, false, "Штатна стрілецька зброя піхотного відділення / прикордонного наряду"),
                new WeaponDef("wpn-pkm", "ПКМ 7.62мм (кулемет)", WeaponCategory.DIRECT_FIRE, 7.62, 0, 750, 1100, 12, 22, 2.5, 0.30, 180, 825, 5, 400, false, true, "Єдиний кулемет для вогневого придушення піхоти та БПЛА на малих висотах"),
                new WeaponDef("wpn-m2", "Browning M2 / ДШКМ 12.7мм", WeaponCategory.DIRECT_FIRE, 12.7, 0, 1200, 1750, 28, 32, 3.0, 0.35, 110, 890, 6, 300, false, true, "Великокаліберний кулемет для ББА, пікапів МВГ та КПП"),
                new WeaponDef("wpn-2a42", "30мм автогармата (2А42 / ЗТМ-1)", WeaponCategory.AUTOCANNON, 30.0, 20, 1600, 2300, 65, 42, 6.0, 0.42, 90, 960, 8, 180, false, true, "Автоматична гармата БМП-2 / БТР-4Е проти легкоброньованих цілей та піхоти"),
                new WeaponDef("wpn-125mm", "125мм танкова гармата (БПС/ОФ)", WeaponCategory.TANK_CANNON, 125.0, 50, 2400, 3500, 520, 120, 16.0, 0.65, 8, 1650, 4, 36, false, false, "Основне озброєння ОБТ Т-64БВ / Т-72Б3"),
                new WeaponDef("wpn-javelin", "ПТРК Javelin / Стугна-П", WeaponCategory.ATGM, 127.0, 75, 2500, 3800, 750, 130, 10.0, 0.55, 2.5, 190, 2, 6, true, false, "Протитанковий ракетний комплекс із атакою у верхню півсферу"),
                new WeaponDef("wpn-rpg7", "РПГ-7 / Carl Gustaf", WeaponCategory.ATGM, 85.0, 25, 350, 600, 320, 65, 6.0, 0.35, 4, 240, 8, 8, false, false, "Ручний протитанковий гранатомет ближнього бою"),
                new WeaponDef("wpn-mortar82", "Міномет 82мм", WeaponCategory.INDIRECT_MORTAR, 82.0, 150, 2600, 3800, 15, 75, 28.0, 0.65, 14, 210, 38, 60, false, false, "Ротний/батальйонний міномет для підтримки на ближній дистанції"),
                new WeaponDef("wpn-mortar120", "Міномет 120мм", WeaponCategory.INDIRECT_MORTAR, 120.0, 350, 4500, 6800, 22, 130, 48.0, 0.85, 8, 260, 45, 48, false, false, "Батальйонна мінометна батарея, висока осколкова дія"),
                new WeaponDef("wpn-155mm", "Гаубиця 155мм (Богдана / M777)", WeaponCategory.INDIRECT_ARTILLERY, 155.0, 800, 12000, 24000, 35, 210, 72.0, 0.95, 5, 480, 32, 40, false, false, "Далекобійна артилерійська підтримка старшого начальника"),
                new WeaponDef("wpn-drone-drop", "Скид ВОГ / М430 з БПЛА", WeaponCategory.DRONE_DROP, 40.0, 0, 200, 350, 35, 55, 12.0, 0.45, 6, 45, 8, 4, false, false, "Точковий скид боєприпасу з мультироторного дрона"),
                new WeaponDef("wpn-fpv-pg7", "FPV-дрон камікадзе (ПГ-7В)", WeaponCategory.FPV_KAMIKAZE, 85.0, 0, 5000, 8000, 420, 145, 14.0, 0.70, 1, 140, 3, 1, true, false, "Ударний FPV-дрон для ураження бронетехніки, КСП та вогневих точок"),
                new WeaponDef("wpn-nonlethal", "Засоби зупинки та затримання", WeaponCategory.NON_LETHAL, 12.0, 0, 80, 120, 0, 0, 0.0, 0.40, 15, 120, 2, 50, false, false, "Прикордонні засоби зупинки порушників без летального ураження")
        );

        List<SensorDef> sensors = List.of(
                new SensorDef("sns-optics", "Візуальне спостереження / бінокль", SensorType.OPTICAL, 1300, 120, 0.78, 0.20, 0.20, false, true, "Штатне денне спостереження та бінокль командира"),
                new SensorDef("sns-nvg", "ПНБ (прилад нічного бачення)", SensorType.NVG, 900, 60, 0.75, 0.85, 0.25, false, true, "Окуляри/приціл нічного бачення"),
                new SensorDef("sns-thermal", "Тепловізійний приціл / монокуляр (ТПВ)", SensorType.THERMAL, 1850, 50, 0.95, 1.0, 0.50, true, false, "Виявляє теплові цілі вдень, вночі та крізь легкий туман/зеленку"),
                new SensorDef("sns-tank-fcs", "Прицільний комплекс ОБТ/БМП (день+ТПВ)", SensorType.THERMAL, 2700, 45, 1.05, 0.95, 0.45, true, false, "Стабілізований оптико-тепловізійний приціл бронетехніки"),
                new SensorDef("sns-mavic-eoir", "Камера БПЛА Mavic 3T (EO + FLIR)", SensorType.UAV_EO_IR, 2300, 90, 1.15, 0.95, 0.60, true, true, "Повітряна розвідка у видимому та інфрачервоному діапазоні"),
                new SensorDef("sns-leleka-eoir", "Оптико-електронна станція «Лелека-100»", SensorType.UAV_EO_IR, 3600, 90, 1.20, 0.90, 0.55, true, false, "Оперативно-тактична повітряна розвідка батальйонного рівня"),
                new SensorDef("sns-radar-ground", "РЛС наземної розвідки (ПСНР / Blighter)", SensorType.GROUND_RADAR, 4200, 180, 1.05, 1.0, 0.65, false, false, "Виявлення рухомої техніки та груп піхоти за будь-якої погоди"),
                new SensorDef("sns-k9", "Кінологічний розрахунок (службовий собака)", SensorType.K9_TRACKER, 350, 360, 1.15, 1.0, 0.95, false, true, "Висока ефективність пошуку свіжих слідів на КСС, у лісі та виявлення схованок"),
                new SensorDef("sns-acoustic", "Акустична / радіорозвідка (ближня)", SensorType.ACOUSTIC, 950, 360, 0.72, 1.0, 0.90, false, false, "Фіксує шум двигунів, пострілів і БПЛА поза прямою видимістю")
        );

        List<EwDef> ewSystems = List.of(
                new EwDef("ew-trench-dome", "Окопний купол РЕБ (анти-FPV)", 420, true, false, false, 0.85, "Локальний захист техніки або ВОП від FPV-дронів"),
                new EwDef("ew-bukovel", "Комплекс РЕБ «Буковель-AD»", 1450, true, true, false, 0.95, "Придушення каналів управління БПЛА та супутникової навігації"),
                new EwDef("ew-zhitel", "Станція РЕБ зв'язку та GPS", 1300, true, true, true, 0.90, "Придушення тактичного радіозв'язку VHF/UHF та GNSS"),
                new EwDef("ew-gun", "Антидронова рушниця", 320, true, true, false, 0.75, "Портативний засіб протидії комерційним БПЛА на КПП і патрулях")
        );

        List<UnitTemplate> templates = List.of(
                // === COMBINED ARMS (BLUE) ===
                new UnitTemplate("tpl-t64bv", "Танк Т-64БВ / Leopard 2", "Т-64БВ", UnitCategory.TANK, "BLUE",
                        "SFGPUCA----D---", "TANK", 3, 260, 1.35, 1.15, 1.4, 5000,
                        new ArmorProfile(480, 180, 70, 55),
                        new MobilityProfile(MobilityDomain.TRACKED, 60, 0.75, 0.45, 32, false, 0, 0),
                        List.of("wpn-125mm", "wpn-m2"), List.of("sns-tank-fcs", "sns-optics"), List.of("ew-trench-dome"),
                        false, false, false, "Основний бойовий танк для прориву та контрнаступу"),

                new UnitTemplate("tpl-bmp2", "БМП-2 / M2 Bradley", "БМП", UnitCategory.IFV_APC, "BLUE",
                        "SFGPUCIZ---D---", "IFV", 3, 175, 1.15, 1.05, 1.2, 4500,
                        new ArmorProfile(45, 25, 15, 18),
                        new MobilityProfile(MobilityDomain.TRACKED, 65, 0.80, 0.55, 34, true, 0, 0),
                        List.of("wpn-2a42", "wpn-javelin", "wpn-pkm"), List.of("sns-tank-fcs", "sns-optics"), List.of(),
                        false, false, false, "Бойова машина піхоти з 30мм гарматою та ПТРК"),

                new UnitTemplate("tpl-kozak", "ББА «Козак-2М» (MRAP)", "Козак-2М", UnitCategory.MRAP, "BLUE",
                        "SFGPUCRV---D---", "MRAP", 6, 135, 0.95, 1.0, 1.0, 4500,
                        new ArmorProfile(22, 16, 14, 12),
                        new MobilityProfile(MobilityDomain.WHEELED, 95, 0.72, 0.45, 28, false, 0, 0),
                        List.of("wpn-m2", "wpn-ak74"), List.of("sns-thermal", "sns-optics"), List.of("ew-trench-dome"),
                        true, true, false, "Броньований автомобіль для тактичних груп та мобільних прикордонних резервів"),

                new UnitTemplate("tpl-inf-squad", "Механізоване відділення", "Піхота", UnitCategory.INFANTRY, "BLUE",
                        "SFGPUCI----B---", "INFANTRY", 9, 100, 0.55, 0.50, 0.3, 3000,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.FOOT, 7.5, 0.95, 0.85, 48, false, 0, 0),
                        List.of("wpn-ak74", "wpn-pkm", "wpn-rpg7"), List.of("sns-optics", "sns-thermal", "sns-acoustic"), List.of(),
                        true, true, true, "Піхотне відділення для оборони ВОП, штурму та зачистки"),

                new UnitTemplate("tpl-atgm-team", "Протитанковий розрахунок (Javelin)", "ПТРК", UnitCategory.INFANTRY, "BLUE",
                        "SFGPUCAA---A---", "INFANTRY", 3, 75, 0.45, 0.42, 0.25, 3500,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.FOOT, 6.5, 0.92, 0.85, 48, false, 0, 0),
                        List.of("wpn-javelin", "wpn-ak74"), List.of("sns-thermal", "sns-optics"), List.of(),
                        false, false, false, "Високомобільний протитанковий розрахунок"),

                new UnitTemplate("tpl-mortar-120", "Мінометний розрахунок 120мм", "Міномет 120", UnitCategory.ARTILLERY, "BLUE",
                        "SFGPUCFM---B---", "ARTILLERY", 5, 95, 0.65, 0.65, 0.5, 6000,
                        new ArmorProfile(4, 4, 4, 2),
                        new MobilityProfile(MobilityDomain.WHEELED, 55, 0.65, 0.40, 24, false, 0, 0),
                        List.of("wpn-mortar120", "wpn-ak74"), List.of("sns-optics"), List.of(),
                        false, false, false, "Батальйонна вогнева підтримка непрямим вогнем"),

                new UnitTemplate("tpl-sau-155", "САУ 155мм «Богдана»", "САУ 155", UnitCategory.ARTILLERY, "BLUE",
                        "SFGPUCF----D---", "ARTILLERY", 5, 145, 1.1, 1.1, 1.2, 12000,
                        new ArmorProfile(18, 12, 10, 10),
                        new MobilityProfile(MobilityDomain.WHEELED, 75, 0.65, 0.35, 24, false, 0, 0),
                        List.of("wpn-155mm"), List.of("sns-optics"), List.of(),
                        false, false, false, "Самохідна артилерійська установка 155мм"),

                new UnitTemplate("tpl-ksp", "КСП Батальйону / Комендатури", "КСП", UnitCategory.COMMAND_POST, "BLUE",
                        "SFGPUH-----F---", "COMMAND_POST", 12, 150, 0.85, 0.80, 0.8, 15000,
                        new ArmorProfile(15, 15, 15, 20),
                        new MobilityProfile(MobilityDomain.STATIONARY, 0, 0, 0, 0, false, 0, 0),
                        List.of("wpn-ak74"), List.of("sns-optics", "sns-radar-ground"), List.of("ew-trench-dome"),
                        false, false, false, "Командно-спостережний пункт управління підрозділами"),

                new UnitTemplate("tpl-uav-mavic", "БПЛА Mavic 3T (EO/FLIR)", "Mavic 3T", UnitCategory.UAV_RECON, "BLUE",
                        "SFAPMFQ--------", "UAV", 0, 20, 0.18, 0.16, 0.12, 6000,
                        new ArmorProfile(0, 0, 0, 0),
                        new MobilityProfile(MobilityDomain.AIR_ROTARY, 55, 1.0, 1.0, 90, false, 110, 40),
                        List.of("wpn-drone-drop"), List.of("sns-mavic-eoir"), List.of(),
                        false, false, false, "Тактичний квадрокоптер із денною та тепловізійною камерою"),

                new UnitTemplate("tpl-uav-leleka", "БПЛА «Лелека-100»", "Лелека-100", UnitCategory.UAV_RECON, "BLUE",
                        "SFAPMFQ--------", "UAV_FIXED", 0, 25, 0.22, 0.22, 0.18, 15000,
                        new ArmorProfile(0, 0, 0, 0),
                        new MobilityProfile(MobilityDomain.AIR_FIXED, 95, 1.0, 1.0, 90, false, 240, 120),
                        List.of(), List.of("sns-leleka-eoir"), List.of(),
                        false, false, false, "Розвідувальний БПЛА літакового типу для коригування артилерії"),

                new UnitTemplate("tpl-fpv", "FPV-дрон ударний", "FPV", UnitCategory.UAV_FPV, "BLUE",
                        "SFAPMFQ--------", "UAV", 0, 10, 0.15, 0.14, 0.1, 8000,
                        new ArmorProfile(0, 0, 0, 0),
                        new MobilityProfile(MobilityDomain.AIR_ROTARY, 115, 1.0, 1.0, 90, false, 45, 16),
                        List.of("wpn-fpv-pg7"), List.of("sns-optics"), List.of(),
                        false, false, false, "Швидкісний ударний FPV-дрон з кумулятивною БЧ"),

                new UnitTemplate("tpl-ew-bukovel", "Станція РЕБ «Буковель»", "РЕБ Буковель", UnitCategory.EW_STATION, "BLUE",
                        "SFGPUSE----D---", "VEHICLE_LIGHT", 3, 95, 0.90, 0.85, 0.9, 8000,
                        new ArmorProfile(6, 4, 4, 4),
                        new MobilityProfile(MobilityDomain.WHEELED, 85, 0.70, 0.45, 26, false, 0, 0),
                        List.of("wpn-ak74"), List.of("sns-acoustic", "sns-optics"), List.of("ew-bukovel"),
                        false, false, false, "Мобільний комплекс придушення ворожих БПЛА та GNSS"),

                // === BORDER GUARD / STABILIZATION TEMPLATES ===
                new UnitTemplate("tpl-border-patrol", "Прикордонний наряд (піший + ТПВ)", "Прик. наряд", UnitCategory.BORDER_PATROL, "BLUE",
                        "SFGPUCR----A---", "INFANTRY", 4, 90, 0.45, 0.45, 0.25, 4500,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.FOOT, 8.5, 0.95, 0.90, 48, false, 0, 0),
                        List.of("wpn-ak74", "wpn-nonlethal"), List.of("sns-thermal", "sns-nvg", "sns-optics", "sns-acoustic"), List.of("ew-gun"),
                        true, true, true, "Піший прикордонний наряд для охорони ділянки кордону, огляду КСС та затримання"),

                new UnitTemplate("tpl-border-k9", "Пошукова група з кінологом (K9)", "Пошук K9", UnitCategory.BORDER_PATROL, "BLUE",
                        "SFGPUCR----B---", "INFANTRY", 5, 95, 0.48, 0.46, 0.25, 4500,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.FOOT, 9.0, 0.96, 0.92, 48, false, 0, 0),
                        List.of("wpn-ak74", "wpn-nonlethal"), List.of("sns-k9", "sns-thermal", "sns-optics"), List.of(),
                        true, true, true, "Спеціалізована пошукова група зі службовим собакою — швидко знаходить сліди на КСС і в лісі"),

                new UnitTemplate("tpl-border-pickup", "Мобільний патруль / МВГ (Пікап)", "Моб. патруль", UnitCategory.VEHICLE_LIGHT, "BLUE",
                        "SFGPUCRV---A---", "VEHICLE_LIGHT", 4, 105, 0.85, 0.85, 0.8, 6000,
                        new ArmorProfile(6, 4, 4, 3),
                        new MobilityProfile(MobilityDomain.WHEELED, 110, 0.78, 0.50, 30, false, 0, 0),
                        List.of("wpn-m2", "wpn-ak74", "wpn-nonlethal"), List.of("sns-thermal", "sns-optics"), List.of("ew-gun"),
                        true, true, true, "Швидкохідний пікап реагування, перехоплення порушників та антидронової роботи"),

                new UnitTemplate("tpl-checkpoint", "Прикордонний блокпост / КПП", "Блокпост КПП", UnitCategory.CHECKPOINT, "BLUE",
                        "SFGPUUL----B---", "CHECKPOINT", 10, 180, 0.70, 0.80, 0.9, 8000,
                        new ArmorProfile(20, 20, 20, 15),
                        new MobilityProfile(MobilityDomain.STATIONARY, 0, 0, 0, 0, false, 0, 0),
                        List.of("wpn-pkm", "wpn-ak74", "wpn-nonlethal"), List.of("sns-optics", "sns-thermal", "sns-radar-ground"), List.of("ew-gun"),
                        true, true, false, "Стаціонарний КПП для контролю доріг, перевірки транспорту та виявлення замаскованих ДРГ"),

                // === OPFOR (RED) & DRG / VIOLATORS & CIVILIANS ===
                new UnitTemplate("tpl-red-t72", "Танк Т-72Б3 (Противник)", "Т-72Б3", UnitCategory.TANK, "RED",
                        "SHGPUCA----D---", "TANK", 3, 250, 1.35, 1.15, 1.4, 5000,
                        new ArmorProfile(460, 170, 65, 50),
                        new MobilityProfile(MobilityDomain.TRACKED, 60, 0.75, 0.45, 32, false, 0, 0),
                        List.of("wpn-125mm", "wpn-m2"), List.of("sns-tank-fcs", "sns-optics"), List.of(),
                        false, false, false, "Основний бойовий танк противника"),

                new UnitTemplate("tpl-red-bmp", "БМП-2 / БТР-82А (Противник)", "БМП (ОР)", UnitCategory.IFV_APC, "RED",
                        "SHGPUCIZ---D---", "IFV", 3, 165, 1.15, 1.05, 1.2, 4500,
                        new ArmorProfile(40, 22, 14, 15),
                        new MobilityProfile(MobilityDomain.TRACKED, 65, 0.78, 0.52, 33, true, 0, 0),
                        List.of("wpn-2a42", "wpn-pkm"), List.of("sns-optics", "sns-nvg"), List.of(),
                        false, false, false, "Бойова машина піхоти противника"),

                new UnitTemplate("tpl-red-inf", "Мотострілецьке відділення (ОР)", "МСВ (ОР)", UnitCategory.INFANTRY, "RED",
                        "SHGPUCI----B---", "INFANTRY", 8, 95, 0.55, 0.52, 0.3, 3000,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.FOOT, 7.2, 0.94, 0.85, 48, false, 0, 0),
                        List.of("wpn-ak74", "wpn-pkm", "wpn-rpg7"), List.of("sns-optics", "sns-nvg"), List.of(),
                        false, false, false, "Штурмове / мотострілецьке відділення противника"),

                new UnitTemplate("tpl-red-drg", "ДРГ (диверсійно-розвідувальна група)", "ДРГ", UnitCategory.INFANTRY, "RED",
                        "SHGPUCR----A---", "INFANTRY", 4, 85, 0.38, 0.34, 0.2, 3500,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.FOOT, 8.2, 0.98, 0.95, 50, false, 0, 0),
                        List.of("wpn-ak74", "wpn-rpg7"), List.of("sns-thermal", "sns-nvg", "sns-optics"), List.of(),
                        false, false, false, "Малопомітна ДРГ — може маскуватись під цивільних до перевірки або контакту"),

                new UnitTemplate("tpl-red-violator", "Група порушників кордону", "Порушники", UnitCategory.INFANTRY, "RED",
                        "SHGPU------A---", "INFANTRY", 3, 60, 0.42, 0.40, 0.2, 1500,
                        new ArmorProfile(0, 0, 0, 0),
                        new MobilityProfile(MobilityDomain.FOOT, 8.0, 0.95, 0.92, 48, false, 0, 0),
                        List.of(), List.of("sns-optics"), List.of(),
                        false, false, false, "Неозброєна група незаконного перетину кордону (ціль для пошуку та затримання)"),

                new UnitTemplate("tpl-red-orlan", "БПЛА «Орлан-10» / Zala (ОР)", "Орлан-10", UnitCategory.UAV_RECON, "RED",
                        "SHAPMFQ--------", "UAV_FIXED", 0, 25, 0.25, 0.22, 0.20, 12000,
                        new ArmorProfile(0, 0, 0, 0),
                        new MobilityProfile(MobilityDomain.AIR_FIXED, 90, 1.0, 1.0, 90, false, 220, 120),
                        List.of(), List.of("sns-leleka-eoir"), List.of(),
                        false, false, false, "Розвідувальний БПЛА противника"),

                new UnitTemplate("tpl-red-ew", "Станція РЕБ «Житель» (ОР)", "РЕБ (ОР)", UnitCategory.EW_STATION, "RED",
                        "SHGPUSE----D---", "VEHICLE_LIGHT", 3, 100, 1.0, 0.95, 1.0, 8000,
                        new ArmorProfile(8, 6, 6, 4),
                        new MobilityProfile(MobilityDomain.WHEELED, 70, 0.65, 0.40, 24, false, 0, 0),
                        List.of("wpn-ak74"), List.of("sns-acoustic"), List.of("ew-zhitel"),
                        false, false, false, "Ворожий комплекс придушення зв'язку та навігації БПЛА"),

                new UnitTemplate("tpl-civ-car", "Цивільний автомобіль / бус", "Цив. авто", UnitCategory.CIVILIAN, "CIVILIAN",
                        "SNGPEV-----A---", "CIVILIAN_CAR", 2, 50, 0.80, 0.90, 0.75, 0,
                        new ArmorProfile(2, 2, 2, 2),
                        new MobilityProfile(MobilityDomain.WHEELED, 85, 0.55, 0.25, 22, false, 0, 0),
                        List.of(), List.of("sns-optics"), List.of(),
                        false, false, false, "Цивільний транспорт у прикордонній / стабілізаційній зоні")
        );

        catalog.importBundle(new CatalogBundle(weapons, sensors, ewSystems, templates), true);
    }

    private void seedMaps() {
        // 1. Eastern Line (Battalion combined-arms river crossing & ridge defense — 4x4 km)
        TerrainMap eastern = new TerrainMap();
        eastern.setId("map-eastern-line");
        eastern.setName("Східний рубіж (4×4 км)");
        eastern.setDescription("Панівні висоти на західному березі, річка з 2 мостами, лісосмуги, ВОП із окопами, мінна смуга та село.");
        eastern.setRegionType("RIVER_CROSSING");
        eastern.setGridWidth(100);
        eastern.setGridHeight(100);
        eastern.setCellSizeM(40.0);
        eastern.setOriginLat(48.58);
        eastern.setOriginLon(37.95);
        double[] elev1 = new double[100 * 100];
        int[] surf1 = new int[100 * 100];
        TerrainGenerator.buildRiverCrossing(eastern, elev1, surf1, 202601L);
        eastern.setElevations(elev1);
        eastern.setSurfaces(surf1);
        mapService.saveMap(eastern);

        // 2. Border North (Border Guard Komendatura — 4x4 km with KSS, woods, swamps, KPP, towers, camera traps)
        TerrainMap border = new TerrainMap();
        border.setId("map-border-north");
        border.setName("Кордон-Північ (Комендатура 4×4 км)");
        border.setDescription("Ділянка державного кордону з КСС (контрольно-слідовою смугою), лісовими масивами, болотом, КПП, спостережними вежами та фотопастками.");
        border.setRegionType("BORDER_FOREST");
        border.setGridWidth(100);
        border.setGridHeight(100);
        border.setCellSizeM(40.0);
        border.setOriginLat(51.48);
        border.setOriginLon(28.32);
        double[] elev2 = new double[100 * 100];
        int[] surf2 = new int[100 * 100];
        TerrainGenerator.buildBorderForest(border, elev2, surf2, 202602L);
        border.setElevations(elev2);
        border.setSurfaces(surf2);
        mapService.saveMap(border);
    }

    private void seedScenarios() {
        // Scenario 1: Battalion Combined Arms Defense
        ScenarioDef battalionScen = new ScenarioDef(
                "scen-battalion-defense",
                "Оборона батальйону на рубежі річки (КШН + 3D)",
                "Механізований батальйон (танки, БМП, ПТРК, міномети 120мм, САУ 155мм, Mavic 3T, Лелека-100, FPV, РЕБ) відбиває спробу форсування річки бронегрупою противника.",
                "COMBINED_ARMS",
                "map-eastern-line",
                9.5,
                WeatherType.CLEAR,
                List.of(
                        // BLUE OOB
                        new UnitPlacement("b-ksp", "КСП 1-го мехбату", "tpl-ksp", Faction.BLUE, null, "BLUE_CMD", 920, 1960, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-inf-1", "1-й ВОП (піхота)", "tpl-inf-squad", Faction.BLUE, "b-ksp", "BLUE_PL1", 1360, 1520, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-inf-2", "2-й ВОП (піхота)", "tpl-inf-squad", Faction.BLUE, "b-ksp", "BLUE_PL1", 1410, 1910, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-inf-3", "3-й ВОП (південь)", "tpl-inf-squad", Faction.BLUE, "b-ksp", "BLUE_PL2", 1350, 2380, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-atgm-1", "ПТРК «Спис-1»", "tpl-atgm-team", Faction.BLUE, "b-ksp", "BLUE_PL1", 1260, 1740, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-bmp-1", "БМП-2 «Вовк-1»", "tpl-bmp2", Faction.BLUE, "b-ksp", "BLUE_PL1", 1220, 1460, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-bmp-2", "БМП-2 «Вовк-2»", "tpl-bmp2", Faction.BLUE, "b-ksp", "BLUE_PL2", 1240, 2240, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-tank-1", "Танк «Грім-1» (резерв)", "tpl-t64bv", Faction.BLUE, "b-ksp", "BLUE_CMD", 820, 1680, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-tank-2", "Танк «Грім-2» (резерв)", "tpl-t64bv", Faction.BLUE, "b-ksp", "BLUE_CMD", 810, 2180, 0, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("b-kozak-1", "Козак-2М (МВГ)", "tpl-kozak", Faction.BLUE, "b-ksp", "BLUE_PL2", 1040, 1080, 20, false, false, "PATROL", 1380.0, 960.0),
                        new UnitPlacement("b-mort-1", "Мінометна бат. 120мм", "tpl-mortar-120", Faction.BLUE, "b-ksp", "BLUE_CMD", 520, 1820, 0, false, false, "HOLD", null, null),
                        new UnitPlacement("b-sau-1", "САУ 155мм «Богдана»", "tpl-sau-155", Faction.BLUE, "b-ksp", "BLUE_CMD", 280, 2120, 0, false, false, "HOLD", null, null),
                        new UnitPlacement("b-ew-1", "РЕБ «Буковель»", "tpl-ew-bukovel", Faction.BLUE, "b-ksp", "BLUE_CMD", 760, 1940, 0, false, false, "HOLD", null, null),
                        new UnitPlacement("b-mavic-1", "БПЛА Mavic-1 (Око)", "tpl-uav-mavic", Faction.BLUE, "b-ksp", "BLUE_UAV", 1180, 1900, 0, false, false, "UAV_ORBIT", 2250.0, 1900.0),
                        new UnitPlacement("b-leleka-1", "БПЛА Лелека-100", "tpl-uav-leleka", Faction.BLUE, "b-ksp", "BLUE_UAV", 1400, 1200, 0, false, false, "UAV_ORBIT", 2700.0, 1550.0),
                        new UnitPlacement("b-fpv-1", "FPV «Оса-1»", "tpl-fpv", Faction.BLUE, "b-ksp", "BLUE_UAV", 1080, 1850, 0, false, false, "HOLD", null, null),

                        // RED OPFOR Assault Group
                        new UnitPlacement("r-tank-1", "Т-72Б3 «Авангард-1»", "tpl-red-t72", Faction.RED, null, "RED_CMD", 3180, 1840, 180, false, false, "ATTACK_MOVE", 1420.0, 1900.0),
                        new UnitPlacement("r-tank-2", "Т-72Б3 «Авангард-2»", "tpl-red-t72", Faction.RED, null, "RED_CMD", 3220, 1980, 180, false, false, "ATTACK_MOVE", 1450.0, 2000.0),
                        new UnitPlacement("r-bmp-1", "БМП-2 «Штурм-1»", "tpl-red-bmp", Faction.RED, null, "RED_CMD", 3360, 1780, 180, false, false, "ATTACK_MOVE", 1400.0, 1820.0),
                        new UnitPlacement("r-bmp-2", "БМП-2 «Штурм-2»", "tpl-red-bmp", Faction.RED, null, "RED_CMD", 3380, 2040, 180, false, false, "ATTACK_MOVE", 1480.0, 2120.0),
                        new UnitPlacement("r-bmp-3", "БМП-2 «Фланг-Північ»", "tpl-red-bmp", Faction.RED, null, "RED_CMD", 3060, 990, 180, false, false, "ATTACK_MOVE", 1360.0, 970.0),
                        new UnitPlacement("r-inf-1", "МСВ «Штурм-Піхота-1»", "tpl-red-inf", Faction.RED, null, "RED_CMD", 3280, 1880, 180, false, false, "ATTACK_MOVE", 1420.0, 1900.0),
                        new UnitPlacement("r-inf-2", "МСВ «Фланг-Піхота»", "tpl-red-inf", Faction.RED, null, "RED_CMD", 3120, 1050, 180, false, false, "ATTACK_MOVE", 1400.0, 1040.0),
                        new UnitPlacement("r-orlan-1", "БПЛА Орлан-10", "tpl-red-orlan", Faction.RED, null, "RED_CMD", 2950, 1900, 180, false, false, "UAV_ORBIT", 1550.0, 1850.0),
                        new UnitPlacement("r-ew-1", "РЕБ «Житель»", "tpl-red-ew", Faction.RED, null, "RED_CMD", 3580, 1920, 180, false, false, "HOLD", null, null)
                ),
                List.of(
                        new TacticalGraphic("g-pl-1", Faction.BLUE, "PHASE_LINE", "РУБІЖ ОБОРОНИ «ДНІПРО»", "#38bdf8",
                                List.of(new double[]{1380, 600}, new double[]{1430, 1900}, new double[]{1380, 3200})),
                        new TacticalGraphic("g-obj-1", Faction.BLUE, "OBJ", "МІСТ ГОЛОВНИЙ (УТРИМАТИ)", "#f59e0b",
                                List.of(new double[]{1960, 1820}, new double[]{2180, 1820}, new double[]{2180, 2020}, new double[]{1960, 2020}))
                )
        );
        scenarioService.saveScenario(battalionScen);

        // Scenario 2: Border Guard Komendatura (Search, KSS Tracks, Camera Traps, Disguised DRG & Violators)
        ScenarioDef borderScen = new ScenarioDef(
                "scen-border-search",
                "Комендатура: пошук ДРГ та порушників кордону",
                "Прикордонна комендатура виконує пошукові та стабілізаційні дії: контроль КПП, патрулювання вздовж КСС, реагування на фотопастки, пошук слідів із кінологом (K9) та БПЛА Mavic 3T для виявлення замаскованої ДРГ й порушників серед цивільного трафіку.",
                "BORDER_SECURITY",
                "map-border-north",
                6.2, // early dawn — thermal & NVG shine!
                WeatherType.OVERCAST,
                List.of(
                        // BLUE Border Guard Komendatura
                        new UnitPlacement("bg-ksp", "Комендатура «Північ»", "tpl-ksp", Faction.BLUE, null, "BLUE_CMD", 1800, 2940, -90, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("bg-kpp", "КПП «Північ» (блокпост)", "tpl-checkpoint", Faction.BLUE, "bg-ksp", "BLUE_PL1", 2120, 1050, -90, false, false, "OVERWATCH", null, null),
                        new UnitPlacement("bg-patrol-1", "Наряд «Дозор-1» (Захід)", "tpl-border-patrol", Faction.BLUE, "bg-ksp", "BLUE_PL1", 960, 1140, 0, false, false, "PATROL", 1680.0, 1120.0),
                        new UnitPlacement("bg-patrol-2", "Наряд «Дозор-2» (Схід)", "tpl-border-patrol", Faction.BLUE, "bg-ksp", "BLUE_PL2", 2680, 1120, 0, false, false, "PATROL", 3420.0, 1160.0),
                        new UnitPlacement("bg-k9-1", "Пошукова група K9 «Слід-1»", "tpl-border-k9", Faction.BLUE, "bg-ksp", "BLUE_PL1", 1560, 1480, -90, false, false, "SEARCH_AREA", 1360.0, 1050.0),
                        new UnitPlacement("bg-pickup-1", "Мобільна група «Барс-1»", "tpl-border-pickup", Faction.BLUE, "bg-ksp", "BLUE_PL2", 2060, 2040, -90, false, false, "PATROL", 2120.0, 1280.0),
                        new UnitPlacement("bg-kozak-1", "Резерв комендатури (Козак)", "tpl-kozak", Faction.BLUE, "bg-ksp", "BLUE_CMD", 1840, 2780, -90, false, false, "HOLD", null, null),
                        new UnitPlacement("bg-uav-1", "БПЛА Mavic 3T «Сокіл»", "tpl-uav-mavic", Faction.BLUE, "bg-ksp", "BLUE_UAV", 1900, 2500, -90, false, false, "UAV_ORBIT", 1180.0, 1040.0),

                        // RED Disguised DRG & Border Violators
                        new UnitPlacement("red-drg-1", "ДРГ «Тінь» (маскування)", "tpl-red-drg", Faction.RED, null, "RED_CMD", 1420, 620, 90, true, true, "MOVE", 1880.0, 2320.0),
                        new UnitPlacement("red-viol-1", "Група порушників №1", "tpl-red-violator", Faction.RED, null, "RED_CMD", 2820, 580, 95, true, true, "MOVE", 2240.0, 2480.0),
                        new UnitPlacement("red-drg-car", "Бус ДРГ (через трасу)", "tpl-civ-car", Faction.RED, null, "RED_CMD", 2160, 240, 90, true, true, "MOVE", 2020.0, 2700.0),

                        // Genuine Civilians (so cadets must inspect instead of shooting blindly!)
                        new UnitPlacement("civ-1", "Цивільне авто (місцеві)", "tpl-civ-car", Faction.CIVILIAN, null, "EXCON", 2140, 480, 90, false, false, "PATROL", 2000.0, 3550.0),
                        new UnitPlacement("civ-2", "Цивільне авто (доставка)", "tpl-civ-car", Faction.CIVILIAN, null, "EXCON", 2010, 3400, -90, false, false, "PATROL", 2120.0, 1200.0)
                ),
                List.of(
                        new TacticalGraphic("g-border-line", Faction.BLUE, "BOUNDARY", "ЛІНІЯ ДЕРЖАВНОГО КОРДОНУ (КСС)", "#f59e0b",
                                List.of(new double[]{40, 880}, new double[]{1300, 1020}, new double[]{2600, 820}, new double[]{3920, 920})),
                        new TacticalGraphic("g-search-sector", Faction.BLUE, "ZONE", "СЕКТОР ПОШУКУ «ЗАХІД»", "#38bdf8",
                                List.of(new double[]{600, 800}, new double[]{1900, 800}, new double[]{1900, 2100}, new double[]{600, 2100}))
                )
        );
        scenarioService.saveScenario(borderScen);
    }
}
