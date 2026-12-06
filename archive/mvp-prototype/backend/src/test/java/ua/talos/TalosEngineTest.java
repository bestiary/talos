package ua.talos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import ua.talos.catalog.CatalogService;
import ua.talos.catalog.model.*;
import ua.talos.sim.SimulationEngine;
import ua.talos.sim.model.SimOrder;
import ua.talos.sim.model.SimStateView;
import ua.talos.terrain.MapService;
import ua.talos.terrain.TerrainMath;
import ua.talos.terrain.model.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"talos.data-dir=target/test-data"})
class TalosEngineTest {

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private MapService mapService;

    @Autowired
    private SimulationEngine simulationEngine;

    @Test
    void customWeaponAndTemplateCompositionWorks() {
        WeaponDef customLaser = catalogService.saveWeapon(new WeaponDef(
                "wpn-test-zu23", "ЗУ-23-2 (Кастом)", WeaponCategory.AUTOCANNON,
                23.0, 10, 1500, 2500, 35, 38, 4.0, 0.45, 200, 970, 8, 200, false, true, "Зенітна установка на пікапі"
        ));
        assertNotNull(customLaser.id());

        UnitTemplate customPickup = catalogService.saveTemplate(new UnitTemplate(
                "tpl-test-zu-pickup", "Пікап із ЗУ-23-2", "Пікап ЗУ", UnitCategory.VEHICLE_LIGHT,
                "BLUE", "SFGPUCRV---A---", "VEHICLE_LIGHT", 3, 95, 0.9, 0.9, 0.85, 5000,
                new ArmorProfile(4, 4, 4, 2),
                new MobilityProfile(MobilityDomain.WHEELED, 105, 0.75, 0.45, 30, false, 0, 0),
                List.of(customLaser.id()), List.of("sns-thermal"), List.of("ew-trench-dome"),
                true, true, false, "Комбінована кастомна платформа"
        ));
        assertEquals("wpn-test-zu23", customPickup.weaponIds().get(0));
        assertTrue(catalogService.getTemplate("tpl-test-zu-pickup").isPresent());
    }

    @Test
    void terrainGenerationBrushAndLosWork() {
        TerrainMap map = mapService.generateMap(new MapGenerateRequest(
                "Test Ridge", "Unit test map", 50, 50, 40.0, "FLAT_BLANK", 123L, 50.0, 30.0
        ));
        assertEquals(50 * 50, map.getElevations().length);

        // Flat terrain should have clear LOS
        LosResult clearLos = TerrainMath.checkLineOfSight(map, 200, 1000, 2.0, 1800, 1000, 2.0);
        assertTrue(clearLos.visible());

        // Raise a tall mountain right in the middle via interactive brush!
        mapService.applyBrush(map.getId(), new TerrainBrushRequest("RAISE", 1000, 1000, 220, 120.0, 0, 0));
        TerrainMap updated = mapService.getMap(map.getId()).orElseThrow();
        LosResult blockedLos = TerrainMath.checkLineOfSight(updated, 200, 1000, 2.0, 1800, 1000, 2.0);
        assertFalse(blockedLos.visible());
        assertEquals("TERRAIN", blockedLos.blockedReason());
    }

    @Test
    void simulationLoadsBothScenariosAndAppliesFogOfWar() {
        simulationEngine.loadScenario("scen-border-search");
        SimStateView exconView = simulationEngine.buildStateView("EXCON");
        SimStateView blueView = simulationEngine.buildStateView("BLUE");

        assertTrue(exconView.entities().size() > blueView.entities().size(),
                "BLUE role must only receive friendly entities directly (Fog of War)");
        assertEquals("scen-border-search", exconView.scenarioId());

        // Issue a group formation order
        List<String> blueIds = blueView.entities().stream().map(e -> e.getId()).limit(2).toList();
        simulationEngine.issueGroupOrder(blueIds, new SimOrder("MOVE", 1500.0, 1500.0, null, "WEDGE", List.of(), false, null), "BLUE");
        SimStateView afterOrder = simulationEngine.buildStateView("BLUE");
        assertTrue(afterOrder.entities().stream().anyMatch(e -> "MOVE".equals(e.getCurrentOrder().type())));
    }
}
