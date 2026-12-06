package ua.talos.catalog.internal.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ua.talos.catalog.api.ArmorProfile;
import ua.talos.catalog.api.EquipmentSlots;
import ua.talos.catalog.api.MapObjectPhysics;
import ua.talos.catalog.api.MobilityProfile;
import ua.talos.catalog.api.PenetrationPoint;
import ua.talos.catalog.api.UnitCapabilities;
import ua.talos.catalog.api.VectorStyle;
import ua.talos.symbology.api.Sidc20;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogStarterSqlValidationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void starterSqlSeedHasValidJsonbValidSidc20AndExactCounts() throws Exception {
        String sql;
        try (InputStream in = getClass().getResourceAsStream("/db/migration/catalog/V2__seed_catalog_starter_pack.sql")) {
            assertThat(in).isNotNull();
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        // Validate every single ::jsonb literal parses cleanly as JSON and matches target Java records
        Matcher jsonbMatcher = Pattern.compile("'(\\{[^']*\\}|\\[[^']*\\])'::jsonb").matcher(sql);
        int jsonbCount = 0;
        int armorCount = 0;
        int mobilityCount = 0;
        int equipmentCount = 0;
        int capabilitiesCount = 0;
        int vectorStyleCount = 0;
        int physicsCount = 0;
        while (jsonbMatcher.find()) {
            String rawJson = jsonbMatcher.group(1);
            JsonNode node = objectMapper.readTree(rawJson);
            assertThat(node).isNotNull();
            if (node.isObject()) {
                if (node.has("frontKeMm")) {
                    objectMapper.treeToValue(node, ArmorProfile.class);
                    armorCount++;
                } else if (node.has("maxSpeedRoadKmh")) {
                    objectMapper.treeToValue(node, MobilityProfile.class);
                    mobilityCount++;
                } else if (node.has("weapons") && node.has("commsIds")) {
                    objectMapper.treeToValue(node, EquipmentSlots.class);
                    equipmentCount++;
                } else if (node.has("troopCapacity")) {
                    objectMapper.treeToValue(node, UnitCapabilities.class);
                    capabilitiesCount++;
                } else if (node.has("fillColor")) {
                    objectMapper.treeToValue(node, VectorStyle.class);
                    vectorStyleCount++;
                } else if (node.has("passability")) {
                    objectMapper.treeToValue(node, MapObjectPhysics.class);
                    physicsCount++;
                }
            } else if (node.isArray() && !node.isEmpty() && node.get(0).has("distanceM")) {
                objectMapper.treeToValue(node, PenetrationPoint[].class);
            }
            jsonbCount++;
        }
        assertThat(jsonbCount).isGreaterThan(100);
        assertThat(armorCount).isEqualTo(15);
        assertThat(mobilityCount).isEqualTo(15);
        assertThat(equipmentCount).isEqualTo(15);
        assertThat(capabilitiesCount).isEqualTo(15);
        assertThat(vectorStyleCount).isEqualTo(12);
        assertThat(physicsCount).isEqualTo(12);

        // Validate every 20-digit SIDC string in the SQL passes Sidc20.parse
        Matcher sidcMatcher = Pattern.compile("'([0-9]{20})'").matcher(sql);
        int sidcCount = 0;
        while (sidcMatcher.find()) {
            Sidc20 parsed = Sidc20.parse(sidcMatcher.group(1));
            assertThat(parsed.code()).hasSize(20);
            sidcCount++;
        }
        assertThat(sidcCount).isGreaterThanOrEqualTo(20);

        // Validate deterministic seeded ID counts
        assertThat(countMatches(sql, "'30000000-0000-4000-8000-0000000000[0-9]{2}', 'AMMO-")).isEqualTo(13);
        assertThat(countMatches(sql, "'31000000-0000-4000-8000-0000000000[0-9]{2}', 'WPN-")).isEqualTo(12);
        assertThat(countMatches(sql, "'32000000-0000-4000-8000-0000000000[0-9]{2}', 'SENS-")).isEqualTo(9);
        assertThat(countMatches(sql, "'33000000-0000-4000-8000-0000000000[0-9]{2}', 'COMMS-")).isEqualTo(5);
        assertThat(countMatches(sql, "'34000000-0000-4000-8000-0000000000[0-9]{2}', 'EW-")).isEqualTo(4);
        assertThat(countMatches(sql, "'35000000-0000-4000-8000-0000000000[0-9]{2}', 'UNIT-")).isEqualTo(15);
        assertThat(countMatches(sql, "'36000000-0000-4000-8000-0000000000[0-9]{2}', 'MAPOBJ-")).isEqualTo(12);
    }

    private static int countMatches(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        int count = 0;
        while (m.find()) {
            count++;
        }
        return count;
    }
}
