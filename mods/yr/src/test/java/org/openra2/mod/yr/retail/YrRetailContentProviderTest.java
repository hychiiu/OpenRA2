package org.openra2.mod.yr.retail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetBytes;
import org.openra2.mod.retail.RetailAudioCatalog;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailContentProviders;
import org.openra2.mod.retail.RetailLatCell;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.mod.retail.RetailTemplateLookup;
import org.openra2.mod.retail.RetailTheaterProfile;
import org.openra2.mod.retail.RetailTheaterTileset;

final class YrRetailContentProviderTest {

    @Test
    void serviceLoaderDiscoversDefaultYrProviderAndParsesMapTilesetAndRules() {
        RetailContentProvider provider = RetailContentProviders.requireDefault();
        assertEquals("yr", provider.modId());
        assertTrue(RetailContentProviders.find("yr").isPresent());
        assertFalse(RetailContentProviders.find("missing-mod").isPresent());

        String mapIni =
                "[Basic]\n"
                        + "Name=Synthetic Test Map\n"
                        + "[Map]\n"
                        + "Size=0,0,16,16\n"
                        + "LocalSize=2,2,12,12\n"
                        + "Theater=TEMPERATE\n"
                        + "[Lighting]\n"
                        + "Ambient=0.9\n"
                        + "Red=1.1\n"
                        + "[IsoMapPack5]\n"
                        + "1=AAAA\n"
                        + "[OverlayPack]\n"
                        + "1=BBBB\n"
                        + "[Terrain]\n"
                        + "2005=TREE01\n"
                        + "[Structures]\n"
                        + "0=Americans,GAPOWR,120,6,7\n"
                        + "1=Neutral,CTBHUT,256,5006\n"
                        + "[Units]\n"
                        + "0=Americans,MTNK,256,7,8,64,Guard,None,0,-1,1,-1,1,1\n"
                        + "[Waypoints]\n"
                        + "0=8010\n"
                        + "1=12014\n";
        RetailMapSpec mapSpec =
                provider.parseMap(
                        "TestMap",
                        "maps/TestMap.map",
                        new AssetBytes(mapIni.getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals("TestMap", mapSpec.logicalName());
        assertEquals("Synthetic Test Map", mapSpec.displayName());
        assertEquals("TEMPERATE", mapSpec.theater().theater());
        assertEquals(16, mapSpec.size().width());
        assertEquals(2, mapSpec.localSize().originX());
        assertEquals(1, mapSpec.isoMapPack5().numbers()[0]);
        assertEquals("AAAA", mapSpec.isoMapPack5().payloads()[0]);
        assertTrue(mapSpec.overlayPack().isPresent());
        assertEquals(1, mapSpec.terrainObjects().size());
        assertEquals("TREE01", mapSpec.terrainObjects().get(0).typeName());
        assertEquals(2, mapSpec.structures().size());
        assertEquals(120, mapSpec.structures().get(0).health());
        assertEquals(6, mapSpec.structures().get(1).isoX());
        assertEquals(5, mapSpec.structures().get(1).isoY());
        assertEquals(1, mapSpec.units().size());
        assertTrue(mapSpec.units().get(0).onBridge());
        assertEquals(64, mapSpec.units().get(0).direction());
        assertEquals(2, mapSpec.waypoints().size());
        assertEquals(10, mapSpec.waypoints().get(0).isoX());
        assertEquals(8, mapSpec.waypoints().get(0).isoY());
        assertEquals(0.9, mapSpec.lighting().ambient(), 0.0001);
        assertEquals(1.1, mapSpec.lighting().red(), 0.0001);

        String tilesetIni =
                "[General]\n"
                        + "ClearTile=0\n"
                        + "WaterSet=1\n"
                        + "[TileSet0000]\n"
                        + "FileName=clear\n"
                        + "TilesInSet=1\n"
                        + "[TileSet0001]\n"
                        + "FileName=water\n"
                        + "TilesInSet=1\n";
        RetailTheaterTileset tileset =
                provider.parseTheaterTileset(
                        mapSpec.theater(),
                        new AssetBytes(tilesetIni.getBytes(StandardCharsets.ISO_8859_1)));
        assertTrue(tileset.defaultClearTile().isPresent());
        assertEquals("clear01.tem", tileset.defaultClearTile().orElseThrow().entryName());
        assertTrue(tileset.resolve(1).orElseThrow().blocked());
        assertEquals("clear01a.tem", tileset.letteredVariant("clear01.tem", 'a'));

        RetailLatCell[][] fine = new RetailLatCell[2][2];
        fine[0][0] = new RetailLatCell(0.0f, 0.0f, 0, "clear01.tem", 0, 0, 0, 0);
        tileset.applyLatAndVariants(
                fine,
                new RetailTemplateLookup() {
                    @Override
                    public boolean contains(String entryName) {
                        return "clear01.tem".equals(entryName) || "clear01a.tem".equals(entryName);
                    }

                    @Override
                    public boolean hasTile(String entryName, int column, int row) {
                        return contains(entryName) && column == 0 && row == 0;
                    }

                    @Override
                    public int tilesX(String entryName) {
                        return 1;
                    }

                    @Override
                    public int tilesY(String entryName) {
                        return 1;
                    }
                },
                16);
        assertEquals("clear01a.tem", fine[0][0].entryName());

        String rulesIni =
                "[General]\n"
                        + "[AudioVisual]\n"
                        + "ConditionYellow=50%\n"
                        + "ConditionRed=25%\n"
                        + "ExtraUnitLight=0.1\n"
                        + "[Colors]\n"
                        + "LightGrey=0,0,200\n"
                        + "Blue=150,255,255\n"
                        + "[Americans]\n"
                        + "Color=Blue\n"
                        + "[ArmorTypes]\n"
                        + "none=100%\n"
                        + "[InfantryTypes]\n"
                        + "0=E1\n"
                        + "[BuildingTypes]\n"
                        + "0=GAPOWR\n"
                        + "1=GAPILE\n"
                        + "2=REDLAMP\n"
                        + "3=NEGLAMP\n"
                        + "[E1]\n"
                        + "Strength=125\n"
                        + "Cost=200\n"
                        + "Speed=4\n"
                        + "Sight=5\n"
                        + "TechLevel=1\n"
                        + "[GAPOWR]\n"
                        + "Strength=750\n"
                        + "Cost=800\n"
                        + "Power=200\n"
                        + "TechLevel=1\n"
                        + "[GAPILE]\n"
                        + "Strength=500\n"
                        + "Cost=500\n"
                        + "Power=-10\n"
                        + "TechLevel=1\n"
                        + "[REDLAMP]\n"
                        + "Strength=100\n"
                        + "InvisibleInGame=yes\n"
                        + "LightVisibility=1024\n"
                        + "LightIntensity=0.45\n"
                        + "LightRedTint=1.0\n"
                        + "LightGreenTint=0.2\n"
                        + "LightBlueTint=0.1\n"
                        + "[NEGLAMP]\n"
                        + "Strength=100\n"
                        + "InvisibleInGame=yes\n"
                        + "LightVisibility=768\n"
                        + "LightIntensity=-0.3\n"
                        + "LightRedTint=1.0\n"
                        + "LightGreenTint=1.0\n"
                        + "LightBlueTint=1.0\n";
        String artIni =
                "[E1]\n"
                        + "Image=GI\n"
                        + "Cameo=GIICON\n"
                        + "[GAPOWR]\n"
                        + "Foundation=2x2\n"
                        + "Cameo=POWRICON\n"
                        + "ActiveAnim=GAPOWR_A\n"
                        + "ActiveAnimZAdjust=-20\n"
                        + "ActiveAnimYSort=362\n"
                        + "DamageFireOffset0=4,-6\n"
                        + "[GAPOWR_A]\n"
                        + "LoopStart=0\n"
                        + "LoopEnd=8\n"
                        + "PingPong=yes\n"
                        + "Rate=220\n"
                        + "[GAPILE]\n"
                        + "Foundation=2x3\n"
                        + "Cameo=BRRKICON\n";
        Map<String, AssetBytes> docs = new LinkedHashMap<>();
        docs.put("rules.ini", new AssetBytes(rulesIni.getBytes(StandardCharsets.ISO_8859_1)));
        docs.put("art.ini", new AssetBytes(artIni.getBytes(StandardCharsets.ISO_8859_1)));
        RetailRuleBundle bundle = provider.loadRules(docs);
        assertTrue(bundle.rules().isPresent());
        int e1Id = bundle.unitTypeId("E1").orElseThrow();
        assertEquals(5, bundle.rules().orElseThrow().unit(e1Id).sightRange());
        int plantId = bundle.unitTypeId("GAPOWR").orElseThrow();
        assertEquals("powricon.shp", bundle.cameoFileNamesByType().get(plantId));
        assertEquals(6, bundle.rules().orElseThrow().unit(plantId).sightRange());
        assertEquals(150, bundle.houseColor("Americans").hue());
        assertEquals(0.1, bundle.resolveLighting(mapSpec).extraUnitLight(), 0.0001);
        assertTrue(bundle.isStructureDamaged("GAPOWR", 120));
        assertEquals(-20, bundle.structureAnimZAdjust("GAPOWR", "GAPOWR_A"));
        assertEquals(15, bundle.animRateFps("GAPOWR_A"));
        assertEquals(15, bundle.animRateFps("UNKNOWN_ANIM"));
        RetailRuleBundle.StructureAnimTiming timing =
                bundle.structureAnimTiming("GAPOWR", "GAPOWR_A", 32);
        assertEquals(0, timing.loopStart());
        assertEquals(8, timing.loopLength());
        assertTrue(timing.pingPong());
        assertEquals(362, timing.ySort());
        assertEquals(15, timing.framesPerSecond());
        RetailRuleBundle.LightSourceSpec redLamp = bundle.lightSourceSpec("REDLAMP").orElseThrow();
        assertEquals(4.0f, redLamp.visibilityCells(), 0.001f);
        assertEquals(0.45f, redLamp.intensity(), 0.001f);
        assertEquals(0.2f, redLamp.greenTint(), 0.001f);
        RetailRuleBundle.LightSourceSpec negLamp = bundle.lightSourceSpec("NEGLAMP").orElseThrow();
        assertEquals(3.0f, negLamp.visibilityCells(), 0.001f);
        assertEquals(-0.3f, negLamp.intensity(), 0.001f);
        assertTrue(bundle.lightSourceSpec("GAPOWR").isEmpty());
        assertEquals(1, bundle.damageFires("GAPOWR", "GAPOWR").size());
        assertEquals(
                List.of(
                        "gtpowr.shp",
                        "ggpowr.shp",
                        "gtpowr.tem",
                        "ggpowr.tem",
                        "gapowr.tem",
                        "gapowr.shp"),
                bundle.objectSpriteCandidates("GAPOWR", mapSpec.theater()));
    }

    @Test
    void parsesRetailSoundEvaAndRulesAudioCatalog() {
        RetailContentProvider provider = RetailContentProviders.requireDefault();
        String rulesIni =
                "[General]\n"
                        + "[AudioVisual]\n"
                        + "PlaceBuilding=PlaceBldg\n"
                        + "SellSound=SellUnit\n"
                        + "RepairSound=RepairTick\n"
                        + "[ArmorTypes]\n"
                        + "none=100%\n"
                        + "[InfantryTypes]\n"
                        + "0=E1\n"
                        + "[BuildingTypes]\n"
                        + "0=GAPOWR\n"
                        + "[M60]\n"
                        + "Damage=15\n"
                        + "Range=5\n"
                        + "ROF=20\n"
                        + "Speed=100\n"
                        + "Report=GIWeapon\n"
                        + "[E1]\n"
                        + "Strength=125\n"
                        + "Cost=200\n"
                        + "Speed=4\n"
                        + "Primary=M60\n"
                        + "VoiceSelect=GISelect\n"
                        + "VoiceMove=GIMove\n"
                        + "VoiceAttack=GIAttack\n"
                        + "DieSound=GIDie\n"
                        + "CreateSound=GICreate\n"
                        + "[GAPOWR]\n"
                        + "Strength=750\n"
                        + "Cost=800\n"
                        + "Power=200\n";
        String soundIni =
                "[SoundList]\n"
                        + "0=GIWeapon\n"
                        + "1=GISelect\n"
                        + "[GIWeapon]\n"
                        + "Sounds=igun01.wav, igun02\n"
                        + "Volume=70\n"
                        + "Priority=20\n"
                        + "Limit=2\n"
                        + "Control=random\n"
                        + "Range=6\n"
                        + "[GISelect]\n"
                        + "Sounds=$igisel1.wav\n"
                        + "Type=global\n";
        String soundMdIni =
                "[SoundList]\n"
                        + "2=PlaceBldg\n"
                        + "[GIWeapon]\n"
                        + "Volume=85\n"
                        + "[PlaceBldg]\n"
                        + "Sounds=gplace1\n"
                        + "Priority=90\n"
                        + "Type=screen\n";
        String evaIni =
                "[DialogList]\n"
                        + "0=EVA_UnitReady\n"
                        + "1=EVA_LowPower\n"
                        + "[EVA_UnitReady]\n"
                        + "Allied=ceva001\n"
                        + "Russian=seva001\n"
                        + "Priority=60\n"
                        + "[EVA_LowPower]\n"
                        + "Allied=ceva002\n";
        String evaMdIni = "[EVA_UnitReady]\n" + "Yuri=yeva001\n";

        Map<String, AssetBytes> docs = new LinkedHashMap<>();
        docs.put("rules.ini", new AssetBytes(rulesIni.getBytes(StandardCharsets.ISO_8859_1)));
        docs.put("sound.ini", new AssetBytes(soundIni.getBytes(StandardCharsets.ISO_8859_1)));
        docs.put("soundmd.ini", new AssetBytes(soundMdIni.getBytes(StandardCharsets.ISO_8859_1)));
        docs.put("eva.ini", new AssetBytes(evaIni.getBytes(StandardCharsets.ISO_8859_1)));
        docs.put("evamd.ini", new AssetBytes(evaMdIni.getBytes(StandardCharsets.ISO_8859_1)));

        RetailRuleBundle bundle = provider.loadRules(docs);
        assertTrue(bundle.loadedDocuments().contains("sound.ini"));
        assertTrue(bundle.loadedDocuments().contains("soundmd.ini"));
        assertTrue(bundle.loadedDocuments().contains("eva.ini"));
        assertTrue(bundle.loadedDocuments().contains("evamd.ini"));
        assertFalse(bundle.skippedDocuments().contains("sound.ini"));
        assertFalse(bundle.skippedDocuments().contains("eva.ini"));

        RetailAudioCatalog catalog = bundle.audioCatalog();
        RetailAudioCatalog.SoundSpec weaponSound = catalog.sound("GIWEAPON").orElseThrow();
        assertEquals(List.of("igun01", "igun02"), weaponSound.sampleStems());
        assertEquals(85, weaponSound.volume());
        assertEquals(20, weaponSound.priority());
        assertEquals(2, weaponSound.limit());
        assertTrue(weaponSound.random());
        assertFalse(weaponSound.global());
        assertEquals(6, weaponSound.rangeCells());
        assertEquals(List.of("igisel1"), catalog.sound("GISelect").orElseThrow().sampleStems());
        RetailAudioCatalog.SoundSpec placeSound = catalog.sound("placebldg").orElseThrow();
        assertTrue(placeSound.global());
        assertEquals(90, placeSound.priority());

        RetailAudioCatalog.EvaDialogSpec unitReady =
                catalog.evaDialog("EVA_UnitReady").orElseThrow();
        assertEquals("ceva001", unitReady.stemForFaction("allied").orElseThrow());
        assertEquals("seva001", unitReady.stemForFaction("soviet").orElseThrow());
        assertEquals("yeva001", unitReady.stemForFaction("yuri").orElseThrow());

        RetailAudioCatalog.EvaDialogSpec lowPower = catalog.evaDialog("EVA_LowPower").orElseThrow();
        assertEquals("ceva002", lowPower.stemForFaction("yuri").orElseThrow());

        int e1Id = bundle.unitTypeId("E1").orElseThrow();
        RetailAudioCatalog.UnitAudioSpec unitAudio = catalog.unitAudio(e1Id).orElseThrow();
        assertEquals("GISelect", unitAudio.voiceSelect());
        assertEquals("GIMove", unitAudio.voiceMove());
        assertEquals("GIAttack", unitAudio.voiceAttack());
        assertEquals("GIDie", unitAudio.dieSound());
        assertEquals("GICreate", unitAudio.createSound());

        int m60Id = bundle.rules().orElseThrow().unit(e1Id).weaponTypeId();
        assertEquals("GIWeapon", catalog.weaponAudio(m60Id).orElseThrow().reportSound());
        assertEquals("PlaceBldg", catalog.uiSound("PlaceBuilding").orElseThrow());
        assertEquals("SellUnit", catalog.uiSound("SellSound").orElseThrow());
    }

    @Test
    void parsesInfantrySequenceBuildupCandidatesAndTechLevelBuildability() {
        RetailContentProvider provider = RetailContentProviders.requireDefault();
        RetailTheaterProfile theater =
                new RetailTheaterProfile(
                        "TEMPERATE",
                        "temperat.ini",
                        "isotemp.mix",
                        "isotem.pal",
                        "temperat.pal",
                        ".tem",
                        List.of("temperat.ini"),
                        't');
        String rulesIni =
                "[General]\n"
                        + "[ArmorTypes]\n"
                        + "none=100%\n"
                        + "[InfantryTypes]\n"
                        + "0=E1\n"
                        + "[BuildingTypes]\n"
                        + "0=GAPOWR\n"
                        + "1=CABRIDGE\n"
                        + "[E1]\n"
                        + "Strength=125\n"
                        + "Cost=200\n"
                        + "Speed=4\n"
                        + "TechLevel=1\n"
                        + "[GAPOWR]\n"
                        + "Strength=750\n"
                        + "Cost=800\n"
                        + "Power=200\n"
                        + "TechLevel=1\n"
                        + "[CABRIDGE]\n"
                        + "Strength=1000\n"
                        + "TechLevel=-1\n";
        String artIni =
                "[E1]\n"
                        + "Image=GI\n"
                        + "[GI]\n"
                        + "Sequence=GISequence\n"
                        + "[GISequence]\n"
                        + "Ready=0,1,1\n"
                        + "Walk=8,6,6\n"
                        + "[GAPOWR]\n"
                        + "Foundation=2x2\n"
                        + "NewTheater=yes\n"
                        + "Buildup=GAPOWRMK\n";
        Map<String, AssetBytes> docs = new LinkedHashMap<>();
        docs.put("rules.ini", new AssetBytes(rulesIni.getBytes(StandardCharsets.ISO_8859_1)));
        docs.put("art.ini", new AssetBytes(artIni.getBytes(StandardCharsets.ISO_8859_1)));
        RetailRuleBundle bundle = provider.loadRules(docs);

        RetailRuleBundle.InfantrySequence seq = bundle.infantrySequence("E1").orElseThrow();
        assertEquals(0, seq.readyStart());
        assertEquals(1, seq.readyCount());
        assertEquals(1, seq.readyFacingStride());
        assertEquals(8, seq.walkStart());
        assertEquals(6, seq.walkCount());
        assertEquals(6, seq.walkFacingStride());

        List<String> buildups = bundle.structureBuildupCandidates("GAPOWR", theater);
        assertTrue(buildups.contains("gapowrmk.shp"));
        assertTrue(buildups.contains("gtpowrmk.shp"));

        assertTrue(bundle.isPlayableBuildItem("E1"));
        assertTrue(bundle.isPlayableBuildItem("GAPOWR"));
        assertFalse(bundle.isPlayableBuildItem("CABRIDGE"));
    }
}
